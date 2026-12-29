# テスト

`app/src/test/` 以下は純粋な JVM 単体テストで、解析、マッピング、累積、折りたたみなどの純粋ロジックをカバーします。
これらのテストは端末に依存せず、繰り返し高速に実行できます：

```bash
./gradlew :app:testFullDebugUnitTest :app:testNosherpaDebugUnitTest
```

単体テストはバリアントごとに 1 回ずつ実行します。2 つのバリアントは同じテストケースを共有し、違いは `LocalAsrProvider` の実装だけなので、
両側のケース数は同じはずです。

`app/src/androidTest/` には 3 グループ 7 件のテストがあります：起動スモーク 1 件、ターミナルスモーク 1 件、
UI リグレッション `UiRegressionTest` 5 件。UI リグレッションは「ユーザーに見える差異」だけをアサートします：
操作行のテキスト/アイコン切り替え、設定グループのデフォルト折りたたみ、コンパクトレイアウトでの会話アイコンの取捨、折りたたみグループがヘッダーのみ残ること。

端末テストの取捨には明確な理由があります。起動コストが高く、1 回の実行にインストール、起動、UI 安定待ちが必要です。
失敗情報も悪く、エラーはしばしば instrumentation レベルの大まかな結論しか出しません。
そのためカバーできるロジックはすべて JVM 単体テストとして書き、端末側は最小限のスモーク検証のみ残します。
この約束は本リポジトリでは必須で、詳細は [AGENTS.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/AGENTS.md) を参照してください。

UI テストには実測から得られた 2 つの記述上の制約があります：

- **設定ページは `verticalScroll` の `Column` で、対象コントロールはしばしば初回画面の外にある。** 直接 `performClick()`
  するとヒットポイントが画面外になり、「クリックしても反応しない」という症状になる。クリックとアサートの前に必ず `performScrollTo()` を先に行う。
- **折りたたみ状態は呼び出し側が保持する。** テストでは可変の `collapsedSettings` を渡し、コールバックで更新する必要がある。
  「コールバックが呼ばれた」ことだけをアサートして状態を更新しないと、UI は変化せず、このケースはテストしたことにならない。

## スクリーンショットテスト

`app/src/screenshotTest/` は Compose Preview のスクリーンショットテストで、`@PreviewTest` で注釈します。`app/build.gradle.kts` は `com.android.compose.screenshot` プラグインを有効化し、`android.experimental.enableScreenshotTest` をオンにして、2 つのタスクを生成します：

- `./gradlew :app:updateFullDebugScreenshotTest`：すべてのプレビューをレンダリングして参照画像を更新する。
- `./gradlew :app:validateFullDebugScreenshotTest`：参照画像と比較し、`ui/` ページのレイアウトまたはビジュアル変更のコミットゲートとする。

参照画像は `app/src/screenshotTestFullDebug/reference` に保存され、本機にのみ保持され、リポジトリには公開されません。CI にはベースラインがなく、`:app:updateFullDebugScreenshotTest` を実行してレンダリングスモークのみ行います。`ui/` ページを追加・変更した場合は、対応する `@PreviewTest` を追加し、`:app:validateFullDebugScreenshotTest` を通過させる必要があります。

## アプリ内プラグインと拡張機能ページ

- `localplugin/` のマニフェスト解析、zip 解凍、インデックス解析、バージョン比較、インストール規則には JVM 単体テストがあります。これらの純粋ロジックを変更するときは、端末に依存するのではなく単体テストを優先して追加してください。
- `ui/extensions/` のページ状態は `MarketViewModel` と `AppCenterViewModel` の単体テストでカバーされます。新しいタブ、インストールキュー、フィルターパラメータを追加するときは同時にケースを追加してください。
- 拡張機能ページのビジュアル変更は `ExtensionsPreview` のスクリーンショットテストで受け入れます。端末受け入れでは、WebView、PawApp、外部ジャンプなど JVM でカバーできない経路のみを検証します。
