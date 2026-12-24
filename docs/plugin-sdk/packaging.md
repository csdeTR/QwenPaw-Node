# 打包与发布

## 使用脚本

```bash
node plugins/scripts/package-plugin.mjs plugins/source/plantuml
```

脚本会生成：

- `plugins/packages/<id>-<version>.zip`
- zip 的 SHA-256 与大小
- 可直接放入 `index.json` 的条目

## 包限制

| 项目 | 限制 |
| --- | --- |
| zip 文件 | 20 MB |
| 解压后总大小 | 50 MB |
| 条目数 | 2000 |
| 单个文件 | 16 MB |
| `plugin.json` | 256 KB |

超过限制会在安装阶段被拒绝。

## 发布检查

1. `plugin.json` 的 `id`、`version`、`minAppVersion` 与页面 entry 正确。
2. 所有入口 HTML 与引用的静态资源都在 zip 内。
3. 开发者模式已关闭，页面没有 `DEV` 标记。
4. 在真机或模拟器上从 zip 安装并打开每个 placement。
5. 更新 `index.json` 的 `sha256` 与 `size`。
