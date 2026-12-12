# Ingredients

A test for "is this the right item". Used inside other files, never on its own — most visibly as the
`conversion_item` on a block [`convertible`](./Blocks.md#convertible).

## String form

Most of the time an ingredient is just a name, written the way vanilla writes one — an item id, or a
tag with a `#`:

```json
"minecraft:clay"
"#c:string"
```

## By item

```json
{ "id": "minecraft:clay" }
```

`item` still loads in place of `id`.

## By tag

```json
{ "tag": "c:string" }
```

A `#` means a tag wherever it is written, so `{ "id": "#c:string" }` is the same thing. Any item in the
tag matches, which is usually what you want for a family of tools:

```json
{ "conversion_item": "#minecraft:pickaxes" }
```

## Limits

Only `id` and `tag` are supported. Custom, mod-defined ingredient types cannot be used in content
packs — packs are read while the game is still starting up, before those types exist.

Give exactly one of the two. `id` is checked first, so an object with both silently ignores its `tag`,
and an object with neither is dropped entirely — as is an `id` naming something that does not exist.

## See also

* [Item Stacks](./ItemStack.md) — for *describing* an item rather than matching one.
* [Chisel Mappings](./ChiselMappings.md) — where a richer block-side predicate is available.
