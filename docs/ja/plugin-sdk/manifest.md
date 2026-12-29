# プラグインマニフェスト

`plugin.json` は UTF-8 エンコード、最大 256 KB、ルートは JSON オブジェクトでなければなりません。未知のフィールドは無視されます。

## フィールド

| フィールド | 必須 | 説明 |
| --- | --- | --- |
| `format` | はい | 固定で `1` |
| `id` | はい | 逆ドメイン形式：`^[a-z][a-z0-9]*(\.[a-z0-9][a-z0-9_-]*)+$`。例：`io.example.notes` |
| `name` | はい | 表示名。空にできない |
| `version` | はい | 3 段の数字。例：`1.0.0` |
| `minAppVersion` | いいえ | 最低 App バージョン。各段は数字。例：`1.1` または `1.1.0` |
| `description` | いいえ | 概要 |
| `author` | いいえ | 作者 |
| `icon` | いいえ | パッケージ内アイコンの相対パス |
| `pages` | はい | 1〜16 個のページ |
| `handlers` | いいえ | `codeLanguages` と `mimeTypes`。各カテゴリ最大 16 項目 |
| `permissions` | いいえ | `storage`、`network`、`clipboard`、`qwenpawApi` |
| `storageScope` | いいえ | `global` または `agent`。デフォルト `global` |
| `i18n` | いいえ | 予約されたページタイトル翻訳テーブル |

## ページ

```json
{
  "id": "main",
  "title": "Notes",
  "entry": "ui/index.html",
  "icon": "icon.svg",
  "placements": ["console", "home", "tab"]
}
```

- `id`：`^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$`。同一プラグイン内で一意。
- `entry`：パッケージ内の相対 `.html` パス。`/` または `\` で始まらず、`\`、`:`、`%`、`..` パスセグメントを含められない。
- `placements`：少なくとも 1 項目。`console`、`home`、`tab` のいずれか。
- 1 つのプラグインで `tab` を宣言できるページは最大 1 つ。

## 検証エラーコード

| エラーコード | 意味 |
| --- | --- |
| `manifest_too_large` | 256 KB を超過 |
| `manifest_invalid_json` | 正当な JSON オブジェクトでない |
| `manifest_bad_format` | `format` が `1` でない |
| `manifest_bad_id` | プラグイン id が不正 |
| `manifest_bad_name` | 名前が空 |
| `manifest_bad_version` | バージョンが 3 段の数字でない |
| `manifest_bad_min_app_version` | 最低バージョンの形式が誤り |
| `manifest_bad_pages` | ページ数または構造のエラー |
| `manifest_bad_page_id` | ページ id が不正または重複 |
| `manifest_bad_entry` | エントリがパッケージ内の相対 HTML でない |
| `manifest_bad_placement` | 配置先が不明または欠落 |
| `manifest_bad_handlers` | handler 数が上限超過 |
| `manifest_unknown_permission` | 権限が不明 |
| `manifest_bad_storage_scope` | ストレージスコープが global/agent でない |
