# Loader wire formats

One `.format` file per extension the lazuria-loader adds to the Beta 1.7.3 protocol. `FormatTests`
(loader tests) encodes and decodes every message against these files in both directions, with the
production writer and reader, and fails when a message kind exists in code without a format.

## Grammar

```text
format <name>                 # the file's stem
status stable|draft
versions <n> ...              # wire versions this file describes
kind binary|bits|text
frame side-frame|none         # binary: inside a SideFrame (kind byte first) or raw
channel <setting> <default>   # the packet id setting it travels on
doc <path>#<anchor>           # the contract section
writer <path> <member>
reader <path> <member>

message <kind> <name> host-to-guest|guest-to-host|both
  <field> <type>              # in wire order
  each <count-field>          # the indented fields below repeat count times
    <field> <type>
```

| Type | Bytes |
| --- | --- |
| `i8` `u8` `bool` | 1 |
| `i16` `u16` `char` | 2, big-endian |
| `i32` `f32` | 4, big-endian (`f32` by its bits) |
| `i64` `f64` | 8, big-endian (`f64` by its bits) |
| `utf` | `DataOutput.writeUTF`: `u16` length, modified UTF-8 |
| `bytes` | `i32` length (0 to 2,097,152), then the bytes |
| `text` | `bytes` holding UTF-8 |
| `field-value` | a mirrored field's value; its type is the receiver's field at `index` (`host-fields.format`) |

`bits` files list `bits <high>..<low> const <hex>` and `bit <n> <name>`; `text` files give one
`pattern /<regex>/` and the groups' names.
