# progress.env — Core ProgressModule (TERMINAL_PROGRESS_*)

Consumed by `ProgressModuleBuilder`; values are read lazily by every
progress consumer (loaders, runners, batch loops — bars nest).

| Variable | Value | Why |
|---|---|---|
| `TERMINAL_PROGRESS_IS_CUSTOM` | `true` | Honor the values below. |
| `DEFAULT_WIDTH` / `MIN_WIDTH` / `MIN_LINE_WIDTH` / `MAX_LINE_WIDTH` | `80` / `13` / `71` / `120` | Core builder defaults — already conservative for small consoles/SSH sessions; `MIN_LINE_WIDTH=71` respects the layout floor and `MAX_LINE_WIDTH >= MIN_LINE_WIDTH` is a builder constraint. |
| `NAME_MAX_LENGTH` / `DESCRIPTION_MAX_LENGTH` | `24` / `48` | Builder defaults; truncation bounds keep bar rows aligned regardless of command name length (>= 1). |
| `BLINK_PERIOD_MS` | `500` | Builder default spinner refresh — readable without flicker on slow links (>= 1). |
| `MAX_VISIBLE_ROWS` | `8` | Builder default; nested bars beyond 8 rows collapse — bounds terminal spam during deep loops (>= 1). |
