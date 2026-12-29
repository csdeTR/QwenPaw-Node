# 语言包格式

QwenPaw Node 的界面语言分两层：简体中文编译进 APK 资源，其余语言以语言包形式提供。English 随 APK 内置，其他语言从仓库的 [language-packs/](https://github.com/csdeTR/QwenPaw-Node/tree/master/language-packs) 目录下载，或在应用内从文件导入。

语言包是 JSON 文件，按资源名（与 `app/src/main/res/values/strings_*.xml` 中的 `name` 一致）映射到译文。应用在 Context 层拦截资源解析：命中包内词条时使用译文，未命中时回退简体中文。

## 文件结构

```json
{
  "format": 1,
  "tag": "ja",
  "nativeName": "日本語",
  "version": "1",
  "translator": "your name",
  "strings": {
    "action_cancel": "キャンセル",
    "notify_done_title": "返信が完了しました · %1$s"
  },
  "plurals": {
    "chatlist_selected_count": {
      "one": "%1$d 件選択中",
      "other": "%1$d 件選択中"
    }
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `format` | 格式版本，当前为 `1`；不匹配的包会被拒绝 |
| `tag` | BCP-47 语言标签，例如 `ja`、`pt-BR`、`zh-Hans-CN`；不能是 `zh-CN`、`zh` 或 `en`（内置语言） |
| `nativeName` | 语言自称，显示在语言列表里；不能为空，最多 40 字符 |
| `version` | 包自身的版本号，仅用于展示 |
| `translator` | 译者署名，可选 |
| `strings` | 资源名到译文的映射 |
| `plurals` | 数词条：资源名到 CLDR 数量类别的映射，至少要有 `other` |

## 规则

1. **键名稳定。** 键取自应用资源名。重命名资源会让旧语言包的对应键失效（应用会回退中文并在覆盖率里体现），升级语言包时请对照最新 `values/strings_*.xml`。
2. **占位符必须对齐。** 使用与简体中文相同的带位置占位符（`%1$s`、`%2$d`），顺序可调整但数量与类型必须一致。字面百分号写成 `%%`。应用会在导入时逐键校验，不一致会拒绝安装。
3. **数词条至少提供 `other`。** 需要单复数的语言再补 `one`、`few`、`many` 等类别；应用按 CLDR 规则选择类别，缺类别时回退 `other`。
4. **未知键会被忽略。** 列表里显示的覆盖率以「内置英语包的键集」为分母：命中数越低说明语言包与本版应用的词条差异越大。
5. **只支持从左到右书写的语言。** RTL 语言标签会被拒绝。
6. **文件上限 4 MB、词条上限 8000。**
7. 语言包只能提供文案，不能影响启动器名称、通知渠道名等由系统缓存的内容。

## 下载目录

`language-packs/index.json` 是应用内「下载语言包」读取的目录：

```json
{
  "format": 1,
  "packs": [
    {
      "tag": "ja",
      "nativeName": "日本語",
      "version": "1",
      "file": "ja.json",
      "sha256": "…",
      "sizeBytes": 123456,
      "minAppVersionCode": 30
    }
  ]
}
```

- `file` 相对索引地址解析，也可以写绝对 URL。
- 下载后会按 `sha256` 与体积上限校验，再走与导入相同的结构与占位符校验。
- `minAppVersionCode` 高于当前客户端时显示「需要更新应用后下载」。
- 截至 2026-12-30，仓库收录日本語（`ja.json`，5,396 条字符串、74 组复数，覆盖率 100%）；应用内「下载语言包」会显示该条目，也可从文件导入。
- 日本語包的术语以 QwenPaw Web 控制台日语资源为准；控制台没有对应文案的 Node 自有词条另行翻译。语言包按当前资源键集生成，后续新增文案会暂时回退中文。

## 生成本仓库的英语内置包

英语包 `app/src/main/assets/language-packs/en.json` 由两部分合并：

1. `scripts/tools/console_i18n_seed.js`：从上游 QwenPaw Web 控制台的产物里提取官方英文文案，与简体中文按文本匹配后给出种子草稿（`draft/console-seed-en.json`，仅本地）。
2. `draft/en_parts/*.tsv`：人工翻译补充（`资源名<TAB>译文`；数词条写作 `pl:<名>:one` / `pl:<名>:other`）。

`node scripts/tools/build_english_pack.js` 合并两者、校验覆盖率与占位符并写出内置包；`BundledEnglishPackTest` 在单元测试里重复这些断言，是提交前的门禁。

这套流程是一次性的：`draft/` 不进版本库，脚本在干净的 clone 上无法重跑。`en.json` 生成之后即为唯一事实来源，日常改词条直接编辑它，以 `BundledEnglishPackTest` 为门禁，不要再运行此脚本。
