# QwenPaw Node 插件目录

这里存放 QwenPaw Node 官方插件市场的静态索引与插件包。

- `index.json`：应用默认读取的索引；`BuildConfig.PLUGIN_INDEX_URL` 指向该文件的 raw 地址。
- `packages/`：插件 zip 包，按 `<id>-<version>.zip` 命名。
- 索引条目中的 `url` 与 `icon` 可以使用相对路径，应用会按索引地址解析。

插件格式、权限与开发方式见 [插件开发文档](../docs/plugin-sdk/README.md)。

生成索引与打包：

```bash
node scripts/package-plugin.mjs <插件目录> > /tmp/entry.json
```

把生成的条目合并进 `index.json` 的 `plugins` 数组，并把 zip 放到 `packages/`。
