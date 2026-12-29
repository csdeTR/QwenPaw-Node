# アーキテクチャ説明

本文は、本リポジトリのコードを変更する開発者に向けて、レイヤー構造、ディレクトリの役割、状態が各レイヤー間をどのように流れるか、およびいくつかの直感的でないエンジニアリング判断の理由を説明します。

まずプロジェクトを動かしたい場合は [README](https://github.com/csdeTR/QwenPaw-Node/blob/master/README.md) を参照してください。サーバー API の形状と既知の失敗パターンは [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md)、UI 層の規約と性能測定の基準は [ui-guidelines.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/ui-guidelines.md) を参照してください。

以下はテーマごとに 8 ページに分かれています：

- [全体のレイヤー構成](architecture/layers.md)
- [ディレクトリの役割](architecture/directories.md)
- [状態の流れ](architecture/state-flow.md)
- [ローカル永続化](architecture/persistence.md)
- [いくつかの直感的でないエンジニアリング判断](architecture/decisions.md)
- [アドレス解決とネットワーク認識](architecture/address-resolution.md)
- [テスト](architecture/testing.md)
- [UI 層の規約](architecture/ui-conventions.md)
