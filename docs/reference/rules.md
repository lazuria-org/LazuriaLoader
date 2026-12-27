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
