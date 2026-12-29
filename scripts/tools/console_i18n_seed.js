#!/usr/bin/env node
/*
 * 上游 QwenPaw Console 文案种子工具（手动运行，不进构建）。
 *
 * 读取 qp-test 容器里的 console 产物：
 *   - `<lang>-*.js`：纯数据块（段对象 + 具名导出），ja/ru/pt-BR/id/vi 直接解析；
 *   - English 是源语言，按功能内联在大量 `*.js` 分块里，通过「段键集重合 + 相邻键锚定」提取。
 *
 * 然后与 app/src/main/res/values 下的简体中文文案做匹配（占位符掩码 + 标点归一），
 * 输出三档草稿：ok（一致）、review（多候选，取多数）、missing（需人工翻译）。
 *
 * 用法：
 *   node scripts/tools/console_i18n_seed.js                 # 目标 en
 *   node scripts/tools/console_i18n_seed.js --target ja
 *   node scripts/tools/console_i18n_seed.js --out draft/seed-en.json
 */
"use strict";

const fs = require("fs");
const os = require("os");
const path = require("path");
const vm = require("vm");
const { execFileSync } = require("child_process");

const ASSETS =
  process.env.QWENPAW_CONSOLE_ASSETS ||
  path.join(
    os.homedir(),
    ".qwenpaw/venv/lib/python3.12/site-packages/qwenpaw/console/assets",
  );
const ROOT = path.resolve(__dirname, "..", "..");
const VALUES_DIR = path.join(ROOT, "app", "src", "main", "res", "values");

const args = process.argv.slice(2);
function argValue(name, fallback) {
  const i = args.indexOf(name);
  return i >= 0 && i + 1 < args.length ? args[i + 1] : fallback;
}
const target = argValue("--target", "en");
const outFile = argValue("--out", path.join(ROOT, "draft", `console-seed-${target}.json`));

/** 中文词条所在的数据块（文件名前缀随构建哈希变化，用前缀匹配；排除 dayjs 的 zh-cn 语言包）。 */
const ZH_CHUNK = /^zh-(?!cn-)[A-Za-z0-9_-]+\.js$/;

function lxd(command) {
  return execFileSync("internal/scripts/lxd.sh", ["exec", "qp-test", "--", "bash", "-c", command], {
    cwd: ROOT,
    maxBuffer: 256 * 1024 * 1024,
  }).toString();
}

function findChunk(regex) {
  const names = lxd(`cd ${ASSETS} && ls`).split("\n").map((s) => s.trim()).filter(Boolean);
  return names.find((n) => regex.test(n)) || null;
}

function cat(name) {
  return lxd(`cat ${ASSETS}/${name}`);
}

function parseSections(raw) {
  const em = raw.match(/export\s*\{([\s\S]*?)\}\s*;?\s*$/);
  if (!em) throw new Error("chunk 末尾没有 export 子句");
  const pairs = em[1]
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean)
    .map((s) => {
      const p = s.split(/\s+as\s+/);
      return p.length === 2 ? [p[0], p[1]] : [p[0], p[0]];
    });
  const src = raw.slice(0, raw.length - em[0].length);
  const names = [...new Set(pairs.map((p) => p[0]))];
  const locals = vm.runInNewContext(
    src + "\n;({" + names.map((n) => n + ":" + n).join(",") + "})",
    {},
  );
  const out = {};
  for (const [local, exported] of pairs) if (exported !== "default") out[exported] = locals[local];
  return out;
}

function flatten(prefix, value, acc) {
  if (value === null || value === undefined) return;
  if (typeof value === "string") {
    acc[prefix] = value;
    return;
  }
  if (Array.isArray(value)) {
    value.forEach((v, i) => flatten(prefix ? `${prefix}.${i}` : String(i), v, acc));
    return;
  }
  if (typeof value === "object") {
    for (const k of Object.keys(value)) flatten(prefix ? `${prefix}.${k}` : k, value[k], acc);
  }
}

/** 归一化：去 CDATA、Android 转义、压缩空白。 */
function normBase(input) {
  let s = String(input);
  s = s.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1");
  s = s
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'");
  s = s.replace(/\\([\\'"n@])/g, (_, c) => (c === "n" ? " " : c));
  return s.replace(/\s+/g, " ").trim();
}

/** 匹配用的签名：掩码占位符，去掉尾部标点。 */
function normMatch(input) {
  let s = normBase(input);
  s = s.replace(/%(\d+\$)?[sd]/g, "\u0001").replace(/\{[^{}]*\}/g, "\u0001");
  s = s.replace(/[。．.！!？?：:；;，,、\s…]+$/g, "");
  s = s.replace(/^[「『“"']+/, "").replace(/[」』”"']+$/, "");
  s = s.replace(/…{2,}/g, "…");
  return s.replace(/\s+/g, " ").trim();
}

function unescapeXmlAttr(value) {
  return value.replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&");
}

function readAppStrings() {
  const strings = [];
  const plurals = [];
  for (const file of fs.readdirSync(VALUES_DIR).filter((f) => f.endsWith(".xml"))) {
    const text = fs.readFileSync(path.join(VALUES_DIR, file), "utf8");
    const strRe = /<string\b([^>]*)>([\s\S]*?)<\/string>/g;
    let m;
    while ((m = strRe.exec(text))) {
      if (/translatable\s*=\s*"false"/.test(m[1])) continue;
      const name = (m[1].match(/name\s*=\s*"([^"]+)"/) || [])[1];
      if (name) strings.push({ file, name, text: normBase(m[2]) });
    }
    const pluralRe = /<plurals\b([^>]*)>([\s\S]*?)<\/plurals>/g;
    while ((m = pluralRe.exec(text))) {
      const name = (m[1].match(/name\s*=\s*"([^"]+)"/) || [])[1];
      if (!name) continue;
      const itemRe = /<item\b[^>]*>([\s\S]*?)<\/item>/g;
      let item;
      while ((item = itemRe.exec(m[2]))) {
        plurals.push({ file, name, text: normBase(item[1]) });
      }
    }
  }
  return { strings, plurals };
}

/** 从一个 JS 分块里抽取 `ident:"字符串"` 与相邻键对。 */
function extractFileMap(text) {
  const single = new Map();
  const pair = new Map();
  const re = /([A-Za-z_$][A-Za-z0-9_$]*):"((?:[^"\\]|\\.)*)"(?:\s*,\s*([A-Za-z_$][A-Za-z0-9_$]*)\s*:)?/g;
  let m;
  while ((m = re.exec(text))) {
    const key = m[1];
    const value = m[2];
    if (!single.has(key)) single.set(key, new Set());
    single.get(key).add(value);
    if (m[3]) {
      const pk = `${key}\u0002${m[3]}`;
      if (!pair.has(pk)) pair.set(pk, new Set());
      pair.get(pk).add(value);
    }
  }
  return { single, pair, text };
}

function main() {
  const zhName = findChunk(ZH_CHUNK);
  if (!zhName) throw new Error("未找到中文数据块");
  const zh = parseSections(cat(zhName));
  const zhSections = {};
  for (const section of Object.keys(zh)) {
    const flat = {};
    flatten("", zh[section], flat);
    zhSections[section] = flat;
  }

  let enSections = null;
  if (target === "en") {
    // 排除各语言数据块与 dayjs 等第三方 locale，只保留源文案所在分块。
    const listing = lxd(`cd ${ASSETS} && for f in *.js; do printf '%s\\n' "$f"; done`)
      .split("\n")
      .map((s) => s.trim())
      .filter((n) => n && n.endsWith(".js"))
      .filter((n) => !/^(zh|ja|ru|pt-BR|id|vi)[-_]/.test(n));
    let stream = "";
    // 分批读取，避免一次输出过大。
    const BATCH = 60;
    for (let i = 0; i < listing.length; i += BATCH) {
      const batch = listing.slice(i, i + BATCH);
      const cmd =
        `cd ${ASSETS} && for f in ${batch.join(" ")}; do printf '\\n===FILE:%s===\\n' "$f"; cat "$f"; done`;
      stream += "\n" + lxd(cmd);
    }
    const files = stream.split(/\n===FILE:(.+?)===\n/);
    // split 结果：["", name1, body1, name2, body2, ...]
    const maps = [];
    for (let i = 1; i < files.length; i += 2) {
      const name = files[i];
      const body = files[i + 1] || "";
      maps.push({ name, ...extractFileMap(body) });
    }
    // 每段选择叶键重合度最高的分块，再按叶键（最后一段）取值。
    // 段内嵌套对象会在中文块里展开成 `loopMode.builtIn` 这类点号键，
    // 而英文源对象里保留同名的叶键，所以对齐时必须只用最后一段。
    const enFlat = {};
    const reviewLookup = {};
    const sectionFiles = {};
    const leafOf = (key) => (key.includes(".") ? key.slice(key.lastIndexOf(".") + 1) : key);
    const globalSingle = new Map();
    for (const map of maps) {
      for (const [k, set] of map.single) {
        if (!globalSingle.has(k)) globalSingle.set(k, new Set());
        for (const v of set) globalSingle.get(k).add(v);
      }
    }
    for (const section of Object.keys(zhSections)) {
      const zhKeys = Object.keys(zhSections[section]);
      const leaves = zhKeys.map(leafOf);
      const leafSet = new Set(leaves);
      let best = null;
      let bestOverlap = 0;
      for (const map of maps) {
        let hit = 0;
        for (const k of map.single.keys()) if (leafSet.has(k)) hit++;
        const ratio = hit / Math.max(1, leafSet.size);
        if (ratio > bestOverlap) {
          bestOverlap = ratio;
          best = map;
        }
      }
      if (best && bestOverlap >= 0.25) sectionFiles[section] = { file: best.name, overlap: Number(bestOverlap.toFixed(2)) };
      for (let i = 0; i < zhKeys.length; i++) {
        const fullKey = zhKeys[i];
        const leaf = leaves[i];
        const nextLeaf = i + 1 < leaves.length ? leaves[i + 1] : null;
        let value = null;
        if (best) {
          if (nextLeaf) {
            const p = best.pair.get(`${leaf}\u0002${nextLeaf}`);
            if (p && p.size === 1) value = [...p][0];
          }
          if (value === null) {
            const s = best.single.get(leaf);
            if (s && s.size === 1) value = [...s][0];
          }
        }
        if (value === null) {
          const s = globalSingle.get(leaf);
          if (s && s.size === 1) value = [...s][0];
          else if (s) reviewLookup[`${section}.${fullKey}`] = [...s].slice(0, 6);
        }
        if (value !== null) enFlat[`${section}.${fullKey}`] = value;
      }
    }
    console.error(
      `en 源提取：${maps.length} 个分块，${Object.keys(enFlat).length} 个词条，` +
        `${Object.keys(sectionFiles).length}/${Object.keys(zhSections).length} 个段匹配`,
    );
    reviewLookup.__global = true;
    enSections = { flat: enFlat, sectionFiles, files: maps.length, review: reviewLookup };
  } else {
    const name = findChunk(new RegExp(`^${target.replace(/[-]/g, "\\-")}-[A-Za-z0-9_-]+\\.js$`));
    if (!name) throw new Error(`未找到 ${target} 数据块`);
    const sections = parseSections(cat(name));
    const flat = {};
    for (const section of Object.keys(zhSections)) {
      const src = sections[section];
      if (!src) continue;
      const local = {};
      flatten("", src, local);
      for (const [k, v] of Object.entries(local)) flat[`${section}.${k}`] = v;
    }
    enSections = { flat, sectionFiles: {}, files: 1 };
  }

  const { strings, plurals } = readAppStrings();
  const zhFlat = {};
  for (const [section, flat] of Object.entries(zhSections)) {
    for (const [k, v] of Object.entries(flat)) zhFlat[`${section}.${k}`] = v;
  }
  const index = new Map();
  for (const [key, text] of Object.entries(zhFlat)) {
    const sig = normMatch(text);
    if (!sig) continue;
    if (!index.has(sig)) index.set(sig, []);
    index.get(sig).push(key);
  }

  const ok = {};
  const review = {};
  const missing = [];
  let matched = 0;
  for (const item of strings) {
    const candidates = index.get(normMatch(item.text)) || null;
    if (!candidates) {
      missing.push(item.name);
      continue;
    }
    matched++;
    const values = [];
    for (const key of candidates) {
      const v = enSections.flat[key];
      if (typeof v === "string" && v) values.push({ key, value: v });
    }
    if (values.length === 0) {
      missing.push(item.name);
      continue;
    }
    const distinct = [...new Set(values.map((v) => v.value))];
    if (distinct.length === 1) {
      ok[item.name] = { en: distinct[0], from: values[0].key };
    } else {
      const counts = new Map();
      for (const v of values) counts.set(v.value, (counts.get(v.value) || 0) + 1);
      const sorted = [...counts.entries()].sort((a, b) => b[1] - a[1]);
      review[item.name] = {
        suggested: sorted[0][0],
        candidates: sorted.slice(0, 4).map(([value, count]) => ({ value, count })),
        from: values.map((v) => v.key).slice(0, 6),
      };
    }
  }

  // 复数无法直接复用（console 不区分 CLDR 类别），全部登记给人工。
  const missingPlurals = [...new Set(plurals.map((p) => p.name))];

  const result = {
    target,
    source: {
      zhChunk: zhName,
      zhSections: Object.keys(zhSections).length,
      zhKeys: Object.keys(zhFlat).length,
      enSource: enSections ? { files: enSections.files, sectionFiles: enSections.sectionFiles } : null,
    },
    stats: {
      appStrings: strings.length,
      appPlurals: missingPlurals.length,
      matched,
      ok: Object.keys(ok).length,
      review: Object.keys(review).length,
      missing: missing.length,
    },
    ok,
    review,
    missing,
    missingPlurals,
  };
  fs.mkdirSync(path.dirname(outFile), { recursive: true });
  fs.writeFileSync(outFile, JSON.stringify(result, null, 1), "utf8");
  console.error(
    `已写入 ${path.relative(ROOT, outFile)}：ok=${result.stats.ok} review=${result.stats.review} ` +
      `missing=${result.stats.missing} plurals=${result.stats.appPlurals}`,
  );
}

main();
