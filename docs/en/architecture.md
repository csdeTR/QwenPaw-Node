# Architecture

This document is for developers who need to modify code in this repository. It describes the layered structure, the responsibilities of each directory, how state flows between layers, and the reasoning behind several non-obvious engineering decisions.

To get the project running first, see the [README](https://github.com/csdeTR/QwenPaw-Node/blob/master/README.md); for server API shapes and known failure modes, see [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md); for UI-layer conventions and how performance is measured, see [ui-guidelines.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/ui-guidelines.md).

The content is split into 8 pages by topic:

- [Layers](architecture/layers.md)
- [Directories](architecture/directories.md)
- [State Flow](architecture/state-flow.md)
- [Persistence](architecture/persistence.md)
- [Engineering Decisions](architecture/decisions.md)
- [Address Resolution](architecture/address-resolution.md)
- [Testing](architecture/testing.md)
- [UI Conventions](architecture/ui-conventions.md)
