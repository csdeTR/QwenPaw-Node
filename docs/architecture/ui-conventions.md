# UI 层约定

以下三条是跨页面通用的约束，详细说明与反例见 [ui-guidelines.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/ui-guidelines.md)。

- **边到边适配。** `targetSdk = 35` 起，Android 15 对应用强制全屏，
  系统栏透明浮在内容之上。自定义顶栏与底栏必须自行处理系统栏 inset。
- **不要把 `derivedStateOf` 用 `by` 委托在页面组合作用域中读取。**
  它的状态翻转会重组整个作用域。正确做法是保留 `State` 对象，
  在真正需要的位置显式读 `.value`，或把读取点封装进更小的组件内部。
- **列表项中的昂贵解析必须 `remember` 缓存。** 条目滚出视口会被销毁，
  滚回来时需要重新执行解析；不缓存就会在滚动过程中持续产生主线程开销。
