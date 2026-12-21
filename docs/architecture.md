# 架构说明

本文面向需要修改本仓库代码的开发者，说明分层结构、目录职责、状态如何在各层之间流动，以及若干不直观的工程决定的理由。

如果想先把项目跑起来，请见 [README](https://github.com/csdeTR/QwenPaw-Node/blob/master/README.md)；服务端接口形状与已知失败模式见 [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md)；界面层的约定与性能测量口径见 [ui-guidelines.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/ui-guidelines.md)。

以下按主题分为 8 页：

- [整体分层](architecture/layers.md)
- [目录职责](architecture/directories.md)
- [状态如何流动](architecture/state-flow.md)
- [本地持久化](architecture/persistence.md)
- [若干不直观的工程决定](architecture/decisions.md)
- [地址解析与网络感知](architecture/address-resolution.md)
- [测试](architecture/testing.md)
- [UI 层约定](architecture/ui-conventions.md)
