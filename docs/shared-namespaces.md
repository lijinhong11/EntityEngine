# Shared Namespaces

Mobs, drop tables, and spawners use the same reference syntax:

- `ee:id` is EntityEngine-local only.
- `mm:id` is MythicMobs-only and preserves the Mythic ID casing after the prefix.
- `id` is local-first; MythicMobs is consulted only when no local definition matches.

Any other namespace prefix is invalid. Public `ids()` methods expose qualified
IDs (`ee:` and `mm:`), sorted
deterministically. Local `definition()` methods return only local definitions; a
Mythic-only mob or spawner is never represented as an EntityEngine definition/view.

EntityEngine skill components use the same policy: `ee:name` forces a local
component, `mm:name` forces MythicMobs, and unqualified names resolve local-first.

MythicMobs can call EntityEngine through these event-registered public components:

- `ee:skill{s=Foo}`
- `ee:mob{mob=Foo;amount=1}`
- `ee:drop{table=Foo}`
- `ee:spawner{spawner=Foo;action=trigger|enable|disable}`
- `ee:mechanic{component=...}`
- `@ee:targeter{component=...}` (entity targets only; location results are rejected)
- `?ee:condition{component=...}`

`ee:mob` routes each summon through `EntityEngineApi.mobs().spawn`.
`ee:drop` is the reverse drop bridge rather than a Mythic custom drop:
it accepts an explicit target/location and delegates to `DropApi`, so both local
and Mythic tables share the same resolver. Mythic tables are executed through
`DropMetadataImpl` and `LootBag.drop`. `ee:spawner` delegates
to the shared spawner API. Mythic spawner enable, disable, and activation are
accepted actions; an accepted trigger does not promise that Mythic subsequently
spawned a mob.

When MythicMobs is absent, all integration is discovered reflectively and the
core runtime uses an empty external provider. No Mythic API type is loaded by
the core lifecycle path.
