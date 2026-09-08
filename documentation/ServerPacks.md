# Server packs

> Temporarily disabled: the RRE-backed `server_sync` runtime path is not registered at present.
> Packs with `server_sync: true` are loaded as ordinary local addons, and are not transferred
> during connection setup. The design and implementation notes below are retained for later
> re-enabling.

The RRE integration slice remains in the source tree for later re-enabling: it can register plain items
and single-state blocks for a world/session, transfer their definitions and assets, and remove
Obsidian's session-owned state on disconnect. It is not active in the current runtime.

Ordinary packs keep their existing startup behavior and still need matching installations on the
server and client. While the feature is disabled, `server_sync` is ignored and the pack loads through
the ordinary startup path.

## Historical example

The hand-authored [SessionTutorial](./Examples/SessionTutorial/README.md) pack documents the former
RRE path. It is not a remote server-pack test while that path is disabled; install it on both sides
if you want to exercise the ordinary local-addon behavior.

The opt-in is at the root of modern pack metadata:

```json
{
  "version": 5,
  "server_sync": true,
  "format": "JSON",
  "addon": {
    "id": "session_example",
    "name": "Session Example",
    "version": "1.0.0",
    "format": "obsidian"
  }
}
```

The example references vanilla models. After joining, use `/give @s session_example:gem` and
`/give @s session_example:gem_block`. The gem stacks to 16. The block emits light, can be placed and
picked, and drops its block item when broken. These are intended behaviors awaiting runtime checks.
Session entries are currently obtained through commands; creative-tab integration comes later.

## Supported definitions

Only files directly in `content/<addon id>/item/` and `content/<addon id>/block/` are accepted.
Supported source extensions are normalized through the same addon format readers as startup packs.
Templates, shared settings, scripts, events, custom components, other content modules, and authored
`data/` files are outside this slice. Unsupported fields or paths fail preparation. When the feature
is re-enabled, modern metadata with `server_sync: true` will opt into this subset; legacy metadata
retains the ordinary startup behavior.

| Field | Plain item | Simple block |
| --- | --- | --- |
| `block_type` | Not applicable | Omit or use `"block"`. |
| `information.name` | Plain string | Plain string for its block item. |
| `information.item_properties.max_stack_size` | Integer 1–99; default 64 | Same for its block item. |
| `information.has_item` | Not applicable | Boolean; default true. |
| `information.block_properties.hardness` | Not applicable | Finite number, at least -1; default 3. |
| `information.block_properties.resistance` | Not applicable | Nonnegative finite number; default 3. |
| `information.block_properties.luminance` | Not applicable | Integer 0–15; default 0. |
| `information.block_properties.collidable` | Not applicable | Boolean; default true. |
| `rendering.model` | Not applicable | Existing model id; default `<id>:block/<filename>`. |
| `rendering.item_model` | Existing model id; default `<id>:item/<filename>` | Optional override for its inventory model; defaults to the block model. |

Models referenced by these fields can be vanilla models or authored files in `assets/<addon id>/`.
Inline model objects and additional rendering settings are not supported yet. Obsidian provides
missing blockstate and item-definition files in memory. Authored versions of those asset files win.
Simple blocks with items get a generated self-drop loot table. Blocks without items do not drop an item.

Each session namespace must be unique and cannot be `minecraft` or `obsidian`. Existing startup packs
and existing registry entries are checked for conflicts before any session object is constructed.
A block item and an explicit item with the same id are a conflict. Invalid local session packs prevent
world loading, with the pack path and reason in the log.

## Registration, transfer, and cleanup

When re-enabled, startup discovery prepares opted-in packs without injecting them into Fabric's mod list
or Obsidian's global content registries. The server's RRE world-load callback registers the prepared entries. Its
block helpers populate the block-state mapper; the transfer includes each block's first state ID.

Definitions and assets are separate entries in a bounded transfer bundle. The bundle includes pack
ids, versions, names, and the block-state manifest. Indexed 8 KiB fragments tolerate RRE's packet
reordering, and the client checks the complete bundle's SHA-256 before parsing it. Expanded and
compressed data are limited to 32 MiB per session, with at most 8,192 files. No paths are extracted
from network data onto disk. Transfers currently send the full prepared set on every connection;
cache negotiation is a later optimization.

The protocol-2 manifest includes the server's numeric block and item registry IDs as well as each
block's first state ID. Local registration allocates IDs through RRE's `LocalExtensionRegisterHelper`;
remote registration supplies those exact IDs through `RemoteExtensionRegisterHelper`. Before creating
entries, the client rejects missing, extra, duplicate, out-of-range, or occupied numeric IDs in each
mapping. Older session protocol versions are rejected.

The client reconstructs the validated entries on its main thread. It mounts the session's resource
snapshot through Packwright and reloads resources. A mixin delays vanilla's known-pack response until
that work finishes, before RRE freezes the extension registries at the same packet boundary. A failed
or incomplete transfer, registration failure, or failed resource reload stops the connection. The
resource-readiness gate has a 120-second timeout. Integrated worlds have a corresponding gate before
`Minecraft.doWorldLoad`, because RRE does not send their definitions through the network.

RRE owns registry rollback. Obsidian removes its block-to-item links and resource snapshot, invalidates
pending client work, releases fragment buffers, and requests a resource reload without the departed
session. Canceled integrated-world loading releases its pending world stem and storage access.
Local prepared definitions remain as inputs for the next integrated world; they are not registered
in a remote session unless that server sends them. The `server_obsidian_addons/` cache is not scanned
at startup and is not used by this new transfer path.

## Local RRE dependency when re-enabled

This integration targets the local RRE API with separate `LocalExtensionRegisterHelper` and
`RemoteExtensionRegisterHelper` interfaces and `RegistryExtensionLoader.cleanup(CleanupReceiver)`.
The build currently defaults to `com.nerjal:runtime_registry_extender:0.1-beta.10` through `mavenLocal()`;
`rre_version` is an overridable project property. RRE is a separate required mod, not embedded in
Obsidian. Update and publish the local library for Obsidian's Minecraft version before building or
running this slice. No Gradle, javac, compilation, or datagen was run while implementing it.

The user is updating the library separately. The inspected older beta.7 build is not sufficient:
its Minecraft metadata targets snapshot 4, and its packet writer/reader disagree about an entry-length
field. The inspected source also needs the packet-packing capacity check corrected and registry
rollback to handle failures before extensions have frozen. Cleanup callbacks must run for normal
shutdown and failed configuration. Recheck these against the updated build before runtime testing.

Obsidian's blanket `MappedRegistryMixin` freeze/write bypass is already absent from the active mixin
configuration. The new path uses RRE's helpers and does not enable that bypass. The old
`ContentPackSyncClient` / `ContentPackSyncNetworking` initialization remains disabled; this slice does
not turn on the metadata-only sync path.

## Verification checkpoints

Source inspection checked the registration and resource paths and the relevant method descriptors
in the actual cached Minecraft 26.3-pre-1 jar. Example JSON, entrypoint/mixin metadata, documentation
links, and diff whitespace can be checked without compiling. These do not prove runtime behavior.

The developer should run these checks after updating RRE and compiling:

| Scenario | Expected result |
| --- | --- |
| Dedicated server with SessionTutorial; client has only the mods | Both ids exist, models render, stack limit works, block places and drops correctly. |
| Same example in an integrated world | Entries register before world data loads; resource reload finishes before world entry. |
| Disconnect, then join a server with no session packs | Old ids, pick-block links, and assets do not remain active. |
| Join a second server with a different version/content set | Only that server's definitions are active; local opted-in inputs do not override them. |
| Two packs collide, or a startup item/block already uses an id | Reject the whole session before constructing its entries. |
| Unsupported fields, scripts, data, or nested content directories | Error identifies the unsupported declaration/path; no partial pack is silently accepted. |
| Reordered fragments | Reassembly succeeds and the hash matches. |
| Missing/conflicting fragments, excessive sizes, bad hash | Configuration fails; pending work and registry extensions are cleaned up. |
| Resource reload failure or canceled join | World entry is blocked, session resources are released, next connection works. |
| Server/client numeric block, item, and first state IDs, including different allocation orders | Identical for every session entry. |
| Missing, extra, duplicate, out-of-range, or occupied numeric registry/state IDs | Reject before constructing session entries. |
| Quit an integrated world and open another | RRE rollback and Obsidian cleanup both run; the next world registers cleanly. |

## Following slices

Extend the registration context to more existing modules while retaining source validation and
explicit cleanup ownership. Companion blocks, entities, containers, and fluids need separate audits.
The previously inspected fluid helper accepted a first-state-ID argument without using it; recheck
its updated implementation before enabling fluids.

Shared definitions and cross-pack dependencies need preparation order and reference resolution.
Server commands, scripts, and world events should execute on the server; client-specific behavior
needs its own explicit contract. Add creative-tab integration, richer names/settings/rendering,
manifest-based cache negotiation, and larger asset delivery after this slice's lifecycle is verified.
