# Datapack Cookbook

Copyable authoring patterns with plain-language explanation.

- Document status: Active friendly authoring cookbook
- Last updated: 2026-12-15
- Scope: Common trigger, rule, mutator, and ascension patterns

---

## How To Read This File

Each recipe answers three questions:
1. what behavior you want
2. why the chosen scope/shape is correct
3. which JSON pattern to copy from

Use the technical docs for the full contract.
Use this file when you need a working pattern.

## Keep A Renamed Stage Working In Existing Saves

Use this when a released datapack renames a stage ID. Keep the new ID canonical and list the old ID in `aliases`:

```json
{
  "id": "my_pack:nether_expedition",
  "aliases": ["my_pack:nether_opened"],
  "display_name": "Nether Expedition"
}
```

Saved progression and authored references using `my_pack:nether_opened` then resolve to `my_pack:nether_expedition`. An alias must be unique, cannot be another stage's canonical ID, and is deliberately an advanced datapack feature rather than a World Phases GUI field.

## Recipe 1: Unlock A Shared Stage When Any Player Enters The Nether

Use this when:
- the save should progress globally
- one player's first Nether entry should advance the whole server
- cooldown/one-shot tracking should be shared

```json
{
  "schema_version": 1,
  "id": "my_pack:unlock_nether_on_entry",
  "enabled": true,
  "priority": 100,
  "trigger_type": "worldawakened:player_enter_dimension",
  "source_scope": "world",
  "conditions": [
    {
      "type": "worldawakened:current_dimension",
      "parameters": {
        "dimension": "minecraft:the_nether"
      }
    }
  ],
  "actions": [
    {
      "type": "worldawakened:unlock_stage",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "one_shot": true
}
```

Why this uses `world`:
- the event may be caused by a player
- but the trigger should behave like one shared world milestone
- the unlock, cooldown, and one-shot behavior should be shared

## Recipe 2: Let One Player's Action Unlock Shared Progression And Then Grant That Player A Personal Offer

Use this when:
- progression mode is `global`
- one player's action should advance the shared stage state
- a downstream ascension offer should still go to the player who caused the event

```json
{
  "schema_version": 1,
  "id": "my_pack:open_trial_gate",
  "enabled": true,
  "priority": 100,
  "trigger_type": "worldawakened:manual_debug",
  "source_scope": "player",
  "conditions": [],
  "actions": [
    {
      "type": "worldawakened:unlock_stage",
      "parameters": {
        "stage": "my_pack:trial_gate_open"
      }
    }
  ],
  "one_shot": false
}
```

Then pair it with an ascension offer that watches the unlocked stage:

```json
{
  "schema_version": 1,
  "id": "my_pack:trial_offer",
  "display_name": "Trial Offer",
  "enabled": true,
  "trigger_conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:trial_gate_open"
      }
    }
  ],
  "choice_count": 3,
  "selection_count": 1,
  "candidate_rewards": [
    "my_pack:reward_a",
    "my_pack:reward_b",
    "my_pack:reward_c"
  ],
  "candidate_reward_tags": [],
  "offer_mode": "explicit_list",
  "weighting_rules": {},
  "ui_priority": 10,
  "allow_duplicates_across_players": true,
  "reward_repeat_policy": "block_all"
}
```

Why this uses `player`:
- the trigger must carry a player source
- global stage progression can still be unlocked if progression mode is `global`
- the player source is preserved for the follow-up player-owned ascension flow
- because the example offer uses `reward_repeat_policy: block_all`, rewards the player previously rejected in earlier offers should not be offered again later either

### Give the trial offer its own appearance

In the offer above, add `"theme": "my_pack:embers",` next to `display_name`. Create a client resource pack with this file at `assets/my_pack/ascension/themes/embers.json`.

```json
{
  "parent": "worldawakened:default"
}
```

This starts with the bundled design. Follow [Ascension themes](../ASCENSION_THEMES.md) to replace its colours, artwork, sounds and animation settings. A reward can use `"icon": {"item":"minecraft:blaze_powder"}` or `"icon": {"texture":"my_pack:textures/gui/ember.png"}`. Put that PNG in the resource pack at `assets/my_pack/textures/gui/ember.png`. The offer and reward JSON stay in the server datapack.

Enable the resource pack, reload client resources with **F3 + T**, then open `/wa config` → **Ascension** → **Trial Offer** → **Theme & Preview**. Choose the theme and press **Preview**. A preview is safe to confirm even in your main world. Remove `theme` from the datapack offer to inherit the global appearance. If you saved a separate world override, use **Use Global**, **Done** and **Apply** there too.

To try a finished alternative first, copy the [Tideglass example pack](../../example_resourcepacks/tideglass/) into your instance's `resourcepacks` folder and enable it. Select `tideglass:tideglass` in the picker. Use **R** inside the preview to replay the opening.

## Recipe 3: Per-Player Advancement Progression

Use this when:
- each player should advance independently
- one player's advancement should not unlock stages for everyone else
- server config uses `progression.mode = "per_player"`

```json
{
  "schema_version": 1,
  "id": "my_pack:first_advancement_unlock",
  "enabled": true,
  "priority": 100,
  "trigger_type": "worldawakened:advancement_completed",
  "source_scope": "player",
  "conditions": [
    {
      "type": "worldawakened:advancement_completed",
      "parameters": {
        "advancement": "minecraft:story/mine_stone"
      }
    }
  ],
  "actions": [
    {
      "type": "worldawakened:unlock_stage",
      "parameters": {
        "stage": "my_pack:stone_age"
      }
    }
  ],
  "one_shot": true
}
```

Why this uses `player`:
- the advancement belongs to a player
- in `per_player` mode, the unlocked stage lands in that player's stage state

## Recipe 4: World Rule That Reacts To A Shared Stage

Use this when:
- one unlocked stage should activate shared follow-up logic later
- you want deterministic single-pass behavior

```json
{
  "schema_version": 1,
  "id": "my_pack:shared_followup_rule",
  "enabled": true,
  "priority": 10,
  "execution_scope": "world",
  "conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "actions": [
    {
      "type": "worldawakened:mark_rule_consumed",
      "parameters": {}
    }
  ],
  "weight": 1,
  "chance": 1
}
```

Why this uses `world` execution scope:
- it is reacting to shared stage state
- it is meant to consume or act once for the shared world timeline

## Recipe 5: Manual Debug Trigger For Safe Local Testing

Use this when:
- you want a deterministic authored trigger path
- you do not want to wait for the live gameplay condition

```json
{
  "schema_version": 1,
  "id": "my_pack:test_unlock",
  "enabled": true,
  "priority": 100,
  "trigger_type": "worldawakened:manual_debug",
  "source_scope": "player",
  "conditions": [],
  "actions": [
    {
      "type": "worldawakened:unlock_stage",
      "parameters": {
        "stage": "my_pack:test_stage"
      }
    }
  ]
}
```

Run it with:

```text
/wa trigger fire my_pack:test_unlock player Dev
```

Use `source_scope: "world"` instead if you want a shared global debug trigger with no player-bound downstream actions.

## Recipe 6: Authoring Choice Guide

If you are stuck between `world` and `player`, decide like this:

Use `world` when:
- the trigger's identity should be shared for the whole save
- one-shots/cooldowns/counters should be shared
- the downstream behavior is world-owned

Use `player` when:
- the trigger needs a real player source
- the downstream behavior is player-owned
- you want independent player trigger history
- ascension or messaging needs a bound player

## Recipe 7: Testing The Pattern You Authored

After authoring a new trigger/rule pattern:
1. validate the datapack
2. inspect stage state before firing anything
3. fire the trigger with the correct target and optional dimension
4. inspect stage state again
5. inspect active rules
6. inspect ascension state if the pattern is supposed to touch offers

This catches scope mistakes early.

## Recipe 8: Create Your First Randomly Generated Mutant

Use this when you want a mutation to roll from reusable effects instead of selecting only a named authored mutator.

1. Define two compatible effects. Each has a gameplay value, a selection weight, and a power score. The power score classifies the completed roll; it does not change the effect's gameplay value.

```json
{
  "id": "my_pack:swift",
  "scope": "mob_mutation",
  "effect_type": "worldawakened:movement_speed_multiplier",
  "parameters": { "multiplier": 1.12 },
  "power": 6,
  "selection_weight": 18,
  "allow_repeat": false
}
```

```json
{
  "id": "my_pack:watchful",
  "scope": "mob_mutation",
  "effect_type": "worldawakened:follow_range_bonus",
  "parameters": { "bonus": 8.0 },
  "power": 4,
  "selection_weight": 12,
  "allow_repeat": false
}
```

2. Put them in a generated pool. This pool mostly rolls one effect, but can roll both because it contains two non-repeating compatible candidates.

```json
{
  "id": "my_pack:early_generated_mutations",
  "scope": "mob_mutation",
  "mode": "generated",
  "configured_effects": ["my_pack:swift", "my_pack:watchful"],
  "combination_sizes": [
    { "size": 1, "weight": 80 },
    { "size": 2, "weight": 20 }
  ]
}
```

3. Reference that generation pool from your ordinary mutation-pool authoring flow.

If a mob rolls both effects, its resolved power is `10`. The rarity resolver assigns the highest configured rarity threshold at or below `10`. World Awakened persists the complete rolled effect values with that mob, so changing `swift` later does not alter a mob that already spawned.

For a pool that sometimes uses named curated mutations and sometimes generates effects, use `"mode": "mixed"`. The final mutation still records whether that particular result was **curated** or **generated**; “mixed” is the pool's generation policy, not a runtime result type.

See [RARITY_AND_GENERATION.md](../RARITY_AND_GENERATION.md) for the complete schema and safety rules.

## Recipe 9: Give A Mutated Mob Gear Without Breaking The Whole Mutation

Use this when:
- you want a mutator to hand a mob one or more authored items
- you want the runtime to pick the natural slot from the item when possible
- you do not want one unsupported equipment branch to kill the rest of the mutator

```json
{
  "id": "my_pack:armed_guard",
  "display_name": "Armed Guard",
  "weight": 1,
  "eligible_entities": ["minecraft:zombie"],
  "components": [
    {
      "type": "worldawakened:max_health_bonus",
      "parameters": {
        "amount": 6.0
      }
    },
    {
      "type": "worldawakened:equip_item",
      "parameters": {
        "item": "minecraft:iron_sword",
        "slot": "auto",
        "drop_chance": 0.1,
        "enchantments": [
          { "id": "minecraft:sharpness", "level": 2 }
        ]
      }
    }
  ]
}
```

Why this shape works:
- `slot: "auto"` keeps authoring simple and lets the runtime use the item's normal vanilla equipment slot
- you can author multiple `equip_item` entries in one mutator when you want several gear pieces
- if the mob cannot use the resolved slot or cannot hold the authored hand item, World Awakened skips only that `equip_item` component and keeps other valid components on the mutator

Testing loop:
1. reload and validate the datapack
2. force or spawn the target mob
3. run `/wa mob inspect`
4. if the gear did not apply, check failed-closed component entries for `WA_MUTATOR_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE`

## Recipe 10: Add Mutation Visuals (Outline + Vanilla Particles) Without Gameplay Potions

Use this when:
- you want a clear mutation outline tell that works on awkward mob shapes
- you want vanilla-looking visual flair on top of the outline
- you do not want to make custom particle art
- you want potion-style particles without applying the gameplay effect itself

```json
{
  "id": "my_pack:berserker_visuals",
  "display_name": "Berserker Visuals",
  "weight": 1,
  "eligible_entities": ["minecraft:zombie"],
  "components": [
    {
      "type": "worldawakened:movement_speed_multiplier",
      "parameters": {
        "multiplier": 1.2
      }
    },
    {
      "type": "worldawakened:glow_style",
      "parameters": {
        "color": "#66ff66",
        "brightness": 0.9,
        "see_through_walls": false,
        "pulse": false
      }
    },
    {
      "type": "worldawakened:effect_particles",
      "parameters": {
        "effect_type": "minecraft:strength",
        "color": "#66ff66",
        "count": 3,
        "interval_ticks": 10
      }
    }
  ]
}
```

Why this shape is correct:
- `movement_speed_multiplier` changes the actual mob speed
- `glow_style` adds the WA-owned silhouette outline mutation tell
- `effect_particles` reuses the vanilla mob-effect particle visual only
- no gameplay potion effect is applied to the mob

Direct particle example:

```json
{
  "type": "worldawakened:ambient_particles",
  "parameters": {
    "particle": "minecraft:dust",
    "color": "#33ff66",
    "size": 0.8,
    "count": 4,
    "offset_x": 0.3,
    "offset_y": 0.6,
    "offset_z": 0.3,
    "speed": 0.01,
    "interval_ticks": 8
  }
}
```

Notes:
- use `glow_style` as the primary mutation readability tell
- use `effect_particles` for vanilla potion-style visuals
- use `ambient_particles` for direct simple particle emission
- use `/wa mob inspect` to confirm active `glow_style` and particle visual state on the mutated mob

## Recipe 11: Add A Live Combat Ability To A Mutator

Use `on_hit_effect` for a bounded debuff after a successful hit:

```json
{ "type": "worldawakened:on_hit_effect", "parameters": { "effect": "minecraft:poison", "duration_ticks": 80, "amplifier": 0, "chance": 0.35 } }
```

Use `life_steal` as a fraction of damage actually dealt (`0.10` heals 10%). Use `death_explosion` for an entity-damaging, block-safe death burst:

```json
{ "type": "worldawakened:life_steal", "parameters": { "amount": 0.10 } }
{ "type": "worldawakened:death_explosion", "parameters": { "amount": 3.0 } }
```

Test these with force/spawn-test commands and `/wa mob inspect` before placing them in broad pools. Death explosions do not break blocks or chain through other explosive mutators.

## Matching one crafting result or block

To count a crafted compass, set the trigger type to `worldawakened:item_crafted` and the source scope to `player`. Put this entry in `conditions`.

```json
{ "type": "worldawakened:item_crafted", "parameters": { "item": "minecraft:compass" } }
```

To count a placed beacon, use `worldawakened:block_placed` for both types and `{"block":"minecraft:beacon"}` for the parameters. Breaking uses `worldawakened:block_broken`. For machines, use a hidden inventory advancement so a player can collect the output from a chest. A recipe-specific advancement can distinguish two recipes for the same result.

To let an event start only at night, add `{"type":"worldawakened:time_of_day_range","parameters":{"min":13000,"max":23000}}` to the pressure profile's conditions. A start near dawn can run into daylight.

## Testing player and mob effects

For a modded stat, follow the [attribute example and migration steps](../DATAPACK_AUTHORING.md#registered-player-attributes). Search by the mod namespace in the attribute picker. Check that two total multipliers of 10% and 20% show a combined 32% in the journal and that removing either reward leaves the other contribution intact.

These are component lists. Copy one into the matching definition under `components`, then use `/reload` and `/wa reload validate`. Changing the component catalogue alone does not add rewards to offers or mobs to pools.

### Find a guarded chest

Give a test reward the following components. Claim it, then stand near an unopened dungeon chest and a wall with hostile mobs behind it. Hostile silhouettes should be red and mutated ones gold. Other players without these effects see their usual view. The loot pointer tracks unopened containers that still have a loot table, so manually filled chests are ignored. Open the chest and the pointer should move or disappear.

```json
[
  { "type": "worldawakened:hostile_wall_sense" },
  { "type": "worldawakened:elite_detection" },
  { "type": "worldawakened:loot_detection" }
]
```

### Resist fire and slow enemies

This reduces damage from tagged sources by half and gives a successful hit a 25% chance to slow a target for three seconds.

```json
[
  { "type": "worldawakened:damage_type_resistance", "parameters": { "damage_type": "#minecraft:is_fire", "amount": 0.5 } },
  { "type": "worldawakened:on_hit_effect_passive", "parameters": { "effect": "minecraft:slowness", "duration_ticks": 60, "chance": 0.25 } }
]
```

### Limit a mob to two helpers

Add this list to a named mutation. Use an engaged mob in a dark open area with solid ground. Each successful summon consumes a lifetime slot, even if the helper dies. A failed attempt waits for the next interval. For a group of possible helpers, replace `entity` with `entity_tag` and a tag ID. Choose types suited to the same terrain and lighting. Each caster keeps its selected type.

```json
[
  { "type": "worldawakened:reinforcement_summon", "parameters": { "entity": "minecraft:husk" } },
  { "type": "worldawakened:summon_cooldown", "parameters": { "seconds": 15 } },
  { "type": "worldawakened:summon_cap", "parameters": { "max": 2 } }
]
```

See [the component catalogue](../COMPONENT_REFERENCE.md) for the other effects and valid ranges.

## Make a mutation stronger over time

Open **Mob Mutations**, edit a named mutation and choose **Configure** on a numeric effect. Set the starting amount, open **Stage overrides**, then search for a stage with **Add stage**. Enter the replacement value. Add later stages last. Use the arrows to revisit entries and click the stage name to remove an entry. Return with **Back**, save the component and apply the mutation.

Test with fresh mobs before and after an unlock. The earlier mob should keep its old stats and both should reveal the same Field Notes entry. For two mutations that each grant 20 attack damage, select **Highest** on both to cap their combined bonus at 20. See [JSON examples](../DATAPACK_AUTHORING.md#stage-scaled-mutations).

## Building an encounter

Create an invasion profile in `data/<your namespace>/invasion_profiles/` and add an `encounter` object. Start with a pool of hostile mobs, `count`, `max_active`, `max_total` and a `clear` objective. Test with `/wa invasion start <profile ID>` and inspect `/wa invasion encounters`. Place a player in the target dimension. The event will wait for any configured opening story before its first wave. Use the authoring guide's [0.3.6 encounter example](../DATAPACK_AUTHORING.md#036-encounter-authoring) to add waves, stage scaling and rewards.

## Give mobs reactive combat moves

Use the [reactive components](../COMPONENT_REFERENCE.md#reactive-mutation-moves) in named mutation definitions. Flaring forms a warning circle and sends one expanding edge across reachable ground. Jump to clear its low edge or retreat beyond its maximum radius. Barbed volley shows three orbiting dripstone spikes, then locks their firing directions before release. Sidestep after they point at you or take cover behind a solid block. Use barbed_volley from the component reference and omit passive thorns if you want only the dodgeable move. Replicating uses fresh copies and suppresses their loot and XP. Try an enclosed test room before deploying a new pool and check placement failures rather than weakening spawn protections.

## Shared mutation role colours

Use the same glow_style color value for mutations that share a role. A mob carrying several role colours cycles through them, while duplicate colours share one step. Change the common server TOML's mutators.glow_color_hold_ticks and glow_color_transition_ticks to tune the rhythm, then rejoin to refresh tracking. Wall visibility still belongs to each style.

## Make debuffs easier to see

Open an on-hit effect component and choose Impact particles. Enable the burst and choose a vanilla particle. Use snowflake for cold effects or dust with a colour for custom debuffs. Keep the count modest and use the default ten-tick victim cooldown when testing crowded combat. A resisted effect gives no success burst. Several mobs striking one player share that player's visual cooldown, while their debuffs still apply normally.

The [component examples](../COMPONENT_REFERENCE.md#victim-bursts-for-on_hit_effect) include Frostbound, Nullbound and Corrupted patterns. Replace custom effect placeholders with IDs registered by the pack. An explicit on-hit Slowness entry also replaces frost_package's separate application.
