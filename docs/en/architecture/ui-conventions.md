# UI Conventions

The following three constraints apply across pages; detailed explanations and counterexamples are in [ui-guidelines.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/ui-guidelines.md).

- **Edge-to-edge adaptation.** Starting with `targetSdk = 35`, Android 15 forces apps into full screen,
  with system bars floating transparently above the content. Custom top and bottom bars must handle system bar insets themselves.
- **Do not read a `derivedStateOf` delegated with `by` inside a page composition scope.**
  Its state flips recompose the entire scope. The correct approach is to keep the `State` object and
  explicitly read `.value` where it is actually needed, or wrap the read point inside a smaller component.
- **Expensive parsing in list items must be cached with `remember`.** Items are destroyed when they scroll out of view,
  and parsing runs again when they scroll back; without caching, scrolling continuously produces main-thread overhead.
