# Launch and mod plan

Runs before any game class loads. It reads the installed mods, puts the jar-mods in order, decides which copy of a shared mod runs and who owns each contested class, recipe or number, and refuses to start when a choice is yours.

`screen` is what a dedicated host shows its owner of all that the mods print.

**Not here:** It changes no class: the plan is data the later parts read.

| | |
| --- | --- |
| Starts at | `Launch`, then `Resolve` |
| Uses | nothing |
| Rules | [resolver/README.md](../../docs/resolver/README.md) |
