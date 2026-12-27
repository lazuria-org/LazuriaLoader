# Loader rounds

A round is one session of playing or testing the loader: a pack on a host with guests, a sweep of
oracle cases, a lockstep run. Each round has one record here, `<date>-<name>.toml`, so that two
rounds can be compared and a fix whose only guard is a live round names something a reader can open.

```text
cargo xtask round new combo-city-r5
```

writes `tests/rounds/<today>-combo-city-r5.toml` with the date, the current commit and whether the
tree was clean. Fill in the rest before you commit; the gate stage `loader round records` fails on a
record with an empty or malformed field.

| Field | What it holds |
| --- | --- |
| `id` | the file's name without `.toml`: `YYYY-MM-DD-<name>` |
| `date` | the day the round started, UTC |
| `commit` | the commit the loader was built from |
| `tree` | `clean`, or `dirty` when the build had uncommitted changes |
| `pack` | the pack played, by name; never a path |
| `plan` | the resolver plan's fingerprint (`# plan <hash>` in `resolver-launch.txt`), or `""` |
| `logs` | where the logs are kept, under `local/` (ignored by Git), or `""` |
| `[verdicts]` | one line per tool that ran, with what it reported |
| `[[defect]]` | one per defect the round opened or closed: `rule` (an id of [host-contract.md](../../docs/reference/host-contract.md), or `twin:<scene>`), `state` (`open` or `closed`) and a `note` |

A host fix whose guard is a live round names the record: `Guard: live:<id>`. The `commit-msg` hook
checks that the record is in the commit or already in the tree.

Logs, worlds and packs never go here: they hold a player's files and stay under `local/`.
