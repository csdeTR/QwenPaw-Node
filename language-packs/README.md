# 语言包目录

QwenPaw Node 的语言与 APK 资源解耦：简体中文编译进应用，英语随 APK 内置，
其余语言从这个目录按需下载，也可以在应用内从文件导入。

- `index.json`：应用「设置 → 界面语言 → 下载语言包」读取的目录。
- `*.json`：语言包本体，格式与校验规则见 [docs/language-packs.md](../docs/language-packs.md)。

截至 2026-12-30，`index.json` 收录日本語（`ja.json`，5,396 条字符串、74 组复数），
应用内「下载语言包」会显示该条目；也可以从文件导入。

新增语言包：

1. 以简体中文为基线准备 `strings` 与 `plurals`，键名取自
   `app/src/main/res/values/strings_*.xml` 的资源名。
2. 复数至少提供 `other`；英语等需要 `one` 的语言同时提供 `one`。
3. 计算 sha256 与字节数，把条目加入 `index.json` 的 `packs` 数组，
   包文件放在本目录下，`file` 写相对路径。
4. `minAppVersionCode` 用于限制最低客户端版本；不满足时应用内显示
   「需要更新应用后下载」。
