# Core

Boots the adapters, gives each mod archive to the one that claims it, runs the class changes in order and delivers events. Name mapping between the game's namespaces lives here too.

**Not here:** It knows no mod ecosystem. What one needs goes in its folder under `src/mods`.

| | |
| --- | --- |
| Starts at | `LoaderCore` |
| Uses | `api`, `launch` |
| Rules | [adapters.md](../../docs/reference/adapters.md) |
