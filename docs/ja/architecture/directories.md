# ディレクトリの役割

| パス | 役割 | ここを変更すべきとき |
| --- | --- | --- |
| `data/local/` | Room データベース（下書き、オフラインメッセージキャッシュ、送信待ちメッセージ）と `InstanceStore`（インスタンス設定とトークンの暗号化保存） | ローカル永続化フィールドを追加するとき、または認証情報の保存方法を変更するとき |
| `data/model/` | サーバー DTO。`kotlinx.serialization` を使用 | サーバーフィールドの追加・削除、または新しい API に新しいモデルが必要なとき |
| `data/remote/` | `QwenPawApi`（すべての HTTP エンドポイント）、`ChatStreamClient`（SSE 接続）、`ServerAvatarClient`（サーバーアバターキャッシュ）、`DownloadClient`（`OutputStream` へのストリーミングダウンロード） | 新しいエンドポイントの追加、またはリクエストヘッダー、タイムアウト、リトライ方針の調整時 |
| `data/stream/` | SSE 解析チェーン：`SseReader` → `ChatEventParser` → `StreamAccumulator`。`HistoryMapper` は履歴 API の戻り値をレンダリング単位にマッピング | サーバーのフレーム形式が変わったとき、またはある種のコンテンツが正しく分類されていないと判明したとき |
| `data/channel/` | チャンネル接続：`ChannelAuth`（QR 認証状態の判定）、`ChannelForm` / `ChannelFormCatalog`（設定フォームとフィールド規則）、`PydanticErrorText`（サーバー検証エラーの変換） | チャンネル接続方式や設定フィールドが変わったとき |
| `data/languagepack/` | 言語パック：`LanguagePack`（ファイル形式）、`LanguagePackStore`（組み込みパックとインポートパックの読み込み・インストール・削除）、`PackCatalog` / `PackValidator`（ダウンロードインデックスと検証） | 言語パックの形式、インストール規則、言語一覧が変わったとき |
| `data/localmodel/` | `LocalModelProgress`（ローカルモデルのダウンロード進捗の換算と状態文言） | ダウンロード進捗の表示や状態文言を調整するとき |
| `data/qr/` | ペアリング QR コード：`PairPayload`（アドレス、トークン、リバースプロキシ認証情報の解析）、`TokenClaims`（トークンペイロード）、`AgentScopeQr`（プラットフォーム QR コードの認識） | ペアリングコードの形式や QR 読み取り規則が変わったとき |
| `data/terminal/` | ターミナルと SSH：`AddressTunnelGateway`（アドレス単位のトンネル）、`SshTransport`（直接接続とプラグインリレー）、`TerminalStore`、SSH 鍵・ホストフィンガープリント・認証情報の保存 | ターミナル、SSH、トンネルの動作が変わったとき |
| `data/update/` | `UpdateChecker`（バージョンチェックと更新元の解決） | 更新元やバージョン比較規則が変わったとき |
| `data/`（ルート） | `NetworkMonitor`（ネットワーク種別と接続性）、`InstanceRepository`（マルチインスタンスとアドレス解決）、`AddressChain` / `AddressFallback`（複数アドレスのフォールバック）、`AddressProbePlan`（プローブタイムアウトの段階分け） | アドレスの優先順位、フォールバック戦略、ネットワーク認識を変更するとき |
| `data/plugin/` | `PluginProbe`（連携プラグインの検出と機能判定）、`BridgeEvents`（プラグインイベントストリームの解析） | プラグイン capability の追加・削除、または検出規則が変わったとき |
| `data/transcription/` | `TranscriptionProbe`（サーバー音声文字起こしの可用性判定とキャッシュ） | 文字起こしの利用条件が変わったとき、またはサーバーに新しい段階が追加されたとき |
| `avatar/` | `AvatarStore`（アバターファイル）、`AvatarIntake`（GIF 判定と EXIF 補正）、`CropGeometry`（トリミング換算）、`AvatarCropScreen`（トリミング画面）、`ChatIconStore`（会話アイコン） | アバター仕様、トリミング操作、画像処理方法を調整するとき |
| `log/` | `RunLog`（プロセス内リングバッファ）、`LoggingInterceptor`、`LogImporter` | ログカテゴリの追加、エクスポート形式やマスキング規則の変更時 |
| `ui/`（ルート） | アプリレベルの状態と共通表示ユーティリティ：`AppViewModel`（インスタンス接続、外観、言語、ホーム設定）、`AppVisibility`、`TimeLabels`、`LocalCopy`、`ArchiveTip` | アプリレベルの状態や時刻・ローカライズ表示を変更するとき |
| `ui/chat/` | 会話ページ、会話一覧とグループ、入力バー、Markdown レンダリング、ツールカード、メッセージバブルとアバター、音声オーバーレイ | ほとんどの UI 変更の対象 |
| `ui/settings/` | インスタンス接続フォーム、アドレス管理、設定ページ、エージェント選択、モデルとプロバイダー（`ModelsViewModel` / `ModelsScreen`、`ModelCatalog.modelChoicesOf` を含む） | 設定項目の追加・削除、または接続フローが変わったとき |
| `ui/acl/` | アクセス制御ページ：チャットチャンネルとメールの承認待ちキュー、リストの追加・削除 | ACL エンドポイントや規則が変わったとき |
| `ui/agents/` | エージェント一覧、プロフィール、新規作成、ポータブルパッケージのインポート・エクスポート、背景画像とローカル表示（`AgentPresentationStore`） | エージェントプロフィールやインポート・エクスポートのフローが変わったとき |
| `ui/apps/` | アプリセンター：PawApp 一覧、公式アプリ、アプリマーケットと iframe アドレス解決 | アプリマーケットや PawApp のエントリが変わったとき |
| `ui/backup/` | バックアップ：一覧、作成、エクスポート、インポート、復元、エージェントのエクスポート | バックアップエンドポイントや復元フローが変わったとき |
| `ui/channels/` | 通信チャンネル：一覧、設定フォーム、QR 認証、プラグインのインストール/修復 | チャンネル機能や設定フォームが変わったとき |
| `ui/checkpoint/` | チェックポイント：自動オン/オフ、タイムライン、手動スナップショット、ロールバック、クリーンアップ | チェックポイントエンドポイントや操作が変わったとき |
| `ui/common/` | 共通ダイアログ、エディター、WebView コンテナ、元に戻すバー、フォーム検証などページ横断コンポーネント | 共通コンポーネントを追加・調整するとき |
| `ui/console/` | コンソール：エントリ一覧、ホーム、サブページ、デバッグページ | コンソールのエントリやスコープが変わったとき |
| `ui/design/` | Qwen デザインコンポーネントとサイズ、セマンティックトークン（`QwenTokens`、`QwenDialog`、`QwenContentSheet` など） | 共通のビジュアルコンポーネントを調整するとき |
| `ui/diagnostics/` | 接続診断：アドレス単位の TCP、SSH トンネル、QwenPaw プローブ | 診断項目やプローブ順序が変わったとき |
| `ui/git/` | Git：変更、履歴、diff、コミット | Git エンドポイントやコミットフローが変わったとき |
| `ui/home/` | ホーム：サーバー接続カード、ショートカット、最近の会話、サブタイトル、ホーム設定 | ホームのレイアウトや設定が変わったとき |
| `ui/i18n/` | 言語と文言：`AppLocale`、`Texts`（Compose 以外の文言エントリ）、言語選択、言語パックリソース | 言語を追加するとき、または文言の取得方法を調整するとき |
| `ui/inbox/` | 受信トレイ：イベント一覧、未読件数、ページング | 受信トレイのエンドポイントやページングが変わったとき |
| `ui/localmodels/` | ローカルモデル：ダウンロード進捗のポーリング、設定、削除、実行時の起動・停止 | ローカルモデルのエンドポイントやポーリング戦略が変わったとき |
| `ui/navigation/` | ナビゲーション：`AppNavHost`、`AppPage` / `AppRoutes`、ページ遷移、タブ履歴 | 新しいページの追加やナビゲーション構造の調整時 |
| `ui/plugins/` | サーバープラグイン管理、依存関係のアップグレード、プラグインアクションの解析 | プラグイン管理エンドポイントやアップグレードフローが変わったとき |
| `ui/search/` | ホームのグローバル検索：機能エントリ、本機設定、ショートカット、最近の会話。タイトルのみ一致 | 検索範囲や一致規則が変わったとき |
| `ui/shell/` | アプリのタブバー：組み込みエントリとプラグインタブの設定 | タブバーのエントリやタブの動作を調整するとき |
| `ui/terminal/` | ターミナルページと `TerminalViewModel`：PTY、Bridge リレー、SSH 直接接続が共通のタブコンテナを共有。入力メソッドと再レイアウト対応を含む | ターミナル操作や入力メソッド対応が変わったとき |
| `ui/stats/` | 使用量統計：`UsageViewModel`（4 エンドポイントを並列取得、チャンク単位のエラー報告）、`UsageAggregation`（期間換算、モデル別集計、トレンド補完）、`UsageChart`（Vico の 2 系列折れ線）、`UsageScreen` | 統計基準の調整、チャートライブラリの変更、範囲プリセットの変更時 |
| `ui/skills/` | スキル：`SkillsViewModel`（一覧 / プールの並列取得、有効化・無効化、本文編集、新規作成・削除）、`SkillCopy`（ソースラベル、frontmatter 判定、スキャン遮断文言、`last_updated` の換算）、`SkillsScreen` | スキルエンドポイントの追加・削除、またはサーバー検証規則が変わったとき |
| `ui/mcp/` | MCP：`McpViewModel`（クライアント、ツール、ポリシーの 3 セクションがそれぞれ独立してエラー報告）、`McpPolicyEdit`（全体読み書きの純粋関数）、`McpScreen` | MCP ポリシーフィールドの追加・削除、またはホワイトリストの意味が変わったとき |
| `ui/market/` | サーバー拡張機能の状態：`MarketViewModel`（スキルソースと検索、プラグインカタログとオンラインマーケット、インストールキュー） | サーバー拡張機能のエンドポイントの追加・削除、またはインストール状態が変わったとき |
| `ui/extensions/` | 「拡張機能」ページ：アプリ / プラグイン / スキルの 3 タブ、アプリマーケットと PawApp ホスト、プラグインとスキルの完全な操作 | 拡張機能ページの操作やタブの増減時 |
| `localplugin/` | アプリ内プラグイン：マニフェスト解析、zip インストール、レジストリ、JS ブリッジ、ローカルストレージ、マーケットインデックス | プラグインランタイム、インストール規則、マーケットインデックスが変わったとき |
| `ui/localplugin/` | アプリ内プラグイン管理ページ、マーケットページ、プラグインページホスト、ショートカットのランタイム | アプリ内プラグインのエントリやページ操作が変わったとき |
| `data/market/` | `MarketLinkResolver`（QwenPaw 由来の詳細ページ URL 換算：サーバーはインストール用 URL を返すが、プラットフォームは UUID しか受け付けない） | プラットフォームのアドレス規則が変わったとき、またはサーバーが `details_url` を提供した後 |
| `ui/theme/` | 配色、文字サイズスケーリング、MiSans フォントの組み込み、システムフォントの分離 | ビジュアルトークンや文字サイズ体系を調整するとき |
| `ui/log/` | 実行ログページ | ログ表示形態を調整するとき |
| `ui/workspace/` | ワークスペースファイル：ディレクトリ閲覧、テキストと画像のプレビュー、ダウンロード計画と進捗、SAF 保存（`SafDownloads`） | ファイル閲覧操作やダウンロード保存方法を調整するとき |
| `voice/` | 録音（`VoiceInput`、2 つのソースが 1 つの収録ループを共有）、バリアント非依存の接続点（`LocalAsr` / `LocalEngine` / `LocalModelState`）、WAV ラッピング（`WavWriter`）、リサンプリング（`LinearResampler`）、サーバー文字起こし呼び出し（`ServerTranscriber`） | 収録パラメータの調整、録音形式の変更、文字起こし失敗文言の変更時 |
| `voice/`（`full` ソースセット） | `LocalAsrProvider` → `SherpaAsr`（モデルのダウンロード、インストール、削除）、`SherpaEngine`（`OnlineRecognizer` のラッパー） | オンデバイス認識パラメータの調整、モデルの変更、解凍方法の変更時 |
| `voice/`（`nosherpa` ソースセット） | `LocalAsrProvider` → `LocalAsr.Disabled`。sherpa クラスを一切参照しない | 通常は変更しない。`main` で条件付きコンパイルを不要にするためだけに存在 |
| `font/` | MiSans の実行時ダウンロード、システムフォントファイルの読み込み、ソース設定 | フォントソースやダウンロード戦略を調整するとき |
| `notify/` | ローカル通知とフォアグラウンドサービス：`ChatOutputTracker` 状態マシン、`ChatOutputMonitor` と `ChatMonitorService`（会話に入った出力の監視、完了通知、監視停止）、SSH トンネル通知と `TunnelIdleReminder`、`TunnelShortcut`。プロジェクトにプッシュチャンネルはない | 通知トリガー条件やバックグラウンド維持を調整するとき |

**2 つの音声バリアントはソースセットで分離されています。** `app/src/main` は `LocalAsr` インターフェースのみに依存し、
sherpa の実装と `fullImplementation` の AAR はいずれも `app/src/full` にのみあります。
`app/src/nosherpa` は同名の `LocalAsrProvider` を提供しますが、利用不可の実装を返します。
そのため `nosherpa` はコンパイル時にオンデバイスエンジンを含まず、4 つの ABI のパッケージすべてに `libsherpa-onnx-jni.so` が含まれません。
詳細は [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md) 第 14 節とリリース記録 7.1 を参照してください。
