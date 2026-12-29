# Usage

The top bar of the chat page has a pill-shaped indicator showing the context usage percentage; tap it to view the details.

The details include the total and a progress bar. Each message's share is estimated by character count and marked "estimated" in the interface; it is not an exact figure provided by the server. The server only provides usage per turn, with no per-message breakdown.

"Usage" is a separate entry: "More actions → Usage" in the top right of the chat list and "Console → Global settings → Usage" lead to the same read-only page. The top of the page offers three preset ranges (last 7 days / last 30 days / last 90 days, default last 30 days), or you can fill in start and end dates and tap "Apply" for a custom range; the selected range applies to all four blocks on the page:

- **Range overview** (whole server): total calls, input and output tokens, cache hit rate.
- **Current agent** (current agent only): active chats, messages, LLM calls, tool calls, cache hit rate.
- **Call trends** (whole server): switch between "Call trends" and "Activity". Call trends shows two lines per day for LLM calls and tool calls, and tapping a day shows its values; Activity lists daily call counts and token usage for the last 31 days.
- **By model** (whole server): tokens and call counts aggregated by provider and model.

The two data scopes differ, and they are marked "All server" and "Current agent only" to the right of the titles: on the same server, the current agent's tool-call count and the whole-server call count are naturally not the same number. When there is no data in the selected range, each block shows its own empty-state explanation instead of drawing an empty chart.

## Models and providers

"Console → Global settings → Models and providers" is divided into three blocks:

- **Default model**: a standalone page with two tabs, "Global model" and "Current agent". The global tab sets the chat and decision models; the current-agent tab sets the main model, decision model, sub-agent model, fallback model and thinking effort. Which model a single chat uses is still chosen separately on the chat page.
- **Provider list**: two tabs, "Cloud providers" and "Local & custom", each further split into "Configured" and "Available providers". Multiple versions of the same provider (for example Zhipu's open platform, Coding Plan and China/International regions) merge into one group card; open it to choose a version first. QwenPaw Local, Ollama and LM Studio are local providers; disabled providers go into the available section.
- **Add provider**: fill in the ID, display name, Base URL, optional key and protocol (OpenAI-compatible Chat Completions, Responses API, or Anthropic-compatible). This page only creates the provider; after saving you return to "Local & custom" in the list.

Provider details configure enablement, Base URL, authentication method, custom request headers and generation parameters, and the key only shows "Set". When a built-in provider's address is frozen by the server, the input is grayed out; when access scenarios exist, it becomes a dropdown. The model page offers "Test connection" for each model individually; model pool tabs, search and family filters take effect on tap, and checkbox and select-all changes are written directly to the server. "Settings" in model details can declare image/audio/video/tool-call capabilities, context and output limits, thinking capability and default effort.

QwenPaw Local's runtime status, context and port configuration, model download and deletion are all inside its provider page, and there is no separate "Local models" entry in phone settings anymore. The "Generation parameters (advanced)" section also offers "GPU acceleration" and "Auto-update runtime" switches: the former forces CPU inference when off, and the latter installs a new local inference engine version when idle; they are shown only when the server's `local-llamacpp` plugin is version 1.1.1 or later. The web console entry remains at the top of the page.

The "Show usage at the end of replies" switch under "This device → Message display" is off by default. When on, each reply's last message gets an extra line, for example "Input 13753, output 73, qwen3-max tokens". The numbers are the total for this turn, so the line appears only once at the end of a turn. The server does not provide "time to first token", and the app does not display that metric.
