# Item Stacks

An item with a count and optional components. Used inside other files, never on its own.

## String form

A bare item id is a stack of one:

```json
"minecraft:stick"
```

## Object form

The object form is vanilla's own item stack format — the same shape data packs and `/give` use:

```json
{
  "id": "minecraft:diamond_sword",
  "count": 1,
  "components": {
    "minecraft:custom_name": { "text": "Siege Breaker" },
    "minecraft:enchantments": { "minecraft:sharpness": 5 }
  }
}
```

| Field | Meaning |
| --- | --- |
| `id` | Item id. `item` still loads in place of it. |
| `count` | Stack size, 1–99. Defaults to 1, so leave it out for one. |
| `components` | Data components, in the vanilla format for the version you are targeting. |

## When it is read

A stack is kept as written and read when it is used — when the reward is handed over, the mob spawns,
the crate is rolled — against the running world's registries. That is what lets a component name
something a data pack registers, such as an enchantment: those do not exist yet when packs load. A
stack read that way also follows a `/reload`.

A stack that cannot be read — a typo in `id`, a malformed component — gives nothing, and logs a warning
naming it the first time.

## Where stacks are used

* Recipe `result` and `results` on [processing stations](./ProcessingStations.md), and a fuel's `remainder`.
* Crate `entries` in a [custom menu](./CustomMenu.md).
* `give_item` and `drop_item` [actions](../Events.md), which take `id`, `count` and `components` on the action itself.
* `convert_item`'s `converted_item` and `particle_item`.
* Mob `equipment` in [world events](./WorldEvents.md#shaping-the-mobs) and `spawn_entity`.
* A food's `return_item` and a bush's `berry`.

## See also

* [Ingredients](./Ingredient.md) — for *matching* an item rather than describing one.
