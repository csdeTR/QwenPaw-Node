# Market Index

The plugin marketplace displays each source independently. Each source is an `index.json` URL; the official source is displayed as "QwenPaw Node".

## Format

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

- `format` defaults to `0` when absent; explicit versions accept only `0` or `1`.
- `url` and `icon` may be relative addresses and are resolved against the index URL.
- `sha256` is used for pre-install validation; when absent, validation is skipped. `size` is for display only and does not participate in validation.
- The index is at most 512 KB.

## Sources

Users can add multiple sources. Different sources are displayed separately and are never mixed into one list; the official source cannot be deleted.

## Relative addresses

Relative addresses are always resolved against the directory containing `index.json`. When publishing, place the zip and icons next to the index or in a subdirectory; there is no need to write an absolute domain.

## Cross-repository absolute addresses

When the zip and icons are hosted in a separate repository, `url` and `icon` must be absolute addresses (for example, the GitHub raw address of that repository); relative addresses are resolved against the repository containing the index and will 404. The "Plugin Feature Self-Test" entry in the official catalog uses this form: its package and source live in a separate repository, and the `sha256` and `size` in the entry are taken from that repository's actual packaging output.
