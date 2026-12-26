# 常见问题

## 端内插件和 QwenPaw 服务端插件是一回事吗？

不是。端内插件是 QwenPaw Node 里的静态网页，只能使用宿主提供的 Web API；服务端插件由 QwenPaw 服务端加载。两者的安装、权限与数据互不通用。

## 为什么插件页面打不开？

先检查是否声明了 `placements`、入口是否为 `.html`、zip 内是否存在该文件。安装成功但页面空白时，参考[调试](/plugin-sdk/debugging)的白屏排查。

## 为什么 `storageSet` 返回 false？

未声明 `storage` 权限，或单插件存储已超过 1 MB，或值无法 JSON 序列化。

## 为什么跨域请求失败？

跨域需要 `network` 权限。同源请求由宿主自动附带登录凭据，不需要该权限。

## 为什么 Bridge 调用报“缺少服务端数据权限”？

需要在 `permissions` 中声明 `qwenpawApi`，并且服务端安装的 QwenPaw Node Bridge 版本不低于 1.1.0。

## 一个插件可以放到底栏吗？

可以，但只有一个页面能声明 `tab`。底栏是用户可配置的，插件安装后不会自动出现，需要在底栏设置中选择。

## 更新插件会丢数据吗？

本地存储与 Bridge 数据都按插件 id 保存，正常升级不会删除；卸载会删除本地存储，Bridge 数据需由插件自行删除。

## 支持原生 Android API 吗？

不支持。插件只能使用 `window.QwenPawPlugin` 暴露的能力。
