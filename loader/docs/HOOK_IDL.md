# Hook-site IDL (version 0)

Worldline's `contracts/hooks/surface.idl` says *what* a mod sees: events, calls and behaviours,
named neutrally. A hook-site spec says *where* each event fires in one game version, and which
private game members adapters reach. It is the single source of both hook backends:

| Backend | Output | Consumer |
| --- | --- | --- |
| Java | `lazuli/loader/hooks/<game>/Sites.java`, `SitePatches.java`, `Access.java` | the Java lazuli-loader on the official JAR |
| Lazuli | `lazuli-hooks-<game>.tsv` | lazuli-recomp, which inserts the same dispatcher calls while translating (reader: stub) |

`java lazuli.loader.idl.HookGen SPEC CALAMUS FEATHER SERVER_JAR CLIENT_JAR JAVA_OUT LAZULI_OUT`
generates both; the loader build runs it into `target/loader/gen/`. Nothing generated is committed.
`<game>` is the version with punctuation removed (`b1.7.3` gives `b173`, `1.2.5` gives `v125`).

Specs live in `loader/hooks/<game>.hooks`.

## Grammar

UTF-8 lines. `#` starts a comment line. A block starts in column 0; its statements are indented.

### Header

| Statement | Meaning |
| --- | --- |
| `hooks <name>` | the loader the spec belongs to (`lazuli-loader`) |
| `version 0` | the spec grammar version |
| `game <id>` | the game version (`b1.7.3`) |
| `names <namespace>` | namespace of every name below (`named`: Feather gen2) |
| `surface <ref>` | the surface the event ids come from (documentation) |

### Sites

```text
site <event-id> server|client|both
  from <source>:<name> ...          # provenance, names only (as in surface.idl)
  in <owner>#<method><descriptor>    # the method that holds the site
  at <point>
  pass <value> ...                   # what the dispatcher receives, in order
  result none|object-if-set|int-return|int-arg|cancel
```

Points:

| Point | Inserts |
| --- | --- |
| `head` | before the first instruction |
| `return` | before every return instruction |
| `before-invoke <owner>#<name><desc> [n]` | before the call (the `n`-th match, 0-based; every match without `n`) |
| `after-invoke <owner>#<name><desc> [n]` | after the call |
| `before-insn <OPCODE> [n]` | before an instruction with that ASM opcode (`ISTORE`) |
| `wrap-invoke <owner>#<name><desc> [n]` | around a void instance call: the dispatcher gets the call's receiver and arguments, then the `pass` values, and returns whether it handled the call; the call runs only when it did not |

A call is matched by the owner, name and descriptor written in the instruction, after mapping.

Values:

| Value | Passes |
| --- | --- |
| `this` | the receiver of the site's method |
| `arg <n>` | parameter `n`, 1-based, with its primitive type kept |
| `field <name>` | a field of `this`, by the class's field name |
| `receiver` | the receiver of the `after-invoke` call; only first, only for a call with no arguments that returns void |

Results:

| Result | Dispatcher returns | Patch does |
| --- | --- | --- |
| `none` | `void` | nothing more |
| `object-if-set` | the event result | returns it (cast to the method's return type) when not null; needs a class file of version 50 or lower, since the patch adds no stack map frame (49 has none; the JVM verifies 50 by inference) |
| `int-return` | `int` | at a `return` point, passes the returned int last and returns the dispatcher's int (the event result, or the original value) |
| `int-arg` | `int` | at `head`, with an `int` `arg` passed first: stores the dispatcher's int (the event result, or the original value) back into that parameter before the method body runs |
| `cancel` | `boolean` | at `head`: returns from the method at once, with the return type's zero value, when a listener set the event result to `Boolean.TRUE`; the same class file limit as `object-if-set` |

A `wrap-invoke` site takes no `result`: its dispatcher returns `boolean`, true when a listener set
the event result to `Boolean.TRUE`. Like `object-if-set`, it branches, so it needs a class file of
version 50 or lower.

### Accessors

```text
access <id> server|client|both
  static <owner>#<name><descriptor>     # a static method
  virtual <owner>#<name><descriptor>    # an instance method, declared or inherited
  field <owner>#<name>                  # a field, static or not
```

`Access.<id>` calls the member by reflection with its runtime name: a `virtual` accessor takes the
receiver first; a `field` accessor reads (`<id>(receiver)`) and writes (`<id>_set(receiver,
value)`), with `null` as the receiver of a static field. `Access.<id>_ref` holds the member's
intermediary owner, name and descriptor, for code that names it another way (a class built at run
time). Only `static` accessors are reachable through `SiteSet.access`. The core uses the ids
`registry.entity`, `registry.tile-entity` and `registry.packet` for the registry facade.

## Generated Java

- `Sites`: one `public static` dispatcher per site, named after the event id with punctuation
  replaced by `_`. References are passed as `Object`, primitives as themselves. Each calls
  `lazuli.loader.core.Hooks.fire(id, args...)`.
- `SitePatches implements lazuli.loader.core.hooks.SiteSet`: the site list (id, side, intermediary
  owner) and one ASM tree patch per site, in intermediary names. A missing method or point is a
  `LoaderException` (`hooks.no-method`, `hooks.no-point`): the patch never applies partly.
- `Access`: one accessor per `access` block.

The core injects a site only when its event id has a listener at the seal (see the SPI). An
external driver that replaces a method holding a site (the Worldline lockstep driver replaces
`MinecraftServer.run`) calls the dispatcher itself when `Hooks.injected(id)` is true.

## Lazuli site table

```text
lazuli-hook-sites 0 <game>
site    <id> <side> <owner> <method> <desc> <point> <target> <ordinal> <pass> <result> <dispatcher>
access  <id> <side> <kind> <owner> <name> <desc>      # kind static, virtual or field
```

Tab-separated, one row per site and side, in the side's official names (the names lazuli-recomp
reads from the user's JAR). `<target>` is `owner#name desc`, an opcode name, or `-`; `<pass>` is
space-separated `this`, `receiver`, `arg:<n>` or `field:<name>:<desc>`; `<dispatcher>` is the
`Sites` method, `owner#name desc`. The recompiler inserts a call to the dispatcher at the point,
with the same values, so both sides run the same translated `Sites` and adapter bytecode. The
reader in lazuli-recomp is not written yet; this format is its contract.
