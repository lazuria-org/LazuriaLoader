# Compare with the original game

With no mods, the loader must leave the game as it is. Worldline plays the same case on the original game and on the
game with the loader, twice each, and compares what the world, the player and the network did at every tick.

You need a [Worldline](https://github.com/lucasrgt/worldline3) checkout with its prepared evidence, a JDK 21 and a
Java 8.

```sh
export WORLDLINE=~/Projects/worldline3 WORLDLINE2=... WORLDLINE2_EVIDENCE=... CAPSULE_C=...
export JAVA_HOME=/path/to/jdk-21 GAME_JDK=/path/to/jdk-8
./lazuria check
./lazuria compare client basics      # one case
JOBS=4 ./lazuria compare server      # every case, four at a time
```

Exit 0 means equal, 1 different and 2 undecided. The report is in `target/compare`; a run that failed leaves its logs
in the report's `failed` folder.

## When a run is refused

The driver stops at a loop over a `Map` or a `Set`, and at an identity hash, that nobody has reviewed: such an order
can change from one run to the next. The message names the method. Read it, then

- give the loop a fixed order (`TreeMap`, `LinkedHashMap`) if its order can reach the game, or
- add a line to [`hazards.tsv`](../../src/playtest/resources/original/hazards.tsv): the text after `PIN: `, a tab, and
  why the order is fixed or changes nothing.
