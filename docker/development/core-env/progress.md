# progress.env — Core ProgressModule (TERMINAL_PROGRESS_*)

Consumed by `ProgressModuleBuilder`; values are read lazily by every
progress consumer (loaders, runners, batch loops — bars nest).

| Variable | Value | Why |
|---|---|---|
| `TERMINAL_PROGRESS_IS_CUSTOM` | `true` | Honor the values below. |
| `DEFAULT_WIDTH` / `MIN_WIDTH` / `MIN_LINE_WIDTH` / `MAX_LINE_WIDTH` | `120` / `40` / `80` / `160` | Aligned with the ecosystem production-balanced preset for readability on a dev console; `MIN_LINE_WIDTH=80` stays above the 71 floor and `MAX_LINE_WIDTH=160 >= MIN_LINE_WIDTH` satisfies the builder constraint. |
| `NAME_MAX_LENGTH` / `DESCRIPTION_MAX_LENGTH` | `32` / `64` | Truncation bounds keep bar rows aligned regardless of command name length. |
| `BLINK_PERIOD_MS` | `400` | Spinner refresh — 400 ms is readable without flicker (builder default 500). |
| `MAX_VISIBLE_ROWS` | `12` | Nested bars beyond 12 rows collapse — a deliberate dev delta over the preset's 8 for deep dev loops. |
