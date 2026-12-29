# Rules of the code

`./lazuria rules` checks them in under a second. `./lazuria hooks` runs it before each commit, on the commit's message
too. The checker is [a C program](../../capsules/rules/capsule.h) with a judge that plants one fault of each kind; it
needs a C compiler and git.

## The tree

| Rule | Why |
| --- | --- |
| A file sits in the folder its package names | what a class is called says where it is |
| Each part of `src` has a card, and the card lists the parts its code uses | the card can be trusted, and a new dependency is a decision |
| A folder holds up to 45 files | past that nobody finds anything; divide it by subject |
| A class has up to 250 lines of code | imports, comments and blank lines are free |
| A class name says what it does | `Utils` and `Helper` collect strangers |
| A class named in text exists | the compiler cannot see it, and the game stops as it starts |
| One mod's code stays in `src/mods/patches` | the rest works for a mod nobody has seen |
| Each rule of the [host contract](host-contract.md) is kept in one class, and its test exists | two places drift apart; the map is [host-places.tsv](host-places.tsv) |
| A link in a document leads somewhere | |
| A [round record](../../src/playtest/rounds/README.md) says what ran, on what, and what it found | |

`src/mods/bridge125/.../api/era` is whole on purpose: each file is named after the one thing it covers.

## What is not ours

The loader is offered to everybody, so the repository and what is built from it hold nothing of Mojang's and nothing of
a mod's author:

- No game JAR, no mod archive, no class file, picture, sound or world out of one, not in a test either. They stay under
  `local/`, which Git ignores, or in the player's own folders.
- No decompiled code, of the game or of a mod, copied, translated or retyped. A class that stands in for one of a
  mod's or of another loader's API is written from what it does: its documentation, its names and signatures, and plays
  against the original.
- A mod is mended by a patch: a change made to its classes as they load, on the player's machine. Its archive stays the
  author's own file, and nobody is asked to install a changed one.

The hook before a commit refuses archives, class files, pictures, sounds and the names a decompiler gives.

## A commit

- The subject is `type(scope): what changed`, one topic, up to 72 characters. It claims nothing: a test does.
- It adds up to 1,200 new lines in up to 30 files. Moved lines are free.
- It credits no co-author and no tool.
- A multiplayer fix ends with the rule it restores and what proves it:

```text
fix(host): send no block back for a dig finished on air

Restores: dig.harvest-echo
Guard: test:HostTests.testADigOnAirEchoesNothing
```

- A guard is `test:`, `oracle125:` or `live:`, which must be here, or `lockstep:`, `twin:` or `accept:`, which run
  elsewhere.
- A change to these rules, or to where a contract rule is kept, says why in an `Architecture-Change:` line.
