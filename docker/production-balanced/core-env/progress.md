# progress.env — Core ProgressModule (TERMINAL_PROGRESS_*)

Consumed by `ProgressModuleBuilder`; values are read lazily by every
progress consumer (loaders, task loops, batch work — bars nest).

| Variable | Value | Why |
|---|---|---|
| `TERMINAL_PROGRESS_IS_CUSTOM` | `true` | Honor the values below. |
| `DEFAULT_WIDTH` / `MIN_WIDTH` / `MIN_LINE_WIDTH` / `MAX_LINE_WIDTH` | `80` / `13` / `71` / `120` | Core defaults — the safest choice for an interactive container TTY of unknown width: `MIN_LINE_WIDTH=71` sits exactly on the builder's layout floor and `MAX_LINE_WIDTH=120 >= MIN_LINE_WIDTH` satisfies the ordering constraint. |
| `NAME_MAX_LENGTH` / `DESCRIPTION_MAX_LENGTH` | `24` / `48` | Core defaults; truncation bounds keep bar rows aligned regardless of command name length. |
| `BLINK_PERIOD_MS` | `500` | Core default spinner refresh — readable without flicker. |
| `MAX_VISIBLE_ROWS` | `8` | Core default; nested bars beyond 8 rows collapse — bounds terminal spam during deep loops. |

All values are the documented core defaults (`docs/2.0.0/arguments/progress/`);
they are set explicitly so the preset is self-describing and tunable in
place. Every variable must be `>= 1`; widen `DEFAULT_WIDTH`/`MAX_LINE_WIDTH`
for wider operator consoles.
