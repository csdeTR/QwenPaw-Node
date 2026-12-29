# Language pack format

QwenPaw Node's interface languages are split into two layers: Simplified Chinese is compiled into the APK resources, while other languages are provided as language packs. English ships inside the APK; other languages are downloaded from the repository's [language-packs/](https://github.com/csdeTR/QwenPaw-Node/tree/master/language-packs) directory or imported from a file in the app.

A language pack is a JSON file that maps resource names (matching the `name` values in `app/src/main/res/values/strings_*.xml`) to translations. The app intercepts resource resolution at the Context layer: when an entry exists in the pack, its translation is used; otherwise it falls back to Simplified Chinese.

## File structure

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

| Field | Description |
| --- | --- |
| `format` | Format version, currently `1`; packs that do not match are rejected |
| `tag` | BCP-47 language tag, for example `ja`, `pt-BR` or `zh-Hans-CN`; cannot be `zh-CN`, `zh` or `en` (built-in languages) |
| `nativeName` | The language's name in that language, shown in the language list; cannot be empty, up to 40 characters |
| `version` | Version number of the pack itself, for display only |
| `translator` | Translator credit, optional |
| `strings` | Map from resource names to translations |
| `plurals` | Plural entries: map from resource names to CLDR quantity categories, with at least `other` |

## Rules

1. **Keys are stable.** Keys come from app resource names. Renaming a resource invalidates the corresponding key in older language packs (the app falls back to Chinese and reflects it in coverage); when updating a pack, compare against the latest `values/strings_*.xml`.
2. **Placeholders must match.** Use the same positional placeholders as Simplified Chinese (`%1$s`, `%2$d`); the order may change, but the count and type must match. Write a literal percent sign as `%%`. The app validates key by key on import and rejects a pack on mismatch.
3. **Plural entries must provide at least `other`.** Languages that need singular/plural forms can add `one`, `few`, `many` and other categories; the app selects categories by CLDR rules and falls back to `other` when a category is missing.
4. **Unknown keys are ignored.** The coverage shown in the list uses "the key set of the bundled English pack" as the denominator: the lower the hit count, the more the pack differs from this version's strings.
5. **Only left-to-right languages are supported.** RTL language tags are rejected.
6. **File limit 4 MB, entry limit 8000.**
7. Language packs can only provide copy; they cannot change content cached by the system, such as the launcher name or notification channel names.

## Download directory

`language-packs/index.json` is the catalog read by "Download language packs" in the app:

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

- `file` is resolved relative to the index address, or can be an absolute URL.
- Downloads are verified against `sha256` and the size limit, then go through the same structure and placeholder validation as imports.
- When `minAppVersionCode` is higher than the current client, the entry shows "Update the app before downloading".
- As of 2026-12-30 the repository includes Japanese (`ja.json`, 5,396 strings, 74 plural groups, 100% coverage); the in-app "Download language packs" list shows this entry, and it can also be imported from a file.
- The Japanese pack follows the terminology of the QwenPaw web console's Japanese resources; Node-specific strings without a console counterpart are translated separately. Language packs are generated against the current resource key set, so newly added copy falls back to Chinese for now.

## Generating the bundled English pack for this repository

The English pack `app/src/main/assets/language-packs/en.json` is merged from two parts:

1. `scripts/tools/console_i18n_seed.js`: extracts the official English copy from the upstream QwenPaw web console build artifacts, matches it against Simplified Chinese by text and produces a seed draft (`draft/console-seed-en.json`, local only).
2. `draft/en_parts/*.tsv`: manual translation supplements (`resource name<TAB>translation`; plurals are written as `pl:<name>:one` / `pl:<name>:other`).

`node scripts/tools/build_english_pack.js` merges the two, validates coverage and placeholders, and writes the bundled pack; `BundledEnglishPackTest` repeats these assertions in unit tests and is the gate before committing.

This flow is one-off: `draft/` is not versioned, and the script cannot be rerun on a clean clone. Once `en.json` has been generated it is the single source of truth; edit it directly for day-to-day copy changes, use `BundledEnglishPackTest` as the gate, and do not run this script again.
