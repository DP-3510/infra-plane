# progress.env — Core ProgressModule (TERMINAL_PROGRESS_*)

Consumed by `ProgressModuleBuilder`; values are read lazily by every
progress consumer (loaders, task loops, batch work — bars nest).

| Variable | Value | Why |
|---|---|---|
| `TERMINAL_PROGRESS_IS_CUSTOM` | `true` | Honor the values below. |
| `DEFAULT_WIDTH` / `MIN_WIDTH` / `MIN_LINE_WIDTH` / `MAX_LINE_WIDTH` | `120` / `40` / `80` / `160` | Wide production-console defaults aligned with the ecosystem preset convention; `MIN_LINE_WIDTH=80` stays above the 71 floor and `MAX_LINE_WIDTH=160 >= MIN_LINE_WIDTH` satisfies the builder constraint. |
| `NAME_MAX_LENGTH` / `DESCRIPTION_MAX_LENGTH` | `32` / `64` | Truncation bounds keep bar rows aligned regardless of command name length. |
| `BLINK_PERIOD_MS` | `400` | Spinner refresh — 400 ms is readable without flicker. |
| `MAX_VISIBLE_ROWS` | `8` | Nested bars beyond 8 rows collapse — bounds terminal spam during deep loops. |

Values are aligned with the ecosystem preset convention
(`docs/2.0.0/arguments/progress/` documents the core defaults); they are
set explicitly so the preset is self-describing and tunable in place.
Every variable must be `>= 1`; widen `DEFAULT_WIDTH`/`MAX_LINE_WIDTH`
for wider operator consoles.
