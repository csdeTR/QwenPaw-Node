# 市场索引

插件市场按来源独立展示。每个来源是一个 `index.json` 地址；官方来源显示为「QwenPaw Node」。

## 格式

```json
{
  "format": 1,
  "name": "QwenPaw Node 插件目录",
  "plugins": [
    {
      "id": "io.qwenpaw.plantuml",
      "name": "PlantUML",
      "version": "1.0.0",
      "minAppVersion": "1.1.0",
      "description": "PlantUML 预览",
      "author": "QwenPaw",
      "icon": "icons/plantuml.svg",
      "url": "packages/plantuml-1.0.0.zip",
      "sha256": "…",
      "size": 3689
    }
  ]
}
```

- `format` 缺省按 `0` 处理；显式版本只接受 `0` 或 `1`。
- `url` 与 `icon` 可以是相对地址，按索引地址解析。
- `sha256` 与 `size` 用于安装前校验；缺失时跳过校验。
- 索引最大 512 KB。

## 来源

用户可添加多个来源。不同来源分别展示，不混用列表；官方来源不可删除。

## 相对地址

相对地址始终相对于 `index.json` 所在目录解析。发布时把 zip 与图标放在索引同级或子目录即可，不需要写绝对域名。
