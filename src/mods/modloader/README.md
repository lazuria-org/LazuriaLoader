# ModLoader

`client` drives the player's ModLoader. `server` is a ModLoader and ModLoaderMP for the dedicated server. `common` is what both share.

**Not here:** The 1.2.5 ModLoader API is in `bridge125`.

| | |
| --- | --- |
| Starts at | `ClientAdapter`, `ServerAdapter` |
| Uses | `api` |
| Rules | [ADAPTER_SPI.md](../../../docs/ADAPTER_SPI.md) |
