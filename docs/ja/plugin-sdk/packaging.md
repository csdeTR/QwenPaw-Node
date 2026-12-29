# パッケージングと公開

## スクリプトの使用

```bash
node plugins/scripts/package-plugin.mjs plugins/source/plantuml
```

スクリプトは以下を生成します：

- `plugins/packages/<id>-<version>.zip`
- zip の SHA-256 とサイズ
- `index.json` にそのまま入れられるエントリ

## パッケージ制限

| 項目 | 制限 |
| --- | --- |
| zip ファイル | 20 MB |
| 解凍後の合計サイズ | 50 MB |
| エントリ数 | 2000 |
| 単一ファイル | 16 MB |
| `plugin.json` | 256 KB |

制限を超えるとインストール段階で拒否されます。

## 公開チェック

1. `plugin.json` の `id`、`version`、`minAppVersion` とページエントリが正しい。
2. すべてのエントリ HTML と参照される静的リソースが zip 内にある。
3. 開発者モードが無効で、ページに `DEV` マークがない。
4. 実機またはエミュレータで zip からインストールし、各 placement を開く。
5. `index.json` の `sha256` と `size` を更新する。
