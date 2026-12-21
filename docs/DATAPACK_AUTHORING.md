# World Awakened Datapack Authoring Guide

Datapack format and content contract for user-created progression/content packs.

- Document status: Draft for implementation
- Last updated: 2026-12-15
- Applies to: Minecraft 26.1.2 + NeoForge + World Awakened (`worldawakened`)

---

## 0. Governance and Maintenance

This file is the canonical datapack shape and field contract for World Awakened content.

Related contracts:
- [SPECIFICATION.md](SPECIFICATION.md)
- [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md)
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- [SCOPE_MATRIX.md](SCOPE_MATRIX.md)
- [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)
- [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md)
- [docs/README.md](README.md)
- [README.md](../README.md)
- [AGENTS.md](../AGENTS.md)

Update rule:
- Update this file in the same change whenever datapack schemas, object fields, reference rules, validation outcomes, or authoring examples change.
- Keep this file aligned with shared condition/action/scope/component contracts.

---

## 1. Scope

This document defines:
- how to structure a World Awakened-compatible datapack
- required and optional JSON fields per object type
- reference rules between objects
- validation/error behavior expectations
- practical examples for pack authors

This is a format/contract guide. It does not define Java internals.
For the canonical mutation/ascension component catalog and per-component parameter/status details, see [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md).
For built-in content and the future native editor direction, see [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md).
Shared framework contracts for scopes, conditions, actions, component composition, and status taxonomy are defined in [SPECIFICATION.md](SPECIFICATION.md) Sections `3B`-`3F`.

---

## 2. Compatibility and Assumptions

- Target game version: Minecraft `26.1.2`
- Target mod loader stack: NeoForge + World Awakened
- Datapacks must be valid JSON (no comments, no trailing commas)
- IDs are `Identifier` values (`namespace:path`)
- Invalid required fields should fail validation for that object

Unknown field handling:
- unknown top-level object fields should be ignored with a warning by default
- deeply typed or codec-validated branches may reject unknown fields during validation
- unknown fields must never silently change runtime behavior

Localization fallback behavior:
- translation key components may be used anywhere the schema accepts text components
- if a translation key is missing, the raw key should be displayed
- raw strings remain valid without localization
- datapacks should prefer translation keys for portability across languages

Minecraft 26.1.2 uses data pack format 101.1. Put this `pack.mcmeta` beside the pack's `data/` directory. The format numbers describe Minecraft compatibility and are independent of the `schema_version` on World Awakened definitions.

```json
{
  "pack": {
    "description": "My World Awakened campaign",
    "min_format": [101, 1],
    "max_format": [101, 1]
  }
}
```

---

## 2A. Bundled Content and Native Editor Interop Contract

World Awakened includes a conservative built-in Standard profile and will add a native in-game editor incrementally.

Interop rules:
- there is one shared datapack/data contract across manual JSON authoring, bundled defaults, runtime-authored state, and native-editor overrides
- editor exports must remain canonical World Awakened datapack JSON, not a proprietary intermediate format
- deterministic export ordering is recommended to keep diffs stable
- import workflows should preserve IDs and references unless intentionally edited
- schema-version mismatches should surface as migration warnings or errors with actionable diagnostics
- native-editor apply payloads must use the same canonical object shapes as datapack files
- native-editor apply operations are permission-checked, revision-checked, and runtime-validated before commit; invalid objects fail closed with diagnostics
- internal scopes are inferred where safe, while advanced JSON authoring retains the full explicit contract

Canonical export layout must remain:

```text
data/<namespace>/
  stages/
  trigger_rules/
  rules/
  mob_mutators/
  mutation_pools/
  rarities/
  configured_effects/
  effect_generation_pools/
  ascension_rewards/
  ascension_offers/
  loot_profiles/
  invasion_profiles/
  integration_profiles/
```

Bundled defaults use the `worldawakened:defaults/...` ID family. An external datapack resource with the exact same namespace and path replaces its bundled counterpart through normal pack precedence. A differently named object is additive, so authors building a fully custom experience should deliberately replace or disable the bundled definitions rather than unintentionally layering more eligible pools onto them.

The shipped family includes ranked stages with unified mutation pools and optional curated combinations, personal Ascension offers/rewards, additive mutation loot profiles, and pressure-event profiles. The exact provisional values and stable IDs are catalogued in [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md).

Set `general.enable_builtin_gameplay=false` in `worldawakened-common.toml` to filter the complete `worldawakened:defaults/...` family during reload. Other namespaces and other `worldawakened` paths remain available.

---

## 3. Pack Layout

Recommended folder structure:

```text
<your_pack>/
  pack.mcmeta
  data/
    <namespace>/
      stages/
        *.json
      trigger_rules/
        *.json
      rules/
        *.json
      ascension_rewards/
        *.json
      ascension_offers/
        *.json
      mob_mutators/
        *.json
      mutation_pools/
        *.json
      rarities/
        *.json
      configured_effects/
        *.json
      effect_generation_pools/
        *.json
      loot_profiles/
        *.json
      invasion_profiles/
        *.json
      integration_profiles/
        *.json
      maps/                         # optional data maps
        entity_boss_flags/
          *.json
        entity_mutation_defaults/
          *.json
        item_metadata/
          *.json
        structure_loot_hints/
          *.json
```

Path rule:
- Use `data/<namespace>/<object_type>/...` directly.
- Do not add a duplicate namespace folder layer under `data/<namespace>/`.

---

## 4. ID and Reference Rules

### 4.1 Object Identity

- Every World Awakened object must include `id`.
- `id` should match the file path identity for clarity.
  - Example: `data/my_pack/stages/baseline.json` -> `my_pack:baseline`
- IDs must be unique per object type set.

### 4.2 Cross-Object References

Common reference fields:
- stage refs: `stage`, `stage_filters`, `required_stages`
- ascension reward refs: `reward`, `candidate_rewards`
- ascension offer refs: `offer`
- mutator refs: `mutators[]`
- pool refs: `mutator_pool_refs[]`
- loot refs: `reward_profile` or loot profile IDs
- integration refs: `mod_id`, integration condition flags

Reference rules:
- unresolved references are validation errors
- broken referencing object should be disabled
- unrelated valid objects should continue to load

### 4.3 Namespace Guidance

- Use your own namespace for pack content (`my_pack:*`)
- Refer to other packs/mod IDs only when intentionally integrating
- Avoid using `worldawakened:*` for user content unless instructed by upstream docs

---

## 4A. Generic Modded Boss and Mob Support

World Awakened is designed so many future boss and mob mods can be supported without dedicated compat code.

Pack authors can target modded entities through:
- direct entity IDs
- entity tags
- boss flag maps
- generic trigger, rule, mutator, loot, and invasion references

Use dedicated compat only when a mod exposes important systems that generic entity-based targeting cannot reach.

Examples:
- unlock a stage when `somebossmod:ancient_tyrant` dies
- exclude `othermod:void_beast` from mutation
- mark a modded entity as a boss through `maps/entity_boss_flags`
- gate invasion profiles and invasion-tag conditions using modded entity/context signals where relevant

---

## 5. Shared Patterns

### 5.1 `enabled` Convention

Most objects support:

```json
{
  "enabled": true
}
```

If `enabled` is false, object should load but remain inactive.

### 5.2 Condition Objects

All condition arrays use the shared canonical condition node:

```json
{
  "type": "worldawakened:stage_unlocked",
  "parameters": {
    "stage": "my_pack:nether_opened"
  },
  "enabled": true,
  "debug_label": "nether gate opened"
}
```

Canonical rules:
- use `type` + `parameters` for all leaf conditions
- unknown `type` is a validation error
- missing context evaluates `false` unless the condition entry explicitly documents another behavior
- condition semantics come from the shared catalog in `docs/SPECIFICATION.md` Section `3C`
- conditions must validate independently of owning object type (`rules`, `trigger_rules`, `mob_mutators`, `ascension_rewards`, etc.)
- condition scope legality is enforced by the shared scope model (`docs/SPECIFICATION.md` Section `3B`)

Logical wrappers are also condition nodes:

```json
{
  "type": "worldawakened:all_of",
  "parameters": {
    "conditions": [
      {
        "type": "worldawakened:stage_unlocked",
        "parameters": { "stage": "my_pack:nether_opened" }
      },
      {
        "type": "worldawakened:world_day_gte",
        "parameters": { "value": 20 }
      }
    ]
  }
}
```

```json
{
  "type": "worldawakened:not",
  "parameters": {
    "condition": {
      "type": "worldawakened:entity_is_boss",
      "parameters": {}
    }
  }
}
```

Validation notes:
- unsupported condition `type`
- invalid/missing `parameters` object
- illegal use outside allowed scopes
- invalid wrapper payload shape (`all_of`/`any_of`/`not`)

### 5.2A Optional World-Context Conditions

World-context conditions are optional shared conditions, not primary progression systems.

Design rules:
- optional and datapack-driven
- not primary progression systems
- intended for custom scaling and gating logic authored by pack makers
- if the runtime context cannot evaluate a world-context condition, it evaluates false

Supported optional world-context conditions:

`worldawakened:world_day_gte`

```json
{
  "type": "worldawakened:world_day_gte",
  "parameters": {
    "value": 20
  }
}
```

- true when world day is greater than or equal to `value`
- `value` should be a non-negative integer

`worldawakened:player_distance_from_spawn`

```json
{
  "type": "worldawakened:player_distance_from_spawn",
  "parameters": {
    "min": 128,
    "max": 1500
  }
}
```

- true when player distance from world spawn is within the configured inclusive range
- specify at least one of `min` or `max`
- if both are present, `min` should be less than or equal to `max`
- contexts without a resolvable player should evaluate this condition as false

### 5.3 Action Objects

All action arrays use the shared canonical action node:

```json
{
  "type": "worldawakened:unlock_stage",
  "parameters": {
    "stage": "my_pack:end_reached"
  },
  "enabled": true,
  "priority": 100,
  "debug_label": "unlock final stage"
}
```

```json
{
  "type": "worldawakened:apply_mutator_pool",
  "parameters": {
    "pool": "my_pack:overworld_night_t2"
  }
}
```

```json
{
  "type": "worldawakened:grant_ascension_offer",
  "parameters": {
    "offer": "my_pack:nether_ascension_1"
  }
}
```

Validation note:
- unknown action `type` is a validation error
- missing/invalid `parameters` object is a validation error
- action scope legality must match the shared scope model (`docs/SPECIFICATION.md` Section `3B`)
- action status semantics use the shared taxonomy (`implemented`, `planned`, `reserved`, `deprecated`)

### 5.3A Shared Scope and Status Contracts

Scope fields in object schemas must use shared canonical scope IDs:
- `world`
- `player`
- `entity`
- `spawn_event`
- `loot`
- `invasion`
- `event_context`

Status semantics in documentation/tooling/validation must use shared labels:
- `implemented` (allowed)
- `planned` (warning or error by validation mode)
- `reserved` (error)
- `deprecated` (warning with migration guidance when available)

### 5.4 Config and Mod Gates

Use explicit gates to keep packs portable:

```json
{
  "config_gate": "compat.apotheosis.enabled",
  "mod_conditions": [
    { "mod_id": "apotheosis", "required": true }
  ]
}
```

### 5.5 `schema_version`

All World Awakened datapack objects may optionally include:

```json
{
  "schema_version": 1
}
```

Rules:
- missing `schema_version` defaults to `1`
- unsupported or incompatible schema versions should fail validation for that object
- schema version errors should disable the object, not crash the mod

### 5.6 Selector Semantics

Selectors are used by rules, mutators, triggers, and other filters that target entities.

Supported positive selector types:
- explicit entity ID
- entity tag
- namespace wildcard
- mob category
- boss flag map
- default eligibility maps

Supported exclusion selector types:
- explicit entity ID blacklist
- entity tag blacklist

Matching precedence:
1. explicit entity ID
2. explicit entity tag
3. namespace wildcard
4. mob category
5. boss flag map
6. default eligibility maps

Combination rules:
- positive matches are ORed together
- exclusions are applied as AND-style rejections
- blacklist matches always win over positive matches

Interpretation pattern:

```text
(positive match by ID or tag or wildcard or category) AND NOT excluded
```

Example:

```text
eligible_entities:
- minecraft:zombie
- minecraft:skeleton

eligible_entity_tags:
- #minecraft:raiders

excluded_entities:
- minecraft:warden

excluded_entity_tags:
- #worldawakened:bosses
```

This means:

```text
(entity match OR tag match) AND NOT excluded
```

Selectors should compile into cached matchers during datapack reload.

---

### 5.7 Runtime Evaluation Expectations

Pack authors should assume World Awakened event handling follows a snapshot-based, single-pass model in v1.

Canonical candidate ordering:
1. enabled
2. config gate
3. integration gate
4. scope/context availability check
5. selector/entity/context match
6. shared condition evaluation
7. priority
8. cooldown
9. one-shot
10. chance
11. enqueue actions
12. bounded action queue execution
13. post-actions consumed/cooldown writes

Shared action execution guarantees:
- action queue execution is bounded
- recursion/re-entry protections prevent unbounded self-triggering
- idempotent actions must be safe when reevaluated
- non-idempotent actions require explicit repeat guards by design
- invalid actions disable owning objects (or branches) without taking down unrelated systems

Condition guarantees:
- missing required context evaluates `false` (fail-closed) unless the condition explicitly documents another behavior
- condition semantics are shared across object types; `rules` and `trigger_rules` do not redefine meaning per type

Component composition guarantees:
- component ordering is deterministic (authored order + priority semantics)
- duplicate/conflict behavior is explicit via shared composition metadata
- impossible component compositions fail validation before runtime
- canonical duplicate/conflict/order/budget/no-op resolution follows [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)

Performance guarantees:
- rule evaluation must inspect only the active scope bucket (`O(bucket_size)`)
- spawn events must not trigger full rule-set scans (`O(total_rules)`)
- hot-path rules/selectors/actions must run from reload-compiled structures
- canonical limits and guardrails follow [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)

Status-mode guarantees:
- `implemented`: allowed
- `planned`: warning or error based on active validation mode
- `reserved`: rejected
- `deprecated`: warning with migration note when available

Implications:
- chance rolls happen only after a candidate is fully eligible
- cooldown failures do not consume chance rolls
- one-shot consumed state blocks chance rolls
- in v1, stage unlocks from the current event affect later events, not the current pass
- in v1, ascension offers granted by the current event become pending after the pass resolves
- broken objects should disable only themselves or their dependent objects instead of breaking unrelated World Awakened content

---

### 5.8 Default Value Notation

In the object sections below:
- `required` means the field should be treated as a validation error if absent
- `absent` means the field may be omitted and no value is assumed beyond "not set"
- empty arrays or objects mean the field defaults to an empty value of that type

---

### 5.9 Difficulty Modifier Note (Config/Command Controlled)

Global difficulty modifier and optional challenge modifier settings are not authored as datapack objects in v1.

Authoring implications:
- datapacks should continue to define progression content, rules, mutators, loot profiles, and invasions as normal
- effective numeric intensity may be scaled by server config and commands
- these modifiers do not change datapack stage IDs, stage unlock state, or trigger eligibility
- pack authors should avoid encoding assumptions that depend on a single fixed scalar value

Operational model:
- operator/admin config controls baseline global difficulty modifier
- optional challenge modifier policies and scope are server-controlled
- World Awakened applies modifiers only to World Awakened-owned numeric difficulty outputs

Phase 6 authoring impact:
- assume scalar influence only on explicit WA-owned outputs (for example pressure, WA-owned intensity/chance paths wired to shared scalar service)
- do not assume scalar systems can unlock stages or alter trigger eligibility
- do not assume scalar systems can rewrite unrelated vanilla/modded systems
- in Phase 7 reward/loot evolution, do not assume global/challenge scalar influence on reward magnitude/chance/quality yet
- if your content depends on scalar-sensitive encounters, validate behavior under multiple global/challenge settings and scope policies

---

### 5.10 Performance Budget Guardrails

World Awakened enforces hot-path performance guardrails for rules and spawn mutation evaluation.

Recommended limits:
- `maximum_rules_per_bucket`: `500`
- `maximum_rules_evaluated_per_event`: `50`
- `maximum_actions_per_rule`: `10`
- `max_mutators_per_spawn`: `8`
- `max_components_per_mutator`: `10`
- `max_action_chain_depth`: `1` (single-pass)

Authoring implications:
- keep rule sets distributed by scope to avoid oversized hot buckets
- avoid giant action lists on one rule
- keep mutator definitions and component stacks bounded
- treat performance-limit diagnostics as balancing/architecture failures, not cosmetic warnings
- expect deterministic event-pass truncation at `maximum_rules_evaluated_per_event`
- expect oversized action lists to emit diagnostics (`WA_PERF_RULE_ACTION_COUNT_EXCEEDED`) and optionally disable affected objects by policy
- do not rely on hidden rerolls/retries to recover from budget truncation

Canonical contract:
- full semantics and diagnostics expectations are defined in [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)

---

## 6. Object Type: `stages`

Path:
- `data/<namespace>/stages/*.json`

Minimum required fields:
- `id`
- `display_name`

Recommended full shape:

```json
{
  "schema_version": 1,
  "id": "my_pack:baseline",
  "aliases": ["my_pack:old_baseline"],
  "display_name": { "translate": "stage.my_pack.baseline" },
  "short_name": "Base",
  "description": { "translate": "stage.my_pack.baseline.desc" },
  "icon": { "item": "minecraft:iron_sword" },
  "sort_index": 0,
  "visible_to_players": true,
  "enabled": true,
  "tags": ["progression:core", "tier:0"],
  "style": { "color": "green", "bold": false },
  "progression_group": "mainline",
  "unlock_policy": "cumulative",
  "default_unlocked": true
}
```

Field notes:
- `aliases`: optional advanced compatibility IDs for renamed stages. Each alias must be unique across all stages, must not duplicate a canonical stage ID, and must not repeat within the same stage. Aliases resolve to this stage's canonical `id` in saved progression and datapack stage references; they are not edited through the simplified World Phases UI.
- `display_name`: string or text component object
- `unlock_policy`: `cumulative | exclusive_group | replace_group`
- `default_unlocked`: enabled default stages are idempotently inserted into each selected progression bucket on access, with unlock source `default_unlocked`; use this for true baselines rather than expecting a separate trigger

Field defaults:
- `schema_version`: `1`
- `id`: required
- `display_name`: required
- `short_name`: absent
- `description`: absent
- `icon`: absent
- `sort_index`: `0`
- `visible_to_players`: `true`
- `journal_current` defaults to `true`. Set it to `false` for an optional challenge or integration milestone to keep it out of Latest Entry. The latest eligible active unlock wins, then highest `sort_index` and canonical ID. Visibility, unlock banners and gameplay are independent of this setting. You can also toggle **Show as current journal phase** in the phase editor.
- `enabled`: `true`
- `tags`: `[]`
- `style`: absent
- `progression_group`: absent
- `unlock_policy`: `cumulative`
- `default_unlocked`: `false`

---

## 7. Object Type: `trigger_rules`

Path:
- `data/<namespace>/trigger_rules/*.json`

Minimum required fields:
- `id`
- `trigger_type`
- `actions`

Example:

```json
{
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
    },
    {
      "type": "worldawakened:stage_locked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "actions": [
    {
      "type": "worldawakened:unlock_stage",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    },
    {
      "type": "worldawakened:send_warning_message",
      "parameters": {
        "message": { "translate": "worldawakened.stage.nether_opened" }
      }
    }
  ],
  "cooldown": { "seconds": 5 },
  "one_shot": true
}
```

Common `trigger_type` values:
- `worldawakened:player_enter_dimension`
- `worldawakened:advancement_completed`
- `worldawakened:entity_killed`
- `worldawakened:boss_killed`
- `worldawakened:item_crafted`
- `worldawakened:block_placed`
- `worldawakened:block_broken`
- `worldawakened:world_day_milestone`
- `worldawakened:manual_debug`
- `worldawakened:apotheosis_tier_threshold`

For an exact crafting output, use `trigger_type` of `worldawakened:item_crafted` with `source_scope` of `player` and this condition.

```json
{ "type": "worldawakened:item_crafted", "parameters": { "item": "minecraft:compass" } }
```

For a block, use the matching `block_placed` or `block_broken` event and condition with `{"block":"minecraft:beacon"}`. Omit the target condition to accept the entire event type. Exact IDs distinguish namespaces. For one recipe among several producing the same item, gate on a hidden `minecraft:recipe_crafted` advancement with `recipe_id`. For automated machine output, a hidden `minecraft:inventory_changed` advancement records acquisition. World Awakened observes the completing grant even when the advancement has no display.

Common trigger `actions[].type` values currently implemented:
- `worldawakened:unlock_stage`
- `worldawakened:lock_stage`
- `worldawakened:emit_named_event`
- `worldawakened:increment_counter`
- `worldawakened:record_unlock_condition` (native-editor bridge; prefer the World Phases editor rather than hand-authoring opaque tokens)
- `worldawakened:send_warning_message`
- `worldawakened:grant_ascension_offer`

Shared contract notes:
- `conditions[]` must use shared canonical condition nodes (`type`, `parameters`, optional `enabled`, optional `debug_label`)
- `actions[]` must use shared canonical action nodes (`type`, `parameters`, optional `enabled`, optional `priority`, optional `debug_label`)
- `source_scope` uses shared scope semantics; `trigger_rules` currently support the v1 subset `world | player`

Manual debug flow:
- use `trigger_type = worldawakened:manual_debug`
- execute with `/wa trigger fire <trigger_rule_id>`

Note:
- `world_day_milestone` is a bounded generic evaluation event, not a hardcoded day threshold; author `worldawakened:world_day_gte` plus `one_shot` to define the actual milestone
- Use `source_scope: "player"`, `one_shot: true` and an explicit `advancement_completed` condition for a recoverable milestone. Completion is immediate. Login and FTB party changes also check the player's completed advancements against unconsumed triggers for the current owner. Editor milestone groups can recover individual conditions.
- Recovery excludes ordinary repeatable triggers, world triggers and generic event rules, even if they share an advancement ID.
- other world-context checks like player distance from spawn remain conditions evaluated by an appropriate surrounding event/rule context

Field defaults:
- `schema_version`: `1`
- `id`: required
- `enabled`: `true`
- `priority`: `0`
- `trigger_type`: required
- `source_scope`: `world`
- `conditions`: `[]`
- `actions`: required
- `cooldown`: absent
- `one_shot`: `false`

---

## 8. Object Type: `rules`

Path:
- `data/<namespace>/rules/*.json`

Minimum required fields:
- `id`
- `conditions`
- `actions`

Example:

```json
{
  "id": "my_pack:night_pressure_stage2",
  "enabled": true,
  "priority": 50,
  "execution_scope": "spawn_event",
  "conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    },
    {
      "type": "worldawakened:moon_phase",
      "parameters": {
        "phases": ["full_moon", "waning_gibbous"]
      }
    },
    {
      "type": "worldawakened:random_chance",
      "parameters": {
        "chance": 0.35
      }
    }
  ],
  "actions": [
    {
      "type": "worldawakened:apply_mutator_pool",
      "parameters": {
        "pool": "my_pack:overworld_night_t2"
      }
    },
    {
      "type": "worldawakened:set_world_scalar",
      "parameters": {
        "key": "spawn_pressure",
        "op": "multiply",
        "value": 1.15
      }
    }
  ],
  "weight": 1.0,
  "chance": 1.0,
  "cooldown": { "seconds": 30 },
  "tags": ["spawning", "night"]
}
```

Field defaults:
- `schema_version`: `1`
- `id`: required
- `enabled`: `true`
- `priority`: `0`
- `conditions`: required
- `actions`: required
- `weight`: `1.0`
- `chance`: `1.0`
- `cooldown`: absent
- `execution_scope`: `world`
- `tags`: `[]`

Shared contract notes:
- rule condition/action meaning comes from shared catalogs; do not redefine semantics per file
- each condition/action must be legal for the selected `execution_scope`
- status taxonomy is shared across runtime, docs, validation output, and web tooling

---

## 9. Object Type: `mob_mutators`

Path:
- `data/<namespace>/mob_mutators/*.json`

Minimum required fields:
- `id`
- `display_name`
- `components`
- `weight`

Example:

```json
{
  "id": "my_pack:berserker_t1",
  "display_name": { "translate": "mutator.my_pack.berserker_t1" },
  "enabled": true,
  "rarity": "uncommon",
  "weight": 10,
  "stacking_group": "offense",
  "exclusive_with": ["my_pack:juggernaut_t1"],
  "max_stack_count": 1,
  "eligible_entities": [
    "minecraft:zombie",
    "minecraft:husk",
    "minecraft:drowned"
  ],
  "eligible_entity_tags": ["minecraft:skeletons"],
  "excluded_entities": ["minecraft:wither"],
  "excluded_entity_tags": ["c:bosses"],
  "required_conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:baseline"
      }
    }
  ],
  "components": [
    {
      "type": "worldawakened:max_health_multiplier",
      "power_contribution": 3,
      "priority": 100,
      "parameters": { "multiplier": 1.3 },
      "conditions": [],
      "conflicts_with": []
    },
    {
      "type": "worldawakened:attack_damage_multiplier",
      "power_contribution": 2,
      "parameters": { "multiplier": 1.25 }
    },
    {
      "type": "worldawakened:movement_speed_bonus",
      "power_contribution": 1,
      "parameters": { "amount": 0.1 }
    }
  ],
  "reward_modifier": {
    "loot_bonus_chance": 0.08,
    "xp_multiplier": 1.2
  },
  "visuals": {
    "nameplate_style": "aggressive",
    "glow": false
  },
  "sounds": {
    "spawn": "minecraft:entity.zombie.ambient"
  },
  "applies_to_bosses": false,
  "applies_to_invaders": true
}
```

Authoring model:
- the mutator object ID (for example `my_pack:berserker_t1`) is the authored mutation definition identity
- `components[]` defines the behavior composition
- each component's non-negative `power_contribution` is the sole input to the mutator's total power; enabled contributions add, disabled components contribute nothing, and `0` is valid for presentation-only effects
- Java defines what each component type does
- optional example/default packs distributed with World Awakened use the same component model as user packs
- addon mods may register additional mutation component types in future extension APIs; unknown types fail validation when unavailable
- shared composition semantics apply (`conflicts_with`, `stacking_group`, `duplicate_policy`, `max_instances`, `composition_priority`, companion requirements)
- incompatible component compositions fail validation; runtime does not silently improvise stacking behavior
- mutator components that require entity capabilities/hooks/runtime surfaces unavailable in the current modpack fail closed branch-only with diagnostics; they must not rewrite foreign entity state as fallback
- `worldawakened:equip_item` may replace one vanilla equipment slot on the spawned mob; unsupported slot/item cases fail closed at the component level and do not invalidate unrelated components on the same mutator
- `worldawakened:equip_item` uses `parameters.item` (required), optional `parameters.slot` (`auto` by default), optional `parameters.drop_chance`, and optional `parameters.enchantments[]` entries of shape `{ "id": "<enchantment_id>", "level": <int> }`
- when `worldawakened:equip_item` omits `slot` or uses `auto`, runtime resolves the target slot from the item's vanilla equipable metadata and otherwise falls back to `mainhand`
- `worldawakened:on_hit_effect` uses a registered `effect`, optional `duration_ticks` (`100` default, maximum `12000`), optional `amplifier` (`0` default, maximum `255`), and optional `chance` (`1` default, range `0..1`)
- `worldawakened:life_steal.amount` is an actual post-mitigation health-damage healing ratio in `(0,1]`, capped by the target's health before the hit so overkill cannot inflate healing; selected contributions add and clamp to `1`
- `worldawakened:death_explosion.amount` is explosion power in `(0,8]`; the strongest selected contribution wins, block damage is disabled, and synchronous explosion chains are suppressed
- these live combat components are compiled into bounded persistent mob state during spawn application; hit/death event paths do not parse datapack JSON
- after successful mutation application, resolvable mutator `display_name` components are composed with the vanilla entity name and shown above the mob; mobs that already have a custom name keep it unchanged
- compat-sensitive components should document required optional runtime surfaces (for example extra slot systems, custom combat hooks, boss-runtime metadata, custom attributes, or visual channels) so operators can gate content per modpack
- missing mutator definitions referenced by persisted provenance remain inspectable and non-fatal; World Awakened does not auto-substitute another definition
- use `/wa mob inspect` during testing to verify resolved mutator branches, failed-closed component branches, active visual state (`glow_style` and particle emitters) when present, and missing-definition provenance state

Every built-in mutation component has a runtime handler. See the [component reference](COMPONENT_REFERENCE.md) for accepted settings. Include `summon_cooldown` and `summon_cap` only alongside `reinforcement_summon` in the same named mutation. Choose exactly one `entity` or `entity_tag`. A tag selects a mob type when the mutation is applied. If that type cannot spawn at the destination the attempt fails safely.

Example mutation component type IDs currently registered by core:
- `worldawakened:max_health_bonus`
- `worldawakened:max_health_multiplier`
- `worldawakened:attack_damage_bonus`
- `worldawakened:attack_damage_multiplier`
- `worldawakened:armor_bonus`
- `worldawakened:armor_multiplier`
- `worldawakened:movement_speed_multiplier`
- `worldawakened:equip_item`
- `worldawakened:glow_style`
- `worldawakened:effect_particles`
- `worldawakened:ambient_particles`
- `worldawakened:reinforcement_summon`
- `worldawakened:summon_cooldown`
- `worldawakened:summon_cap`
- `worldawakened:fire_package`
- `worldawakened:frost_package`
- `worldawakened:lightning_package`
- `worldawakened:poison_package`

Example `equip_item` component:

```json
{
  "type": "worldawakened:equip_item",
  "parameters": {
    "item": "minecraft:iron_sword",
    "slot": "auto",
    "drop_chance": 0.15,
    "enchantments": [
      { "id": "minecraft:sharpness", "level": 2 }
    ]
  }
}
```

Example `glow_style` component using a silhouette outline mutation visual:

```json
{
  "type": "worldawakened:glow_style",
  "parameters": {
    "color": "#66ff66",
    "brightness": 0.9,
    "see_through_walls": false,
    "pulse": false
  }
}
```

Example `effect_particles` component using a vanilla mob-effect visual:

```json
{
  "type": "worldawakened:effect_particles",
  "parameters": {
    "effect_type": "minecraft:strength",
    "color": "#66ff66",
    "count": 3,
    "interval_ticks": 10
  }
}
```

Example `ambient_particles` component using a direct simple particle type:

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

Field defaults:
- `schema_version`: `1`
- `id`: required
- `display_name`: required
- `enabled`: `true`
- `components`: required (must resolve to at least one valid enabled component)
- `rarity`: `common`
- `weight`: required
- `stacking_group`: absent
- `exclusive_with`: `[]`
- `max_stack_count`: `1`
- `eligible_entities`: `[]`
- `eligible_entity_tags`: `[]`
- `excluded_entities`: `[]`
- `excluded_entity_tags`: `[]`
- `required_conditions`: `[]`
- `reward_modifier`: `{}`
- `visuals`: `{}`
- `sounds`: `{}`
- `applies_to_bosses`: `false`
- `applies_to_invaders`: `false`

---

## 10. Object Type: `mutation_pools`

Path:
- `data/<namespace>/mutation_pools/*.json`

Minimum required fields:
- `id`
- `mutators`

Example:

```json
{
  "id": "my_pack:overworld_night_t2",
  "enabled": true,
  "weight": 20,
  "mutation_chance": 0.35,
  "additional_mutation_chance": 0.10,
  "max_mutators_per_entity": 2,
  "combination_mode": "curated",
  "rare_combinations": [
    {
      "id": "my_pack:overworld_night_berserker_shielded",
      "weight": 1,
      "mutators": ["my_pack:berserker_t1", "my_pack:shielded_t1"],
      "eligible_entities": ["minecraft:zombie"]
    }
  ],
  "conditions": [
    {
      "type": "worldawakened:current_dimension",
      "parameters": {
        "dimension": "minecraft:overworld"
      }
    },
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "stage_filters": {
    "all_of": ["my_pack:baseline", "my_pack:nether_opened"]
  },
  "apotheosis_tier_filters": {
    "min": 2
  },
  "eligible_dimensions": ["minecraft:overworld"],
  "eligible_biomes": ["minecraft:plains", "minecraft:forest"],
  "eligible_entities": ["minecraft:zombie", "minecraft:skeleton"],
  "allow_from_spawner": false,
  "allow_from_trial_spawner": false,
  "mutators": [
    { "id": "my_pack:berserker_t1", "weight": 10 },
    { "id": "my_pack:shielded_t1", "weight": 6 }
  ]
}
```

Field defaults:
- `schema_version`: `1`
- `id`: required
- `enabled`: `true`
- `weight`: `1`
- `mutation_chance`: required, `0.0..1.0`
- `additional_mutation_chance`: required, `0.0..1.0`
- `max_mutators_per_entity`: required, minimum `1`
- `combination_mode`: `any_compatible`
- `rare_combinations`: `[]`
- `conditions`: `[]`
- `stage_filters`: absent
- `apotheosis_tier_filters`: absent
- `eligible_dimensions`: `[]`
- `eligible_biomes`: `[]`
- `eligible_entities`: `[]`
- `allow_from_spawner`: `false`
- `allow_from_trial_spawner`: `false`
- `mutators`: required
- `effect_generation_pool`: absent

Runtime notes:
- spawner and trial spawner mobs are excluded by default; opt in per pool with `allow_from_spawner` and `allow_from_trial_spawner`
- `mutation_chance` is evaluated after pool selection:
  - `1.0`: always proceed (roll skipped)
  - `0.0`: always stop with `chance_failed`
  - it is rolled once, never once per candidate mutator
- after a first mutation succeeds, `additional_mutation_chance` is rolled once per further slot until it fails or a cap/compatibility boundary is reached
- the theoretical chance of exactly two mutations with initial `0.11`, additional `0.02`, and maximum `2` is `0.11 * 0.02 = 0.0022` (0.22%); exactly one is `0.11 * 0.98 = 10.78%`
- `any_compatible` draws additional distinct compatible mutators from the ordinary weighted list
- `curated` selects eligible `rare_combinations` as complete weighted units; each combination needs a stable ID, positive weight, at least two distinct parent-pool mutators, and no more members than the pool maximum
- an empty combination `eligible_entities` list inherits the parent; a non-empty list narrows it and cannot introduce entities outside the parent
- actual observed counts may be lower than the theoretical distribution because entity eligibility, mutator eligibility, compatibility, and safety budgets can stop selection
- `apotheosis_tier_filters` are evaluated against the active compat tier provider when enabled; missing provider/context fails closed for the affected pool
  - `0.0 < x < 1.0`: one deterministic roll per selected-pool spawn evaluation
- in `per_player` progression mode, spawn-time mutator evaluation attributes the spawn to the nearest nearby non-spectator player; if no player can be attributed, the mutator pass fails closed for that spawn

### Shared rarity and generated effects

`rarities` define the labels assigned to a completed combination, rather than to an
individual component. A rarity has a stable ID, display name, and inclusive
`minimum_power`. The enabled tier with the highest threshold at or below the
combination's total power wins. Duplicate thresholds are rejected deterministically.

```json
{
  "id": "my_pack:rare",
  "enabled": true,
  "display_name": "Rare",
  "minimum_power": 5,
  "appearance": {
    "name_color": "#5555ff",
    "glow_style": { "color": "#5555ff", "brightness": 0.55 }
  }
}
```

`appearance` is optional and applies only to generated mutations. It accepts `name_color`,
an optional visible `label`, and existing `glow_style`, `effect_particles`, or
`ambient_particles` parameter objects. Curated mutators keep their authored visuals.
Visual component types cannot be configured as independently rolled generated effects.

`configured_effects` are reusable instances of a registered, live component type.
`power`, `selection_weight`, and `parameters` intentionally mean different things:
power classifies the completed result, selection weight controls only how frequently
the instance is chosen, and parameters control the component's actual runtime value.

```json
{
  "id": "my_pack:quick_stride",
  "scope": "mob_mutation",
  "effect_type": "worldawakened:movement_speed_multiplier",
  "parameters": { "multiplier": 1.08 },
  "power": 3,
  "name_descriptor": "Swift",
  "description": "A permanent stride enhancement.",
  "selection_weight": 8,
  "allow_repeat": false
}
```

`effect_generation_pools` choose configured effects for `generated` or `mixed`
sources. A `mixed` pool first chooses its curated/generated source with the explicit
source weights; those weights do not affect selection between individual effects.
Reference the pool from a mutation pool's `effect_generation_pool` field, or from
an Ascension offer whose pool has `scope: "ascension"`.

An empty `configured_effects` list is valid. It represents an intentionally empty
generated source: a generated selection simply produces no result and never
invents fallback effects. This lets an operator prepare a pool before adding its
reusable effects.

The native Generated Effects selector creates the same `configured_effects`
objects shown above. Its **Selection Weight** edits `selection_weight` on the
reusable effect itself, so one configured effect has one authoritative selection
weight wherever it is referenced. The selector does not add a UI-only weight
field or alter resolved entities already in the world.

```json
{
  "id": "my_pack:early_generated_mutations",
  "scope": "mob_mutation",
  "mode": "mixed",
  "configured_effects": ["my_pack:quick_stride"],
  "curated_source_weight": 3,
  "generated_source_weight": 1,
  "combination_sizes": [{ "size": 1, "weight": 8 }, { "size": 2, "weight": 2 }]
}
```

Only component types with a safe server-side runtime handler can enter a generated
pool. `name_descriptor` is optional, must be concise (at most 32 characters), and is independent of power, weight, and parameters; blank/missing descriptors simply do not contribute a generated name. `description` is optional author-written explanatory or flavour text (at most 256 characters), independent of gameplay, power, and selection. For `scope: "ascension"`, resolved descriptors form the generated choice name; no derived effect summary is stored. Unsupported registered schemas are rejected during reload instead of being
silently offered. Generated mob results retain the full resolved component type,
parameters, source effect ID, total power, resolved rarity, final generated name, and selected descriptors in entity provenance.
The live mob executes its persistent spawn-time component state, never a later
re-lookup of an edited datapack definition. Generated Ascension choices likewise
save their full resolved reward components in the per-player offer instance before a
player sees them; a later reload or edit cannot change a pending or chosen reward.

---

## 11. Object Type: `loot_profiles`

Path:
- `data/<namespace>/loot_profiles/*.json`

Minimum required fields:
- `id`
- `target_loot_tables`
- `replace_mode`
- `entries`

Example:

```json
{
  "id": "my_pack:nether_chest_upgrade",
  "enabled": true,
  "target_loot_tables": [
    "minecraft:chests/nether_bridge",
    "minecraft:chests/bastion_treasure"
  ],
  "conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "stage_filters": {
    "any_of": ["my_pack:nether_opened", "my_pack:end_reached"]
  },
  "mutation_rarity_filters": {
    "minimum_rarity": "my_pack:rare",
    "none_of": ["my_pack:cursed"]
  },
  "apotheosis_tier_filters": {
    "min": 1
  },
  "replace_mode": "add_bonus_pool",
  "entries": [
    {
      "type": "item",
      "item": "minecraft:golden_apple",
      "weight": 6,
      "min": 1,
      "max": 2
    },
    {
      "type": "item",
      "item": "minecraft:blaze_rod",
      "weight": 10,
      "min": 2,
      "max": 5
    }
  ],
  "weight_multiplier": 1.1,
  "quality_scalar": 1.0,
  "config_gate": "loot.enable_loot_evolution",
  "mod_conditions": []
}
```

Allowed `replace_mode` values:
- `inject`
- `replace_entries`
- `remove_entries`
- `add_bonus_pool`

Compatibility note:
- when Apotheosis compat is active and a target loot table is Apotheosis-sensitive, use additive modes (`inject`, `add_bonus_pool`)
- destructive modes (`replace_entries`, `remove_entries`) are restricted on Apotheosis-sensitive targets and may be blocked, downgraded, or disabled by validation policy
- optional example/default loot profiles may be distributed by World Awakened as datapack-authored presets; user-authored profiles are first-class and not secondary to shipped example-pack names
- default Phase 7 behavior is additive/inject-first; destructive replacement/removal requires explicit policy enablement

Field defaults:
- `schema_version`: `1`
- `id`: required
- `enabled`: `true`
- `target_loot_tables`: required
- `conditions`: `[]`
- `apotheosis_tier_filters`: absent
- `stage_filters`: absent
- `replace_mode`: `inject`
- `entries`: required
- `weight_multiplier`: `1.0`
- `quality_scalar`: `1.0`
- `config_gate`: absent
- `mod_conditions`: `[]`

---

## 11A. Apotheosis Loot Compatibility for `loot_profiles`

When Apotheosis integration is active, treat Apotheosis world-tier loot behavior as authoritative on Apotheosis-sensitive targets.

Pack-author guidance:
- compose with Apotheosis, do not override it
- prefer `inject` and `add_bonus_pool`
- avoid `replace_entries` and `remove_entries` on Apotheosis-sensitive targets
- if you need tier-aware rewards, scale only World Awakened-owned injected entries with tier filters or compatible scalar inputs

Apotheosis-sensitive targets include:
- targets known to be modified by Apotheosis world-tier loot logic
- targets containing Apotheosis tier-gated outcomes
- targets identified through compat metadata, including integration profile `loot_targets` for Apotheosis when used for sensitive-target marking

If an unsafe mode is used on an Apotheosis-sensitive target:
- validation should emit structured warnings or errors
- the profile operation should be blocked, downgraded to additive behavior, or disabled according to validation policy
- World Awakened should never silently erase Apotheosis tier-gated loot behavior
- server policy may be configured through `compat.apotheosis.loot_unsafe_mode_policy`
- supported policy values:
  - `block` (default): reject unsafe destructive branch
  - `downgrade_additive`: downgrade unsafe destructive branch to additive inject semantics
  - `disable_profile_branch`: disable the unsafe branch while leaving other eligible profiles intact

Recommended diagnostics:
- `WA_APOTHEOSIS_LOOT_OVERRIDE_BLOCKED`
- `WA_APOTHEOSIS_LOOT_MODE_UNSAFE`
- `WA_APOTHEOSIS_LOOT_TARGET_SENSITIVE`

Preferred fallback order:
1. block unsafe operation and log it
2. preserve Apotheosis behavior unchanged
3. apply only safe additive World Awakened rewards when possible
4. otherwise disable the offending profile branch

---

## 11B. Phase 7 Reward Evolution Constraints (Authoring Contract)

Authoring for Phase 7 reward evolution must follow these boundary rules:

- reward systems are downstream of explicit World Awakened reward-capable events (`worldawakened:entity_killed`, `worldawakened:invasion_completed`, and future explicitly documented WA-owned reward events)
- reward-capable systems must not directly apply final rewards from subsystem-local paths; they contribute reward intent/eligibility for canonical resolution
- reward profiles must not be treated as a progression engine; they must not unlock stages, alter trigger eligibility, or mutate rule execution identity
- keep default behavior additive (`inject`, `add_bonus_pool`) unless destructive policy is explicitly enabled by server/operator configuration
- reward payload intent should remain WA-owned (`bonus drops`, `bonus xp`, explicit reward-table outcomes, or other WA-defined reward payloads)
- do not author content that requires mutating unrelated vanilla or third-party reward systems to function
- during Phase 7, do not assume global/challenge scalar influence on reward outputs
- author profile ordering/weight assumptions for deterministic resolution under identical snapshots
- assume one canonical reward resolver pass per event (`build context -> gather contributors -> resolve final rewards -> apply once -> trace`)
- do not assume the same profile/contributor can apply twice in one event pass unless it is explicitly marked repeatable by the active reward contributor/profile contract
- expect debug surfaces to report source event, matched profile, rejected profiles with reason, and final applied reward outcomes

---

## 11C. Phase 7 Loot Profile Activation and Context Contract

Loot profiles are conditional reward definitions authored in datapacks.
They define:
- what can be injected/granted
- how likely it is (weights/chance)
- when it applies (conditions)

Activation rule:
- loot profiles are never manually assigned to entities, mutation pools, mutators, structures, invasion profiles, or invasions
- loot profiles activate only when their conditions match the current canonical loot context
- loot profile evaluation operates exclusively against canonical loot context fields; direct attachment-based reward lookup models are not supported

Canonical loot context fields (minimum):
- `loot_context_type`
- `target_type`
- `target_id`
- `loot_table_id` (when relevant)
- `entity_type` (when relevant)
- `entity_is_mutated`
- `mutation_tags`
- `player` (nullable when no player is attributable)
- `dimension`
- stage context
- invasion context (active or inactive)
- compat state
- scalar inputs explicitly allowed for this phase (`scalar_inputs`; Phase 7 excludes difficulty/challenge scalar influence)

Fail-closed contract:
- missing required canonical loot-context fields fail closed (`false`) for affected profile branches
- no partial-evaluation fallback is allowed when required context is missing

Supported v1 loot contexts:
- entity kill
- container/structure loot tables
- invasion rewards
- stage unlock rewards

Mutated mob reward architecture:
- mutated mob bonus drops are triggered by mutated-mob provenance
- final reward resolution still goes through the shared loot profile pipeline
- do not build a second separate mutated-mob reward engine

Useful condition patterns:

```json
{
  "type": "worldawakened:loot_table",
  "parameters": {
    "id": "minecraft:chests/simple_dungeon"
  }
}
```

`mutation_rarity_filters` is eligibility-only. It never changes the profile's own item chance, item weights, or quantities. Exact keys are `rarity`, `rarities`, `any_of`, and `one_of`; `none_of`/`excluded` reject exact tiers. `minimum_rarity` (also accepted as `min_rarity`) compares configured rarity thresholds, so it accepts the named rarity and every enabled tier with an equal or higher threshold. See [RARITY_AND_GENERATION.md](RARITY_AND_GENERATION.md) for the full contract.

```json
{
  "type": "worldawakened:entity_is_mutated",
  "parameters": {}
}
```

```json
{
  "type": "worldawakened:invasion_active",
  "parameters": {}
}
```

```json
{
  "type": "worldawakened:invasion_active",
  "parameters": {
    "profile_id": "worldawakened:undead_siege"
  }
}
```

```json
{
  "type": "worldawakened:invasion_tag",
  "parameters": {
    "tag": "undead"
  }
}
```

Invasion condition behavior contract:
- `invasion_active` with empty `parameters` returns `true` only when any invasion is active
- `invasion_active` with `profile_id` returns `true` only when active invasion profile matches
- `invasion_tag` returns `true` only when active invasion profile contains the tag
- all invasion-dependent conditions fail closed (`false`) when invasion state/context is unavailable

Reward entry model guidance:
- `item`
- `weight`
- optional count range (`min`, `max`)
- optional rarity tags (`rarity_tags` or equivalent profile-entry metadata path when exposed)

### Native Mob and Chest Loot profiles

Native authored profiles must declare `profile_type` as `mob` or `chest`.

- A `mob` profile uses `authoring.target_entities` for precise entity eligibility. This is
  checked in addition to any loot-table context so entities sharing a vanilla loot table do not
  accidentally share a profile. It may also define `authoring.item_chance` and an optional
  `authoring.bonus_xp` object.
- A `chest` profile uses `target_loot_tables`; it is evaluated only through a supported
  container-loot generation context. It injects additively and does not replay when a container
  is reopened.
- `item_chance` is independent of weighted entry selection. `0.25` means a 25% chance that one
  weighted entry is selected; an entry's weight is its relative share only after that roll passes.
- `bonus_xp` is mob-only and is independent of item drops. It supports `mode: extra | multiplier`,
  `min`, `max`, `multiplier`, and `chance`. Extra XP is added after vanilla XP is calculated;
  multiplier scales the vanilla result. Values are bounded and zero chance means no bonus.
- `authoring.eligible_dimensions` is an optional any-of dimension list. An empty list means all
  dimensions. Native editor World Phase selection writes `stage_filters.required_any`, so it also
  means any selected **currently active** phase rather than an ordering range or historical
  unlock. Cumulative groups retain their unlock history, but Loot sees only that group's current
  phase; independent progression groups can each contribute one active phase. An empty
  `stage_filters` field (or no field) is genuinely unrestricted.
- The compact selector only edits its native `required_any` form. More advanced/legacy stage
  filters remain preserved and visibly marked as custom instead of being displayed as `Any` or
  overwritten on an unrelated profile save.

Example:

```json
{
  "schema_version": 1,
  "id": "example:mutated_zombie_bonus",
  "profile_type": "mob",
  "authoring": {
    "display_name": "Mutated Zombie Bonus",
    "target_entities": ["minecraft:zombie"],
    "item_chance": 0.25,
    "bonus_xp": {"mode": "extra", "min": 2, "max": 5, "chance": 0.25}
  },
  "conditions": [{"type": "worldawakened:entity_is_mutated", "parameters": {}}],
  "entries": [{"type": "item", "item": "minecraft:iron_nugget", "weight": 3, "min": 1, "max": 2}]
}
```

Resolver behavior (author-facing):
1. gameplay event triggers loot evaluation
2. engine builds canonical loot context
3. all eligible compiled loot profiles are evaluated
4. matching profiles contribute entries
5. resolver combines matching entries deterministically
6. final result is injected/granted once

Safety rules:
- multiple loot profiles may match
- duplicate profile/contributor application is blocked unless explicitly marked repeatable
- matching fails closed when required context is missing
- invalid profile references or bad condition parameters disable only the broken object/branch

Authoring guidance:
- use `worldawakened:loot_table` for structure/chest rewards
- use `worldawakened:entity_is_mutated` for mutated mob bonus drops
- use `worldawakened:invasion_active` or `worldawakened:invasion_tag` for invasion reward themes
- prefer reusable condition-driven profiles over one-off direct attachments

---

## 12. Object Type: `invasion_profiles`

Path:
- `data/<namespace>/invasion_profiles/*.json`

Minimum required fields:
- `id`
- `display_name`
- `trigger_mode`
- `duration_seconds`
- `pressure_modifier`

Preferred v1 fields:
- `id`
- `display_name`
- `enabled`
- `trigger_mode`
- `conditions`
- `stage_filters`
- `dimensions`
- `biome_filters`
- `min_players`
- `cooldown_seconds`
- `warning_seconds`
- `duration_seconds`
- `pressure_modifier`
- `reward_profile`
- `tags`

Example:

```json
{
  "id": "worldawakened:undead_siege",
  "display_name": "Undead Siege",
  "enabled": true,
  "trigger_mode": "random_periodic",
  "conditions": [],
  "stage_filters": {},
  "dimensions": ["minecraft:overworld"],
  "biome_filters": [],
  "min_players": 1,
  "cooldown_seconds": 3600,
  "warning_seconds": 20,
  "duration_seconds": 600,
  "pressure_modifier": 1.6,
  "reward_profile": "worldawakened:undead_siege_rewards",
  "tags": ["undead", "night", "cursed"]
}
```

Allowed `trigger_mode` values:
- `random_periodic`
- `stage_unlock_reaction`
- `boss_retaliation`
- `structure_proximity`
- `command_forced`
- `time_based`
- `apotheosis_tier_threshold`

Authoring note:
- optional example/default invasion profiles may be distributed by World Awakened as datapack-authored presets
- user-authored invasion profiles are first-class definitions and should not rely on code-level preset names
- invasion profiles are pressure-event definitions, not spawn plans
- Phase 8 v1 invasions do not support WA-owned wave spawning
- `random_periodic` profiles are evaluated in an allowed loaded dimension that currently contains a player; a dimension-restricted profile cannot schedule from an empty dimension
- `{"type":"worldawakened:time_of_day_range","parameters":{"min":13000,"max":23000}}` limits starts to inclusive Overworld clock ticks. Supply one or both integer bounds from 0 to 23999. A lower maximum wraps through dawn.
- One player must satisfy the entire phase filter in an occupied dimension. A warning displays the name and remaining time. The optional translation `invasion.<namespace>.<path>.description` supplies a short HUD explanation. Replace path slashes with dots. Event-only pools and tags stay off during the warning.
- omit significant `reward_profile` completion rewards unless a separate bounded participation check makes timeout completion meaningful

Deferred from Phase 8 v1:
- `wave_count`
- `wave_interval`
- `spawn_budget`
- `spawn_composition`
- `elite_chance`
- `boss_wave`
- `max_active_entities`
- other WA-owned wave orchestration fields

Field defaults:
- `schema_version`: `1`
- `id`: required
- `aliases`: `[]`
- `display_name`: required
- `enabled`: `true`
- `trigger_mode`: required
- `conditions`: `[]`
- `stage_filters`: absent
- `mutation_rarity_filters`: absent
- `dimensions`: `[]`
- `biome_filters`: `[]`
- `min_players`: `1`
- `cooldown_seconds`: inherit global invasion cooldown if omitted
- `warning_seconds`: inherit global warning setting if omitted
- `duration_seconds`: required
- `pressure_modifier`: `1.0`
- `reward_profile`: absent
- `tags`: `[]`

Invasion runtime context (active event minimum):
- `invasion_active`
- `invasion_profile_id`
- `invasion_tags`
- `invasion_display_name`
- `invasion_start_time`
- `invasion_remaining_duration`
- `warning_active`
- `pressure_modifier`

Mutation pool interaction:
- normal mutation pools may remain eligible during invasion
- invasion-gated pools may become eligible when invasion conditions match
- profile-specific pools may become eligible only for matching `profile_id`
- tag-based pools may become eligible for matching invasion tags

Balance guardrail:
- invasion-gated eligibility and pressure amplification are separate concerns
- do not assume invasion-only pools automatically get extra scalar multiplication

---

## 13. Object Type: `integration_profiles`

Path:
- `data/<namespace>/integration_profiles/*.json`

Minimum required fields:
- `mod_id`
- `config_key`

Example (Apotheosis):

```json
{
  "mod_id": "apotheosis",
  "display_name": "Apotheosis",
  "enabled_by_default": true,
  "config_key": "compat.apotheosis.enabled",
  "stage_hooks": [
    {
      "type": "worldawakened:tier_threshold_unlock",
      "parameters": {
        "tier": 2,
        "unlock_stage": "my_pack:apoth_tier_2"
      }
    }
  ],
  "trigger_hooks": [
    "worldawakened:apotheosis_tier_threshold"
  ],
  "entity_tags": ["c:bosses"],
  "loot_targets": [
    "minecraft:chests/end_city_treasure"
  ],
  "special_conditions": [
    {
      "type": "worldawakened:apotheosis_world_tier_compare",
      "parameters": {
        "op": ">=",
        "value": 2
      }
    }
  ],
  "notes": "Enable tier-based scaling and stage unlocks."
}
```

Activation still requires runtime conditions:
- mod loaded
- config enabled
- profile enabled

Simple/default Apotheosis authoring path:
- use `stage_hooks` with `worldawakened:tier_threshold_unlock` when you want "Apotheosis tier reached -> unlock WA stage"
- `parameters.tier` is a minimum threshold (`>=`)
- `parameters.unlock_stage` is the WA stage to unlock
- these hooks are evaluated only when `compat.apotheosis.mode` is `derived_stage` or `hybrid`
- runtime checks happen on player login/respawn and on a bounded server-side periodic reconcile pass so external Apotheosis tier changes are picked up without manual WA commands

Advanced Apotheosis authoring path:
- keep using direct tier-aware conditions and filters (`worldawakened:apotheosis_world_tier_compare`, offer/pool/profile tier filters) when you want explicit per-system control instead of stage-derived progression

Design guidance:
- do not create an integration profile just to reference a modded mob or boss by entity ID
- use integration profiles when you need mod-level toggles, custom hooks, special APIs, or non-standard progression data
- for invasion-adjacent integration tiers, influence only:
  - mutation pressure
  - mutation pool eligibility/scalar gates
  - reward scaling
- do not author integration behavior that assumes WA-owned invasion waves, spawn composition engines, or invasion unit orchestration

Field defaults:
- `schema_version`: `1`
- `mod_id`: required
- `display_name`: defaults to `mod_id` when omitted
- `enabled_by_default`: `true`
- `config_key`: required
- `stage_hooks`: `[]`
- `trigger_hooks`: `[]`
- `entity_tags`: `[]`
- `boss_tags`: `[]`
- `loot_targets`: `[]`
- `special_conditions`: `[]`
- `notes`: absent

Apotheosis note:
- for `mod_id = apotheosis`, `loot_targets` may be used as compat metadata to identify Apotheosis-sensitive loot tables for safe loot composition enforcement

---

## 13A. Object Type: `ascension_rewards`

Path:
- `data/<namespace>/ascension_rewards/*.json`

Minimum required fields:
- `id`
- `display_name`
- `components`

Example:

```json
{
  "schema_version": 1,
  "id": "my_pack:ember_blood",
  "display_name": { "translate": "ascension.my_pack.ember_blood" },
  "description": { "translate": "ascension.my_pack.ember_blood.desc" },
  "icon": { "item": "minecraft:blaze_powder" },
  "enabled": true,
  "components": [
    {
      "type": "worldawakened:max_health_bonus",
      "parameters": {
        "amount": 4.0
      }
    },
    {
      "type": "worldawakened:movement_speed_bonus",
      "parameters": {
        "amount": 0.08
      },
      "suppressible_individually": true,
      "suppression_policy": "grouped",
      "suppression_group": "mobility_visual_package"
    },
    {
      "type": "worldawakened:night_vision_passive",
      "suppressible_individually": true,
      "suppression_policy": "grouped",
      "suppression_group": "mobility_visual_package"
    }
  ],
  "rarity": "rare",
  "tags": ["ascension:tier1", "theme:fire"],
  "offer_weight": 8,
  "unique_group": "survivability_major",
  "exclusion_tags": ["theme:frost"],
  "requires_conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "forbidden_conditions": [],
  "ui_style": {
    "accent": "amber"
  },
  "max_rank": 1
}
```

Reward rules:
- reward object ID is the authored reward identity used by offers and persistence
- The card uses `display_name` and `description` as authored text. Use translation components for localised names and flavour text. Mechanical lines come from the resolved components separately, including the values stored when a generated choice was granted.
- Set `icon` to an item such as `{"item":"minecraft:blaze_powder"}` or a resource-pack PNG such as `{"texture":"my_pack:textures/gui/ember.png"}`. The latter is read from `assets/my_pack/textures/gui/ember.png`. An absent, invalid or unavailable icon uses the theme fallback. A malformed reference produces a warning and the reward stays usable.
- Prefer a namespaced `rarity` ID for a custom tier. The client receives its label and colour and may style that ID through a theme. Changing the presentation never changes reward power or weighting.
- reward behavior is defined by Java component semantics
- `components[]` is the authored composition evaluated by the engine
- rewards are permanent once chosen
- rewards should be safe to reapply on login and respawn
- live reward reconciliation is additive-first and only manages World Awakened-owned modifiers/effects
- World Awakened will not clear or normalize third-party vanilla/modded player effects just to make a reward fit
- refreshable or revocable non-attribute effects must be backed by a WA-owned runtime carrier, not by direct ownership of shared vanilla/modded effect slots
- visual-only passive rewards must use WA-owned client visual carriers driven from synced WA-owned state; they must not mutate player options or inject/remove shared vanilla effect instances to simulate ownership, and they should use the closest owned render/lightmap path available for vanilla parity
- `fire_resistance_passive` and `night_vision_passive` are implemented examples of carrier-backed passive reward components
- stateless one-shot action payloads may still apply shared vanilla/modded effects when no later ownership or revoke path is required, but those paths must remain additive and must never clear external state
- if a reward component depends on an external attribute/effect carrier that cannot yet be safely owned during reconciliation, that component fails closed with diagnostics instead of mutating unrelated player state
- `unique_group` can be used to prevent similar future picks
- `offer_weight` is used when selecting rewards within a concrete offer candidate set
- `tier_weight` is used only for higher-level tier or pool-driven reward generation when that generation mode exists
- optional shipped example-pack presets and user-authored presets coexist; neither is privileged at runtime
- shared component composition semantics are mandatory; duplicate/stack/conflict behavior must be explicit
- optional suppression metadata may be authored per component entry:
  - `suppressible_individually` (default `false`)
  - `suppression_policy` (`reward_only | independent | grouped`, default `reward_only`)
  - `suppression_group` (required when `suppression_policy = grouped`)
- component-level suppression is allowed only when component type metadata and authored component metadata both allow it
- component-level `suppression_policy` values (`independent` or `grouped`) require `suppressible_individually=true`
- grouped suppression must resolve to all linked components in the same `suppression_group`

Field defaults:
- `schema_version`: `1`
- `id`: required
- `display_name`: required
- `description`: absent
- `icon`: absent
- `enabled`: `true`
- `components`: required (must resolve to at least one valid enabled component)
- `rarity`: absent
- `tags`: `[]`
- `tier_weight`: `1.0` when used
- `offer_weight`: `1.0` when used
- `unique_group`: absent
- `exclusion_tags`: `[]`
- `requires_conditions`: `[]`
- `forbidden_conditions`: `[]`
- `ui_style`: `{}`
- `max_rank`: `1`

### Registered player attributes

Use `worldawakened:attribute_modifier` in a reward. This example uses vanilla IDs so it can run without other mods. Save it as `data/my_pack/ascension_rewards/ranger.json` and reference `my_pack:ranger` from a test offer.

```json
{
  "id": "my_pack:ranger",
  "display_name": "Ranger",
  "components": [
    {
      "type": "worldawakened:attribute_modifier",
      "parameters": { "attribute": "minecraft:block_interaction_range", "amount": 1.5 }
    },
    {
      "type": "worldawakened:attribute_modifier",
      "parameters": { "attribute": "minecraft:movement_speed", "operation": "add_multiplied_base", "amount": 0.1 }
    },
    {
      "type": "worldawakened:attribute_modifier",
      "parameters": { "attribute": "minecraft:attack_damage", "operation": "add_multiplied_total", "amount": 0.2 }
    },
    {
      "type": "worldawakened:attribute_modifier",
      "parameters": { "attribute": "minecraft:knockback_resistance", "operation": "add_value", "amount": 0.05, "format": "percent" }
    }
  ]
}
```

In the reward editor, select **Stats → Attribute Modifier**, then **Choose attribute**. Search the translated name or registry ID. Choose the operation and display format, optionally enter a translation key and click Done. Enter the raw amount in the effect row. Preview, then apply the offer. The picker lists registered attributes. The attribute provider must also attach the attribute to players for it to work. The server validates every entry.

#### Migrating scripted rewards

1. Back up a test world. Inventory each script's reward ID, attribute ID, operation, raw amount and modifier ID. Check the installed registry in the picker. Separate mod-dependent definitions in packs that also run without those mods.
2. Keep existing reward and offer IDs. Append components to preserve existing suppression indices. Map addition to `add_value`, multiply base to `add_multiplied_base`, and multiply total to `add_multiplied_total`. A 10% multiplier takes `0.1`. For a flat attribute expressed as a fraction, keep the original raw amount and set `"format": "percent"`. Formatting never rescales the applied amount. See the [label example](COMPONENT_REFERENCE.md#attribute_modifier).
3. Disable the corresponding script grants and clean up persistent script-owned modifiers by their exact IDs, including returning players. World Awakened leaves other modifiers alone. Avoid granting the same effect twice through a fixed bonus, a generic component or a script.
4. Reload and test on the copy. Verify the actual attribute value, the journal and a fresh choice, then repeat after death, reconnect and suppression. Existing named claims reconcile against current definitions. Historical inspection snapshots retain the original card text. Frozen generated rewards retain their stored definitions.

### Card text and inspection

The server generates the mechanical summary from the resolved components. Add optional `flavour_text` as a string or a styled text or translation object. Keep it short enough for a card. Without it, the card uses `description`. Inspect always includes the full description, flavour, effects and the original offer's `description`. The choice editor accepts plain text or a JSON object in the flavour field. Clear it to remove the field. The limit is 4096 characters including JSON syntax.

```json
{
  "id": "my_pack:quick_study",
  "display_name": "Quick Study",
  "icon": { "item": "minecraft:book" },
  "components": [
    { "type": "worldawakened:xp_gain_bonus", "parameters": { "amount": 0.1 } }
  ],
  "flavour_text": { "translate": "my_pack.study.memory", "fallback": "The answer came before the question.", "italic": true },
  "description": "Collect experience orbs to benefit. Fractions carry over to later orbs."
}
```

Use `text` or `translate` with optional `fallback`, `with`, `extra`, `color`, `bold` or `italic` for formatted prose. The client resolves language keys. Click actions are ignored. The [theme guide](ASCENSION_THEMES.md#offer-introductions-and-pending-choices) covers timings and colours.

Component entry defaults for `ascension_rewards.components[]`:
- `suppressible_individually`: `false`
- `suppression_policy`: `reward_only`
- `suppression_group`: absent

All 30 built-in player components are supported. The [catalogue](COMPONENT_REFERENCE.md#4-ascension-components) describes each effect. Use `damage_type` with an ID or a tag such as `#minecraft:is_fire`. Use `effect` with a registered status effect for `on_hit_effect_passive`. Omit parameters on detection flags. Values such as 0.25 on resistance, XP and loot components represent fractions.

Recommended v1 ascension component types:
- `worldawakened:max_health_bonus`
- `worldawakened:movement_speed_bonus`
- `worldawakened:armor_bonus`
- `worldawakened:attack_damage_bonus`
- `worldawakened:knockback_resistance_bonus`
- `worldawakened:luck_bonus`
- `worldawakened:xp_gain_bonus`
- `worldawakened:loot_quality_bonus`
- `worldawakened:debuff_resistance`
- `worldawakened:fire_resistance_passive`
- `worldawakened:extra_revival_buffer`
- `worldawakened:night_vision_passive`
- `worldawakened:fall_damage_reduction`
- `worldawakened:healing_efficiency_bonus`
- `worldawakened:hostile_wall_sense`
- `worldawakened:elite_detection`
- `worldawakened:invasion_reward_bonus`
- `worldawakened:mutation_resistance_bonus`

Extension note:
- behavior types are Java-registered
- datapacks combine available behavior types and parameters
- addon mods may register additional component types in future extension APIs; unknown types fail validation when the registering mod is absent

---

## 13B. Object Type: `ascension_offers`

Path:
- `data/<namespace>/ascension_offers/*.json`

Minimum required fields:
- `id`
- `display_name`
- `choice_count`
- `selection_count`
- candidate reward refs or tags

Example:

```json
{
  "schema_version": 1,
  "id": "my_pack:nether_ascension_1",
  "display_name": { "translate": "ascension_offer.my_pack.nether_ascension_1" },
  "description": { "translate": "ascension_offer.my_pack.nether_ascension_1.desc" },
  "theme": "my_pack:embers",
  "enabled": true,
  "trigger_conditions": [
    {
      "type": "worldawakened:stage_unlocked",
      "parameters": {
        "stage": "my_pack:nether_opened"
      }
    }
  ],
  "stage_filters": {
    "all_of": ["my_pack:nether_opened"]
  },
  "pressure_tier_filters": {},
  "apotheosis_tier_filters": {},
  "choice_count": 3,
  "selection_count": 1,
  "candidate_rewards": [
    "my_pack:ember_blood",
    "my_pack:grave_stride",
    "my_pack:predator_sense"
  ],
  "candidate_reward_tags": [],
  "offer_mode": "explicit_list",
  "weighting_rules": {},
  "ui_priority": 100,
  "allow_duplicates_across_players": true,
  "offer_repeat_policy": "once_per_player",
  "reward_repeat_policy": "block_all"
}
```

Offer rules:
- The optional top-level `theme` is an explicit namespaced identifier, up to 256 characters. Use lowercase Minecraft identifier syntax, with a nonempty namespace and path. Empty, `.` and `..` path segments are invalid. Omit the field to inherit the global setting. Changing this reference does not change candidates, ownership, conditions or repeat policies.
- An offer requesting `my_pack:embers` uses `assets/my_pack/ascension/themes/embers.json` on the client. The server checks identifier syntax only. Each client tries the offer theme, the world default and then `worldawakened:default`. See [Ascension themes](ASCENSION_THEMES.md) for resource files, inheritance and fallback behaviour.
- `[ascension].ascension_theme` in the common TOML seeds new worlds. Use **Global Settings → Ascension Theme** under `/wa config` to change an existing world. An offer override under **Ascension → Theme & Preview** uses the same field and persists with the authored offer. **Use Global** removes the field from the draft.
- players may choose exactly one reward from a v1 offer
- unchosen displayed rewards become permanently forfeited for that offer
- resolved offers do not reopen for a different choice
- every enabled offer needs an explicit availability source: use `stage_filters` for automatic phase-linked availability, or grant it from an explicit trigger/rule action
- an offer with empty conditions and no stage filter is not granted automatically
- `effect_generation_pool` may replace or supplement curated candidate rewards. It
  must name an enabled `scope: "ascension"` generation pool. Generated result
  components and parameter values are persisted in the player offer instance at
  grant time, including the eventual chosen reward.
- `offer_repeat_policy = "once_per_player"` blocks another grant when the player has either a pending or resolved instance of that offer
- `offer_repeat_policy = "once_per_source"` is the advanced repeatable mode and permits another instance only for a distinct canonical source key
- `apotheosis_tier_filters` fail closed when Apotheosis tier context is unavailable or compat/config gates disable the tier provider path
- `reward_repeat_policy = "block_all"` excludes both previously chosen and previously forfeited rewards from later offers for that player
- `reward_repeat_policy = "allow_forfeited_only"` keeps previously chosen rewards blocked but allows previously forfeited rewards to reappear later if the rest of the offer logic permits it
- `reward_repeat_policy = "allow_all"` allows both previously chosen and previously forfeited rewards to reappear later if the rest of the offer logic permits it
- `reward_repeat_policy` should default to `"block_all"` in most packs
- `pressure_tier_filters` should be treated as optional external or pack-defined context unless the core spec later formalizes a built-in pressure-tier subsystem

Runtime identity note:
- the offer `id` identifies the reusable template
- the per-player runtime instance identity is resolved by the engine, not authored directly in the datapack
- v1 always preserves `(player UUID, offer ID, source progression key)` provenance, but the default `once_per_player` policy deduplicates by player and offer before source identity; explicit `once_per_source` uses the full key
- runtime `instance_id` values are separate short opaque command-safe IDs generated by the engine
- datapack authors must not try to manually encode runtime offer instance identities in object IDs, fields, or generated references

Field defaults:
- `schema_version`: `1`
- `id`: required
- `display_name`: required
- `description`: absent
- `theme`: absent, inheriting the world default
- `enabled`: `true`
- `trigger_conditions`: `[]`
- `stage_filters`: absent
- `pressure_tier_filters`: absent
- `apotheosis_tier_filters`: absent
- `choice_count`: `2`
- `selection_count`: `1`
- `candidate_rewards`: `[]`
- `candidate_reward_tags`: `[]`
- `effect_generation_pool`: absent
- `offer_mode`: `explicit_list`
- `weighting_rules`: `{}`
- `ui_priority`: `0`
- `allow_duplicates_across_players`: `true`
- `offer_repeat_policy`: `once_per_player`
- `reward_repeat_policy`: `block_all`

Recommended v1:
- `choice_count` of `2` or `3`
- `selection_count` of `1`
- `offer_mode` of `explicit_list`, `weighted_from_pool` or `weighted_from_tag_group`. Weighted draws depend on the save, player and offer ID. Authored candidates keep their order and additional weighted tag matches use stable ID order. No seed field is needed.
- one pending offer at a time per player

---

## 14. Optional Maps

These are optional helper datasets that may be consumed by World Awakened:

### 14.1 `maps/entity_boss_flags/*.json`

```json
{
  "id": "my_pack:boss_flags",
  "entries": [
    { "entity": "minecraft:wither", "is_boss": true },
    { "entity": "minecraft:ender_dragon", "is_boss": true }
  ]
}
```

This is the primary generic way to declare that a future modded entity should count as a boss without waiting for dedicated Java compat.

Example with modded bosses:

```json
{
  "id": "my_pack:boss_flags",
  "entries": [
    { "entity": "somebossmod:ancient_tyrant", "is_boss": true },
    { "entity": "somebossmod:grave_colossus", "is_boss": true }
  ]
}
```

### 14.2 `maps/entity_mutation_defaults/*.json`

```json
{
  "id": "my_pack:mutation_defaults",
  "entries": [
    { "entity": "minecraft:zombie", "eligible": true },
    { "entity": "minecraft:villager", "eligible": false }
  ]
}
```

### 14.3 `maps/item_metadata/*.json`

```json
{
  "id": "my_pack:item_metadata",
  "entries": [
    { "item": "minecraft:nether_star", "icon_tier": "legendary" }
  ]
}
```

### 14.4 `maps/structure_loot_hints/*.json`

```json
{
  "id": "my_pack:structure_hints",
  "entries": [
    {
      "structure_or_table": "minecraft:chests/stronghold_corridor",
      "category": "dungeon"
    }
  ]
}
```

---

## 15. Validation Behavior

On reload, World Awakened should validate and report:
- duplicate IDs
- duplicate ascension reward IDs
- duplicate ascension offer IDs
- missing references
- missing reward references inside ascension offers
- invalid condition/action types
- invalid condition/action shapes (missing `type`, missing/non-object `parameters`)
- scope violations (condition/action used outside allowed shared scopes)
- invalid logical wrapper payloads (`all_of`, `any_of`, `not`)
- invalid optional world-context condition payloads (for example: negative day thresholds, missing both `min` and `max`, or `min > max`)
- invalid config gates
- unsafe replacement/removal behavior against Apotheosis-sensitive loot targets when Apotheosis compat is active
- incompatible loot profile modes for Apotheosis-sensitive targets
- attempted destructive overrides of Apotheosis-owned tier-gated loot paths
- impossible mutator pool selections
- empty mutation `components[]`
- empty ascension reward `components[]`
- unknown mutation component types
- unknown ascension component types
- invalid mutation component parameters
- invalid ascension component parameters
- incompatible component combinations or explicit component conflicts
- invalid suppression metadata on ascension components
- grouped suppression policy conflicts within one suppression package
- component-level suppression paths that violate grouped suppression requirements
- component compositions with no valid runtime result (for example all components disabled)
- performance threshold exceedance:
  - scope rule bucket size over `maximum_rules_per_bucket`
  - per-event evaluated rules over `maximum_rules_evaluated_per_event`
  - actions per rule over `maximum_actions_per_rule`
  - mutators per spawn over `max_mutators_per_spawn`
  - components per mutator over `max_components_per_mutator`
  - action-chain complexity over `max_action_chain_depth`
- duplicate component types where duplicates are not supported
- missing required companion component types
- forbidden companion component types
- stacking group overflow and `max_instances` violations
- `choice_count < 1`
- `selection_count != 1` in v1
- no valid candidate rewards after filtering
- invalid Ascension theme identifier syntax in offer definitions
- unsupported entity IDs/tags
- invasion profiles with invalid or self-contradictory pressure-event configuration
- Apotheosis-only conditions while integration disabled
- unsupported or incompatible schema versions
- invalid status taxonomy usage:
  - `planned` usage severity depends on validation mode
  - `reserved` usage is rejected
  - `deprecated` usage emits warnings with migration notes where known

Validation outcomes:
- valid object -> active
- invalid object -> disabled with error log
- fatal startup failure only for unrecoverable core integrity issues
- performance threshold violations should emit warnings by default and may optionally disable offending objects/branches based on policy
- World Awakened should never silently substitute a different ascension reward or offer without logging
- world-context conditions that are valid but unevaluable in a runtime context should behave as false matches, not validation errors
- unsafe Apotheosis-sensitive loot operations should never silently destroy Apotheosis tier-gated behavior; fallback action should be explicit and logged

Severity note:
- invalid stages are more severe than most other objects because dependent objects may also be disabled
- most other broken objects should fail in isolation

Recommended log format:
- object type
- object ID
- file path
- canonical error code in `WA_<DOMAIN>_<DETAIL>` format plus message
- fallback action taken

---

## 16. Reload and Override Semantics

- Datapack reload should refresh World Awakened objects.
- Object identity conflicts (`id`) are invalid and must be reported.
- Conflict winner (if one is retained) follows pack priority order.
- Pack authors should avoid duplicate IDs across packs.
- Selectors, conditions, and other hot-path filters should compile during reload, not during live event evaluation
- `/wa config` never rewrites external datapack JSON. Its runtime scalars remain bounded layers over every compiled pool, including external pools.
- Start Empty candidate-compiles the same `worldawakened:defaults/...` filter used by `general.enable_builtin_gameplay`; other namespaces and non-default World Awakened IDs remain loaded. The bundled named-mutator library remains available as inactive authoring material and has no effect until a pool selects it.
- source-backed stage/pool edits are world overrides; Revert reveals the current datapack source. Newly created stages, trigger rules, mutation pools, and Phase Mutation Configurations are explicitly world-owned and may be deleted only when dependency checks pass.
- Ascension authoring uses the same canonical `ascension_offers` and `ascension_rewards` codecs. The native screen orders General, Ascension Choices, then When to Offer. Its reward selector can create or edit a compact choice containing one to twelve live components, and saves reward changes atomically with the referencing offer. Phase-linked availability writes `stage_filters`, while custom conditions compile to ordinary player-scoped triggers with `grant_ascension_offer`. Copy from World Phase copies conditions rather than retaining a live link.
- The native editor presents this metadata as World Phase -> dimension -> named mob configuration. It is not a new datapack gameplay type or runtime engine: every configuration remains a canonical mutation pool. Specialised configurations require explicit eligible mobs; during publication those mobs are subtracted from Default Mobs so the specialised definition wins without another selection pass. If Default Mobs uses an empty eligible-entity list as a wildcard, the compiled runtime pool materializes the current living-entity registry minus enabled specialised selections while retaining the authored wildcard. The editor adds stage gates, while ungrouped external pools keep their authored behavior and are never automatically grouped by matching dimensions. World-authored `phase_mutation_configurations` preserve the old advanced assignment capability without accepting the retired track/tier schema.
- Copy Standard materializes the bundled `worldawakened:defaults/...` authored graph into world storage and disables the bundled source. External datapacks remain additive by normal compiled-ID precedence.
- a local pool override follows its source across reloads while that source ID exists; Revert reveals the currently loaded bundled/external definition, and an absent source disables the orphaned override rather than creating a new pool

---

## 16A. Save Compatibility and Migration Expectations

Pack authors should expect World Awakened to degrade gracefully when packs change.

Expected behavior:
- removed stages remain in save data but become inactive
- renamed stages can continue resolving through `aliases`
- removed mutators on already spawned mobs remain until those entities despawn
- removed invasion profiles should not break invasions that are already active
- removed chosen ascension reward definitions should preserve saved reward IDs, stop applying live effects after reconciliation, emit debug or validation warnings, and never be auto-substituted

Guidance:
- when renaming a stage, keep the new canonical `id` and add the old ID to `aliases`
- avoid deleting or renaming heavily used progression IDs without a migration plan

---

## 16B. Randomness and Determinism Expectations

Pack authors should assume World Awakened random outcomes are controlled by server-side deterministic evaluation rules.
Exact rule-execution sequence and bucket/index guarantees are defined in [SPECIFICATION.md](SPECIFICATION.md) Section `8.7`.

Implications:
- mutator rolls, invasion profile selection, and bonus loot rolls should not reroll repeatedly inside the same evaluation context
- the same spawn event should not produce different results just because multiple systems inspect it in the same tick
- client-side display should never become the source of truth for rule or spawn outcomes

---

## 17. Debug Workflow for Pack Authors

Suggested flow:
1. Load pack and run `/wa reload validate`
2. Use `/wa stage list`, `/wa stage list player <player>`, or `/wa stage list global` to verify stage load and state; in `PER_PLAYER` mode the explicit `player` and `global` targets are the authoritative operator paths
3. Use `/wa trigger fire <id> player <player> [dimension <dimension_id>]` or `/wa trigger fire <id> global [dimension <dimension_id>]` for trigger testing; use the optional dimension override when validating dimension-dependent conditions from a controlled operator path
4. Use `/wa stage unlock <id> player <player>`, `/wa stage lock <id> player <player>`, or the corresponding `global` forms for rule-gating checks and operator rollback
5. Use `/wa ascension grant_offer <player> <offer_id>`, `/wa ascension open <player>`, `/wa ascension inspect <player>`, `/wa ascension choose <player> <instance_id> <reward_id>`, or `/wa ascension active <player> <reward_id>` for ascension testing
6. Use `/wa ascension suppress reward <player> <reward_id>`, `/wa ascension unsuppress reward <player> <reward_id>`, `/wa ascension suppress component <player> <reward_id> <component_key>`, `/wa ascension unsuppress component <player> <reward_id> <component_key>`, and `/wa ascension reconcile <player>` when testing suppression and re-enable flows
   - `component_key` uses canonical `index|namespace:component_type` keys (example: `0|worldawakened:movement_speed_bonus`) and also accepts index-only shorthand like `0`
7. Use `/wa ascension revoke <player> <reward_id>`, `/wa ascension reopen <player> <instance_id>`, `/wa ascension clear <player> <instance_id>`, and `/wa debug reset player <player> ascension` when testing recovery or rollback behavior
8. Runtime ascension `instance_id` values are opaque command-safe IDs; inspect/debug output exposes `offer_id` and `source_key` separately when you need provenance
9. Operator-facing ascension outputs should provide copy/suggest actions where the client supports clickable chat; authored IDs remain the canonical support/debug identity even when operators use the friendly shortcuts
10. Use `/wa invasion start <profile>` for invasion profiles
11. Use `/wa mob inspect` on mutated entities for provenance
12. Use `/wa dump active_rules player <player> [dimension <dimension_id>]` or `/wa dump active_rules global [dimension <dimension_id>]` to confirm rule activation set; use the dimension override when validating dimension-sensitive rule context
13. Use `/wa apotheosis tier inspect` if Apotheosis rules are used
14. If enabled by server policy, use `/wa difficulty global get` and `/wa difficulty personal get` to confirm active scalar context while tuning pack behavior

Debug payload contract note:
- canonical trace/rejection/provenance output shape is defined in [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)

---

## 17A. Soft Compat Workflow for New Mob/Boss Mods

When a new content mod adds mobs or bosses, try this before asking for dedicated compat:
1. Reference the entity by ID in `trigger_rules`, `rules`, `mutation_pools`, or `invasion_profiles`
2. Add boss classification in `maps/entity_boss_flags` if it should count as a boss
3. Add or reuse entity tags if multiple entities should be grouped together
4. Validate and test with `/wa reload validate`, `/wa trigger fire`, and `/wa mob inspect`

Move to dedicated compat only if the mod depends on custom APIs, hidden boss definitions, or non-standard progression hooks.

---

## 18. Minimal Starter Pack Example

This is a minimal usable progression skeleton:

```text
data/my_pack/stages/baseline.json
data/my_pack/stages/nether_opened.json
data/my_pack/trigger_rules/unlock_nether_on_entry.json
data/my_pack/rules/night_pressure_stage2.json
data/my_pack/mob_mutators/berserker_t1.json
data/my_pack/mutation_pools/overworld_night_t2.json
```

Core principle for authors:
- Define the content in data.
- Let World Awakened Java systems execute behavior safely and consistently.

---

## 19. Authoring Checklist

Before shipping a pack:
- all IDs are unique
- all references resolve
- condition/action entries use canonical shared shape (`type` + `parameters`)
- condition/action entries are only used in allowed scopes
- stage names and display text are localized where needed
- ascension offers only reference valid rewards
- component compositions declare explicit duplicate/conflict/stacking behavior
- no `reserved` status entries are used in runtime content
- `selection_count` remains `1` unless the engine explicitly documents broader support
- integration-specific objects are gated with mod/config conditions
- no invalid JSON syntax
- no impossible filter combinations
- if your pack balance depends on scalar-sensitive encounters, test with non-default server difficulty/challenge modifier settings
- reload validation passes without errors
- debug commands confirm expected behavior in-game


- Native editor note: reward choices support up to twelve live components, and an offer can present up to five choices.

## Stories and journal pages

Automatic narratives can set `"allow_while_ascension_pending": true` at the top level to play while choices are deferred. Playback still waits until the player is safe and free of open screens. The default is false. Set `image` and `image_size` on a narrative page to show larger artwork from a resource pack.

Use `data/<namespace>/narratives/<path>.json` for a sequence and `data/<namespace>/journal_entries/<path>.json` for a recap or bestiary page. Both use schema 1. Recap bodies accept one text component or a paragraph array. For Latest Entry to acknowledge its chapter, list the `stage_unlocked` conditions in chapter order, one per chapter. Optional chapters share the recap’s gates and add titles, images and their own paragraphs. Matching chapter titles and paragraphs within the same namespace share a personal read marker across recap variants. Match bestiary IDs to the mutator. The [complete format](NARRATIVES_AND_JOURNAL.md) includes timings, receipt gates, script hooks and examples.

## Stage-scaled mutations

Keep a single named mutation in your pool and Field Notes. In its components array, use ordered overrides for numeric parameters. For example, this attack bonus starts at 1, increases to 4 and finally reaches 10.

```json
{
  "type": "worldawakened:attack_damage_bonus",
  "parameters": {
    "amount": 1,
    "stage_overrides": [
      {"stage": "example:awakening", "amount": 4},
      {"stage": "example:finale", "amount": 10}
    ]
  },
  "power_contribution": 0
}
```

Replace both stage IDs with stages defined by your pack. List stages from lowest to highest priority. The last unlocked row wins, even when stages unlock out of order. Each row replaces one or more existing top-level numeric fields. Omitted fields inherit the base values. Rows never accumulate. Duplicate stage IDs, unknown stages, empty rows, nonnumeric values and violations of the component limits invalidate the definition. Omit the array for a fixed effect.

In per-player progression, the nearest eligible player's unlocked history controls scaling. A mob keeps the values it received at spawn, including after saving and reloading. Power, appearance, rarity and discovery still come from the original mutation.

For a registered attribute, this component adds 10% of base movement speed, increasing to 20% after the final stage.

```json
{
  "type": "worldawakened:attribute_modifier",
  "parameters": {
    "attribute": "minecraft:movement_speed",
    "operation": "add_multiplied_base",
    "amount": 0.1,
    "stacking": "highest",
    "stage_overrides": [{"stage": "example:finale", "amount": 0.2}]
  }
}
```

Use `highest` on every competing bonus. Leave it out to keep ordinary stacking. For modded attributes, check that the provider is installed and attaches the attribute to the target mob. Put optional effects in separate definitions if the pack must also run without their provider.

## 0.3.6 Encounter authoring

An invasion profile may include an `encounter` object. The existing profile fields still select its dimension, biome, stage gate, trigger mode, warning, cooldown and display name. Set `mode` to `pressure_only`, `invasion` or `combined`. `invasion` starts enemies without increasing ambient mutation pressure. `combined` does both. A profile without `encounter` keeps the earlier pressure event behaviour.

A small guaranteed encounter can use the following fields. It requires a player in the selected dimension and respects the profile's existing conditions.

```json
{
  "schema_version": 1,
  "id": "example:scouts",
  "display_name": {"text": "Scouts"},
  "trigger_mode": "command_forced",
  "duration_seconds": 120,
  "warning_seconds": 10,
  "pressure_modifier": 1,
  "encounter": {
    "mode": "invasion",
    "pool": [{"entity": "minecraft:zombie", "weight": 3}, {"entity": "minecraft:skeleton", "weight": 1}],
    "count": 4,
    "group_size": 2,
    "interval_ticks": 40,
    "max_active": 6,
    "max_total": 12,
    "min_distance": 18,
    "max_distance": 32,
    "attempts": 8,
    "objective": "clear",
    "xp": 50,
    "stage_overrides": [{"stage": "example:late", "count": 8}]
  }
}
```

Run `/wa invasion start example:scouts` to test it. A simple pressure event uses `{"mode":"pressure_only","objective":"survive"}` in `encounter`. A wave event replaces top-level `pool` and `count` with `waves`, an ordered array of objects containing `pool`, `count`, `prepare_seconds`, `interval_ticks`, `mutation_chance`, `mutation_pool`, `max_active`, `commander`, and `delay_seconds`. A commander is an enemy entry like `{"entity":"minecraft:evoker","name":"The Herald"}`. Set `objective` to `commander` to finish when it dies. Mutation entries accept a `mutations` array of authored IDs. An entry with `entity` set to `biome` samples the local hostile biome population. Entity tags use `#namespace:tag`.

The last unlocked `stage_overrides` row takes priority. Rows can replace `waves`, counts, group size, intervals, mutation chance, caps, duration, rewards, weight and frequency. Set `per_extra_player` to scale wave counts. `audience` accepts `player`, `party` or `shared`. Set `once` to true for one run per audience. Existing `conditions` and `stage_filters` still apply. The `trigger_stage` field can require an unlocked stage. Use a narrative's `on_stage` for the pre-event story, then `warning_story` and `start_story` for encounter narration. These stories are granted to participants and the encounter waits for their completion before it spawns enemies.

A wave can set `health_multiplier` and `damage_multiplier`. Existing mutation components support stage values and forced mutations retain their original IDs. Encounter completion requires tagged enemies from the running instance. Participants must remain near the encounter to qualify for rewards. `success_story`, `failure_story`, `success_stage`, `success_offer`, `success_flag`, `failure_flag`, `success_advancement`, `success_loot`, `xp` and `item` provide optional results. Operators can inspect `/wa invasion encounters`, advance a wave with `/wa invasion advance <instance>` and end a run with `success`, `fail` or `cancel` in place of `advance`.

Spawn positions use loaded chunks, a supporting block, light and sky settings, a player distance, collision checks and NeoForge spawn checks. `placement_attempts_per_tick` and `max_encounter_enemies` in the server config bound work across encounters. The saved profile and audience cooldown prevent a fresh run after restart. An unfinished run terminates after restart and its tagged enemies are rejected when their chunks load. No timed objective reward is issued for an interrupted run.

### Summoned mob mutation chance

Mutation pools accept a top-level `summoned_mutation_chance` from 0 to 1. It defaults to 0. Mobs spawned with Minecraft's MOB_SUMMONED or REINFORCEMENT reason use this chance independently of `mutation_chance`. Other mods must supply one of these spawn reasons for classification. Spawn reasons such as TRIGGERED and EVENT retain normal pool behaviour. WA's own tagged encounter enemies use their encounter settings.

For example, add `"summoned_mutation_chance": 0.25` to a mutation pool for a 25% chance before global scaling.

## Reactive mutation components

The component reference documents `charged_strike`, `flaring_ring`, `barbed_volley` and `replication` with complete component JSON examples. Add these entries to an authored mutation's `components` array. They preserve that mutation's name, rarity and discovery ID. Remove the older aura, lightning bonus or passive thorns component from the same definition when adopting its active replacement. Existing health and attribute components can stay.

Flaring settings are editable in the existing component settings screen. Other reactive settings can be authored directly in the datapack. Numeric stage overrides apply through the existing component pipeline.

## Outline cycle configuration

Mutation outlines accept multiple glow_style sources without overwriting one another. Set glow_color_hold_ticks and glow_color_transition_ticks under mutators in the common server TOML. Defaults are 20 and 5 ticks. Rejoin after changing timing settings. Assign the same color across several mutations for a role colour that occupies a single cycle step. See the component reference's multiple mutation outline colours section for examples and wall rules.

## On-hit success particles

The optional success_particles object is part of on_hit_effect parameters and uses the existing particle field names plus cooldown_ticks. See [victim burst examples](COMPONENT_REFERENCE.md#victim-bursts-for-on_hit_effect) for snowflake Slowness and coloured dust with registered custom effects. The pack's own effect implementation defines what a custom debuff does. World Awakened controls application timing, chance and the accepted-application burst.
