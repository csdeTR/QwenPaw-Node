# Packaging & Release

## Using the script

```bash
node plugins/scripts/package-plugin.mjs plugins/source/plantuml
```

The script produces:

- `plugins/packages/<id>-<version>.zip`
- the zip's SHA-256 and size
- an entry ready to paste into `index.json`

## Package limits

| Item | Limit |
| --- | --- |
| zip file | 20 MB |
| Total size after extraction | 50 MB |
| Number of entries | 2000 |
| Single file | 16 MB |
| `plugin.json` | 256 KB |

Packages exceeding these limits are rejected during installation.

## Publishing checklist

1. `plugin.json`'s `id`, `version`, `minAppVersion`, and page entries are correct.
2. All entry HTML files and referenced static assets are inside the zip.
3. Developer mode is off and pages do not show the `DEV` badge.
4. Install from the zip on a real device or emulator and open every placement.
5. Update `sha256` and `size` in `index.json`.
