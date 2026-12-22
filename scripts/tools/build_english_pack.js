#!/usr/bin/env node
/*
 * 生成并校验英语语言包（assets/language-packs/en.json）。
 *
 * 输入：
 *   - app/src/main/res/values/*.xml          简体中文基线（键、占位符、复数）
 *   - draft/console-seed-en.json             上游 console 种子（ok + review.suggested）
 *   - draft/en_parts/*.tsv                   人工翻译，按文件名排序覆盖种子
 *      行格式：<资源名>\t<英文>；复数用 pl:<名>:one / pl:<名>:other
 *      以 # 开头的行与空行忽略
 *
 * 校验：每个可翻译键都有译文；占位符与中文一致；复数必须有 other；
 * 有缺失或占位符不一致时退出码为 1。
 *
 * 这是一次性工具：输入依赖 draft/ 下的种子与人工 TSV，二者都不进版本库，
 * 干净的 clone 上无法重跑。en.json 生成之后即为唯一事实来源，日常改词条
 * 直接编辑它，以 BundledEnglishPackTest 为门禁，不要再运行本脚本。
 */
"use strict";
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..", "..");
const VALUES = path.join(ROOT, "app", "src", "main", "res", "values");
const SEED = path.join(ROOT, "draft", "console-seed-en.json");
const PARTS = path.join(ROOT, "draft", "en_parts");
const OUT = path.join(ROOT, "app", "src", "main", "assets", "language-packs", "en.json");

function norm(s) {
  return String(s).replace(/\s+/g, " ").trim();
}

/**
 * 还原 Android 字符串转义：XML 里的 `\n` 是换行、`\@` 是 @、
 * `\'` / `\"` / `\\` 同理。语言包直接存运行时文本，不做还原会显示反斜杠。
 */
function unescapeAndroid(text) {
  return String(text)
    .replace(/\\\\/g, "\u0000")
    .replace(/\\n/g, "\n")
    .replace(/\\@/g, "@")
    .replace(/\\'/g, "'")
    .replace(/\\"/g, '"')
    .replace(/\u0000/g, "\\");
}

const SPEC = /%(?:%|(\d+)\$([a-zA-Z])|([a-zA-Z]))/g;
function signature(text) {
  return [...String(text).matchAll(SPEC)]
    .filter((m) => m[0] !== "%%")
    .map((m) => (m[2] ? `${m[1]}:${m[2]}` : `0:${m[3]}`))
    .sort();
}

function readBaseline() {
  const strings = new Map();
  const plurals = new Map();
  for (const file of fs.readdirSync(VALUES).filter((f) => f.endsWith(".xml")).sort()) {
    const text = fs.readFileSync(path.join(VALUES, file), "utf8");
    const re = /<string\b([^>]*)>([\s\S]*?)<\/string>/g;
    let m;
    while ((m = re.exec(text))) {
      if (/translatable\s*=\s*"false"/.test(m[1])) continue;
      const name = (m[1].match(/name\s*=\s*"([^"]+)"/) || [])[1];
      if (name) strings.set(name, norm(m[2]));
    }
    const pr = /<plurals\b([^>]*)>([\s\S]*?)<\/plurals>/g;
    while ((m = pr.exec(text))) {
      const name = (m[1].match(/name\s*=\s*"([^"]+)"/) || [])[1];
      if (!name) continue;
      const item = /<item\b[^>]*>([\s\S]*?)<\/item>/.exec(m[2]);
      plurals.set(name, norm(item ? item[1] : ""));
    }
  }
  return { strings, plurals };
}

function loadSeed() {
  const out = new Map();
  if (!fs.existsSync(SEED)) return out;
  const seed = JSON.parse(fs.readFileSync(SEED, "utf8"));
  for (const [key, value] of Object.entries(seed.ok || {})) out.set(key, value.en);
  for (const [key, value] of Object.entries(seed.review || {})) {
    if (!out.has(key)) out.set(key, value.suggested);
  }
  return out;
}

function loadParts() {
  const out = { strings: new Map(), plurals: new Map() };
  if (!fs.existsSync(PARTS)) return out;
  for (const file of fs.readdirSync(PARTS).filter((f) => f.endsWith(".tsv")).sort()) {
    const lines = fs.readFileSync(path.join(PARTS, file), "utf8").split("\n");
    for (const line of lines) {
      if (!line.trim() || line.startsWith("#")) continue;
      const tab = line.indexOf("\t");
      if (tab < 0) continue;
      const key = line.slice(0, tab).trim();
      const value = line.slice(tab + 1);
      if (key.startsWith("pl:")) {
        const [, name, form] = key.split(":");
        if (!out.plurals.has(name)) out.plurals.set(name, {});
        out.plurals.get(name)[form] = value;
      } else {
        out.strings.set(key, value);
      }
    }
  }
  return out;
}

function main() {
  const baseline = readBaseline();
  const seed = loadSeed();
  const parts = loadParts();
  const translations = new Map([...seed, ...parts.strings]);

  const out = { format: 1, tag: "en", nativeName: "English", version: "1", translator: "QwenPaw Node", strings: {}, plurals: {} };
  const missing = [];
  const mismatch = [];

  for (const [key, zh] of baseline.strings) {
    const en = translations.get(key);
    if (!en || !en.trim()) {
      missing.push(key);
      continue;
    }
    if (JSON.stringify(signature(zh)) !== JSON.stringify(signature(en))) {
      mismatch.push(`${key}: ${JSON.stringify(signature(zh))} != ${JSON.stringify(signature(en))}`);
    }
    out.strings[key] = unescapeAndroid(en);
  }

  for (const [key, zh] of baseline.plurals) {
    const forms = parts.plurals.get(key);
    if (!forms || !forms.other) {
      missing.push(`pl:${key}`);
      continue;
    }
    if (forms.other && JSON.stringify(signature(zh)) !== JSON.stringify(signature(forms.other))) {
      mismatch.push(`pl:${key}.other: ${JSON.stringify(signature(zh))} != ${JSON.stringify(signature(forms.other))}`);
    }
    if (forms.one && JSON.stringify(signature(zh)) !== JSON.stringify(signature(forms.one))) {
      mismatch.push(`pl:${key}.one 占位符与中文不一致`);
    }
    out.plurals[key] = forms.one
      ? { one: unescapeAndroid(forms.one), other: unescapeAndroid(forms.other) }
      : { other: unescapeAndroid(forms.other) };
  }

  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  fs.writeFileSync(OUT, JSON.stringify(out, null, 1) + "\n", "utf8");

  console.log(
    `strings=${Object.keys(out.strings).length}/${baseline.strings.size} ` +
      `plurals=${Object.keys(out.plurals).length}/${baseline.plurals.size} ` +
      `missing=${missing.length} mismatch=${mismatch.length}`,
  );
  if (missing.length) console.log("missing sample:", missing.slice(0, 30).join(", "));
  if (mismatch.length) console.log("mismatch:\n" + mismatch.slice(0, 20).join("\n"));
  if (missing.length || mismatch.length) process.exit(1);
}

main();
