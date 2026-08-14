# Encounter Scenes

Encounters attach an ephemeral, ordered phase session to one locally managed
EntityEngine mob. Nearby eligible players participate with an encounter-owned
packet Scene. Health, elapsed time, or a named signal can advance one phase per
five-tick service update. Terminal phases remain active until the mob ends or
the encounter is stopped.

Definitions live in `Encounters/*.yml`:

```yaml
SkeletonKingEncounter:
  mob: SkeletonKing
  join-radius: 32
  leave-radius: 36
  scene-conflict: SKIP
  phases:
    Intro:
      scene: KingIntro
      on-enter-skills:
        - KingSpawn
      next:
        any:
          - health-percent-at-most: 70
    Rage:
      scene: KingRageHud
      on-enter-skills:
        - KingRage
      next:
        any:
          - after-ticks: 600
          - signal: shield-broken
    Final:
      scene: KingFinalHud
```

Phase declaration order is significant. `scene-conflict` is `SKIP` or
`REPLACE`; `leave-radius` must be at least `join-radius`. Each criterion mapping
contains exactly one supported key. Encounter mobs and Scenes must be local;
skills use the shared `ee:`/`mm:` resolver.

A local-mob spawner can start an encounter after each successful spawn:

```yaml
KingRoom:
  mob: SkeletonKing
  encounter: SkeletonKingEncounter
```

Scenes may define `TEXT_DISPLAY` entities with stable IDs `EncounterTitle`,
`PhaseStatus`, and `BossStatus`; encounters update those that exist every five
ticks. Session variables include `encounter.id`, `encounter.instance-id`,
`phase.id`, `phase.index`, `mob.id`, `mob.instance-id`, and `player.name`.

Commands:

- `/ee encounter list`
- `/ee encounter active`
- `/ee encounter start <encounter> <mob-uuid>`
- `/ee encounter stop <instance-uuid>`
- `/ee encounter signal <instance-uuid> <name>`

Local skills can use `encounter{action=start;id=SkeletonKingEncounter}`,
`encounter{action=signal;signal=shield-broken}`, or
`encounter{action=stop}`. The caster must be a locally managed mob.

Scene ownership is UUID-based. Encounter cleanup closes only its own Scene, so
an unrelated Scene that replaced the encounter HUD remains open. `SKIP` retries
when the Scene slot becomes free. `REPLACE` claims the slot only on participant
join or phase transition and does not repeatedly replace later external Scenes.
