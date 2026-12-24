#!/usr/bin/env node
// 把一个插件目录打成 zip，并输出可直接放进 index.json 的条目。
//
// 用法：node scripts/package-plugin.mjs <插件目录> [输出目录]
// 依赖系统 zip 命令（与仓库发布脚本共用）。

import { createHash } from "node:crypto";
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync, statSync } from "node:fs";
import { basename, join, resolve } from "node:path";

const sourceDir = process.argv[2];
if (!sourceDir) {
  console.error("用法：node scripts/package-plugin.mjs <插件目录> [输出目录]");
  process.exit(2);
}

const root = resolve(sourceDir);
const manifestPath = join(root, "plugin.json");
const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
if (manifest.format !== 1 || !manifest.id || !manifest.version) {
  console.error("plugin.json 缺少 format/id/version");
  process.exit(2);
}

const outDir = resolve(process.argv[3] || "packages");
mkdirSync(outDir, { recursive: true });
const zipName = `${manifest.id}-${manifest.version}.zip`;
const zipPath = join(outDir, zipName);
execFileSync("zip", ["-qr", zipPath, "."], { cwd: root });

const bytes = readFileSync(zipPath);
const sha256 = createHash("sha256").update(bytes).digest("hex");
const entry = {
  id: manifest.id,
  name: manifest.name,
  description: manifest.description || "",
  version: manifest.version,
  minAppVersion: manifest.minAppVersion || "1.1.0",
  author: manifest.author || "",
  icon: manifest.icon || "",
  url: `packages/${zipName}`,
  sha256,
  size: statSync(zipPath).size,
  category: manifest.category || "",
  tags: manifest.tags || [],
};

console.log(JSON.stringify(entry, null, 2));
console.error(`已生成 ${zipPath}（${entry.size} B）`);
