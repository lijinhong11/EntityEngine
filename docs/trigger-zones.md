# Trigger Zones

Trigger zones connect player crossings to ordered spawner actions. EntityEngine polls eligible players every five ticks instead of listening to `PlayerMoveEvent`. An eligible player is online, valid, alive, and not in spectator mode.

## Configuration

Place `.yml` files under `TriggerZones/`. Property names are strict lower-kebab-case. Point zones are inclusive 3D spheres and cuboids are inclusive normalized axis-aligned boxes.

```yaml
KingRoomEntrance:
  type: POINT
  world: world
  point: "0.5,65.0,0.5"
  radius: 6
  policy: OCCUPANCY
  on-enter:
    - spawner: ee:KingRoom
      action: enable
    - spawner: ee:KingRoom
      action: trigger
  on-exit:
    - spawner: ee:KingRoom
      action: disable

CastleInterior:
  type: CUBOID
  world: world
  min: "-20,60,-20"
  max: "20,90,20"
  policy: EACH_PLAYER
  on-enter:
    - spawner: mm:CastleGuards
      action: trigger
```

`POINT` requires `world`, `point`, and a finite positive `radius`, and forbids `min` and `max`. `CUBOID` requires `world`, `min`, and `max`, and forbids `point` and `radius`. Every coordinate contains exactly three finite numbers. A zone needs at least one `on-enter` or `on-exit` action.

Spawner references support `ee:`, `mm:`, and unqualified local-first lookup. Actions are `enable`, `disable`, and `trigger`. A false result from a spawner action is normal, does not log an error, and does not stop later actions.

## Policies

`OCCUPANCY` is the default. Enter actions run only on the aggregate `0 -> 1` transition and exit actions only on `1 -> 0`. This prevents one player from disabling a spawner while another remains in the zone.

`EACH_PLAYER` runs the relevant action list for every individual transition.

Startup, successful configuration reload, and runtime physical registration seed current occupants without actions. Runtime zones and their exact occupancy survive EntityEngine configuration reload. Physical zones always reconcile from the complete online-player set, including after quits, so overlapping crossings cannot create a false empty edge. Logical occupancy exits immediately on quit, death, or world change. Disabling an owner plugin, unregistering a zone, and shutting down EntityEngine remove state without actions.

## Commands

- `/ee zone list`
- `/ee zone active`
- `/ee zone pulse <zone> <player>`

## Plugin API

Obtain the API through Bukkit's `ServicesManager`. All trigger-zone methods are main-thread-only and throw `IllegalStateException` off-thread.

```java
RegisteredServiceProvider<EntityEngineApi> registration = Bukkit.getServicesManager()
        .getRegistration(EntityEngineApi.class);
EntityEngineApi entityEngine = Objects.requireNonNull(registration).getProvider();

TriggerZoneApi.ZoneActions actions = new TriggerZoneApi.ZoneActions(
        List.of(new TriggerZoneApi.SpawnerAction(
                "ee:KingRoom", TriggerZoneApi.SpawnerActionType.TRIGGER)),
        List.of());
TriggerZoneApi.Registration zone = entityEngine.triggerZones().register(
        this,
        "courtyard",
        new TriggerZoneApi.PointRadius("world", 10, 65, 10, 4,
                TriggerZoneApi.TriggerPolicy.EACH_PLAYER, actions));
```

Runtime IDs are `<sanitized-plugin-name>:<local-id>`, case-insensitive; `ee` and `mm` are reserved. Configured IDs are exposed as `ee:<id>`, and only configured IDs support unqualified lookup. Registration requires an enabled owner. Handles are idempotent and token-safe, and owner zones are automatically removed on `PluginDisableEvent`.

Use `LogicalPoint` for durable API-driven occupancy. Only logical points accept `enter` and `leave`; physical polling never changes them. `OCCUPANCY` uses first/last logical edges and `EACH_PLAYER` uses every player edge. `pulse` works with any named zone, directly runs enter actions followed by exit actions, and never changes occupancy. It returns whether the zone resolved, regardless of individual spawner action results.
