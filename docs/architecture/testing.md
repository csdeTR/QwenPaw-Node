# 测试

`app/src/test/` 下是纯 JVM 单测，覆盖解析、映射、累积与折叠这类纯逻辑。
这些测试不依赖设备，可以反复快速执行：

```bash
./gradlew :app:testFullDebugUnitTest :app:testNosherpaDebugUnitTest
```

单测按变体各跑一次。两个变体共用同一批用例，差别只在 `LocalAsrProvider` 的实现，
所以两边的用例数应当相同。

`app/src/androidTest/` 有三组测试共 7 条：启动冒烟 1 条、终端冒烟 1 条、
界面回归 `UiRegressionTest` 5 条。界面回归只断言「用户能看见的差异」：
操作行的文字/图标切换、设置分组的默认收起、会话图标在紧凑排版下的取舍、折叠分组只留表头。

设备端测试的取舍有明确理由：启动成本高，一次运行要经历安装、启动、等待界面稳定；
失败信息也差，报错往往只给出 instrumentation 层面的笼统结论。
因此能覆盖的逻辑一律写成 JVM 单测，设备端只保留最小集的冒烟验证。
这条约定在本仓库是硬性的，详见 [AGENTS.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/AGENTS.md)。

界面测试有两条实测得到的写法约束：

- **设置页是 `verticalScroll` 的 `Column`，目标控件常在首屏之外。** 直接 `performClick()`
  会让命中点落在屏幕外，表现为「点了没反应」。点与断言之前都要先 `performScrollTo()`。
- **折叠状态由调用方持有。** 测试里必须传一份可变的 `collapsedSettings` 并在回调里更新它；
  只断言「回调被调用」而不更新状态，界面不会变化，这条用例等于没测。

## 截图测试

`app/src/screenshotTest/` 是 Compose Preview 截图测试，用 `@PreviewTest` 标注。`app/build.gradle.kts` 启用 `com.android.compose.screenshot` 插件并打开 `android.experimental.enableScreenshotTest`，生成两个任务：

- `./gradlew :app:updateFullDebugScreenshotTest`：渲染所有预览并更新参考图；
- `./gradlew :app:validateFullDebugScreenshotTest`：与参考图对比，作为 `ui/` 页面布局或视觉改动的提交门禁。

参考图保存在 `app/src/screenshotTestFullDebug/reference`，只保留本机、不随仓库发布；CI 没有基线，只执行 `:app:updateFullDebugScreenshotTest` 做渲染冒烟。新增或改动 `ui/` 页面时必须补对应的 `@PreviewTest`，并通过 `:app:validateFullDebugScreenshotTest`。

## 端内插件与扩展页

- `localplugin/` 的清单解析、zip 解压、索引解析、版本比较与安装规则都有 JVM 单测；改动这些纯逻辑时优先补单测，而不是依赖设备。
- `ui/extensions/` 的页面状态由 `MarketViewModel` 与 `AppCenterViewModel` 的单测覆盖；新增页签、安装队列或筛选参数时同步补用例。
- 扩展页的视觉变更通过 `ExtensionsPreview` 截图测试验收；设备验收只验证 WebView、PawApp 与外部跳转这类无法在 JVM 覆盖的路径。
