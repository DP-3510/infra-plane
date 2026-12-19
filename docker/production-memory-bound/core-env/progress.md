# progress.env — Core ProgressModule (TERMINAL_PROGRESS_*)

Consumed by `ProgressModuleBuilder`; values are read lazily by every
progress consumer (loaders, runners, batch loops — bars nest).

| Variable | Value | Why |
|---|---|---|
| `TERMINAL_PROGRESS_IS_CUSTOM` | `true` | Honor the values below. |
| `DEFAULT_WIDTH` / `MIN_WIDTH` / `MIN_LINE_WIDTH` / `MAX_LINE_WIDTH` | `100` / `30` / `75` / `140` | Aligned with the ecosystem memory-bound preset — a narrower default width keeps bar rendering cheap on small consoles; `MIN_LINE_WIDTH=75` respects the 71 floor and `MAX_LINE_WIDTH=140 >= MIN_LINE_WIDTH` is a builder constraint. |
| `NAME_MAX_LENGTH` / `DESCRIPTION_MAX_LENGTH` | `32` / `64` | Truncation bounds keep bar rows aligned regardless of command name length (>= 1). |
| `BLINK_PERIOD_MS` | `400` | Spinner refresh — 400 ms is readable without flicker on slow links (>= 1). |
| `MAX_VISIBLE_ROWS` | `8` | Builder default; nested bars beyond 8 rows collapse — bounds terminal spam during deep loops (>= 1). |
