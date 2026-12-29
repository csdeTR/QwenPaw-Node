# Testing

`app/src/test/` contains pure JVM unit tests covering pure logic such as parsing, mapping, accumulation, and folding.
These tests do not depend on a device and can be run repeatedly and quickly:

```bash
./gradlew :app:testFullDebugUnitTest :app:testNosherpaDebugUnitTest
```

Unit tests run once per variant. The two variants share the same set of cases; the only difference is the `LocalAsrProvider`
implementation, so both sides should have the same number of cases.

`app/src/androidTest/` has three groups totaling 7 tests: 1 startup smoke test, 1 terminal smoke test,
and 5 UI regression tests in `UiRegressionTest`. UI regression asserts only "differences visible to users":
text/icon switching in the action row, settings groups collapsed by default, chat icon trade-offs in the compact layout, and collapsed groups keeping only the header.

Device-side tests are a deliberate trade-off with clear reasons: startup cost is high, and each run involves installation, launch, and waiting for the UI to stabilize;
failure messages are also poor, often giving only generic instrumentation-level conclusions.
Therefore any logic that can be covered is written as JVM unit tests, and only a minimal set of smoke tests remains on the device side.
This rule is mandatory in this repository; see [AGENTS.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/AGENTS.md) for details.

UI tests have two constraints learned from practice:

- **The settings page is a `verticalScroll` `Column`, and target controls are often off-screen.** A direct `performClick()`
  makes the hit point land outside the screen, appearing as "tapping does nothing". Call `performScrollTo()` before both tapping and asserting.
- **Collapse state is held by the caller.** Tests must pass in a mutable `collapsedSettings` and update it in the callback;
  asserting only that "the callback was called" without updating state leaves the UI unchanged, so the case tests nothing.

## Screenshot tests

`app/src/screenshotTest/` contains Compose Preview screenshot tests, annotated with `@PreviewTest`. `app/build.gradle.kts` enables the `com.android.compose.screenshot` plugin and turns on `android.experimental.enableScreenshotTest`, producing two tasks:

- `./gradlew :app:updateFullDebugScreenshotTest`: renders all previews and updates reference images;
- `./gradlew :app:validateFullDebugScreenshotTest`: compares against reference images and serves as the commit gate for `ui/` page layout or visual changes.

Reference images are stored in `app/src/screenshotTestFullDebug/reference`, kept only on the local machine and not published with the repository; CI has no baseline and only runs `:app:updateFullDebugScreenshotTest` as a rendering smoke test. When adding or changing a `ui/` page, the corresponding `@PreviewTest` must be added and `:app:validateFullDebugScreenshotTest` must pass.

## On-device plugins and the Extensions page

- Manifest parsing, zip extraction, index parsing, version comparison, and installation rules in `localplugin/` all have JVM unit tests; when changing this pure logic, add unit tests first rather than relying on a device.
- Page state in `ui/extensions/` is covered by unit tests for `MarketViewModel` and `AppCenterViewModel`; when adding tabs, install queues, or filter parameters, add cases at the same time.
- Visual changes to the Extensions page are verified through the `ExtensionsPreview` screenshot test; device validation covers only paths that cannot be covered on the JVM, such as WebView, PawApp, and external navigation.
