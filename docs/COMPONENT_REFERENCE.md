# World Awakened Component Reference

Canonical reference for mutation and ascension component IDs, schemas, statuses, and composition rules.

- Document status: Active shared-contract reference
- Last updated: 2026-12-15
- Scope: Runtime component contracts and authoring/tooling alignment

---

## 0. Governance and Maintenance

This file is part of the shared framework reference set.

Related contracts:
- [SPECIFICATION.md](SPECIFICATION.md)
- [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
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
- Update this file in the same change whenever component IDs, schemas, status labels, composition rules, or runtime handler support change.
- Keep this file aligned with the other shared reference docs and with validator/runtime behavior.

## 1. Overview
- World Awakened has two component libraries: mutation components and ascension components.
- Mutation components are authored inside named mutation definitions (`mob_mutators`).
- Ascension components are authored inside named reward definitions (`ascension_rewards`).
- Engine behavior is component-driven; named definitions are datapack-authored compositions.
- Component status labels in this document use the shared taxonomy (`implemented`, `planned`, `reserved`, `deprecated`) and are canonical inputs for validation/tooling feature markers.

Terminology:
- `component type`: reusable behavior building block.
- `authored definition`: named gameplay object that combines one or more components.

Phase 4 runtime application note:
- Ascension reward reconciliation now reapplies selected reward effects on login and respawn.
- All 30 built-in Ascension and 41 built-in mutation components have runtime handlers. Registration alone does not enable extension IDs.
- Reconciliation is additive-first and only clears World Awakened-owned attribute modifiers keyed under the `worldawakened:ascension/...` namespace/path contract.
- Refreshable/revocable non-attribute effects must route through WA-owned runtime carriers keyed by stable WA-owned source keys; shared vanilla/modded effect carriers are not normalized or cleared during reconciliation.
- `fire_resistance_passive` is backed by a WA-owned server runtime carrier; `night_vision_passive` is backed by a WA-owned client visual carrier driven from synced owned-carrier state and the client lightmap path.
- The two forms requiring an effect ID or damage type are authored in a datapack. Suppression and reconciliation apply to all player effects.

## 2. Shared Authoring Rules
- Every authored definition must contain at least one component entry.
- Component types are referenced by `Identifier` (`namespace:path`).
- Unknown component types fail validation for the authored object.
- Parameters must match the component schema/validator expectations.
- Duplicate behavior must be explicit per component type (`duplicate_policy` semantics).
- Component execution order is deterministic (authored order + priority semantics).
- Component behavior is server-authoritative.
- Datapacks may combine supported components freely within validation/runtime safety rules.
- New behavior categories require Java implementation and registry registration.
- Bundled presets are ordinary authored datapack compositions, not privileged code-only gameplay identities.

### 2A. Shared Status Taxonomy

This reference follows the framework-wide status taxonomy from `docs/SPECIFICATION.md`:
- `implemented`: runtime-supported now
- `planned`: designed/documented but not fully runtime-supported
- `reserved`: name/shape held, not valid for runtime authored content
- `deprecated`: still recognized for compatibility, warning for new content

Validation expectation:
- `implemented` entries are allowed
- `planned` entries are warning/error depending on validation mode
- `reserved` entries are rejected
- `deprecated` entries warn with migration guidance when available

### 2B. Shared Composition Contracts

Mutation and ascension components both use shared composition semantics:
- explicit conflict metadata (`conflicts_with`, `exclusive_with`)
- explicit duplicate metadata (`duplicate_policy`, `max_instances`)
- explicit ordering metadata (`composition_priority`, authored order)
- explicit dependency metadata (`requires_component_types`, `forbidden_component_types`)

Authoritative semantics:
- canonical duplicate/conflict/order/guardrail/no-op resolution algorithm is defined in [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)
- component entries in this file should reference that contract instead of redefining local variants

Hard composition expectations:
- additive/multiplicative ordering must be deterministic
- incompatible compositions fail validation pre-runtime
- helper components requiring a core component are invalid without that core
- presentation-layer stacking is opt-in by component contract
- diagnostics must call out duplicate/conflict/stacking/guardrail failures explicitly

## Component Entry Shape
Common conceptual entry fields:
- `type`
- `power_contribution`: non-negative integer contribution to the containing mutator's rarity power. Enabled component contributions are summed; `0` is valid for visual or utility components.
- `parameters`
- `enabled` (optional)
- `priority` (optional)
- `required_conditions` (optional conceptual field)
- `forbidden_conditions` (optional conceptual field)
- `exclusive_with_component_types` (optional conceptual field)
- `duplicate_policy` (optional conceptual field)
- `max_instances` (optional conceptual field)
- `composition_priority` (optional conceptual field)
- `requires_component_types` (optional conceptual field)
- `forbidden_component_types` (optional conceptual field)
- `suppressible_individually` (optional ascension metadata; default `false`)
- `suppression_policy` (optional ascension metadata; `reward_only | independent | grouped`, default `reward_only`)
- `suppression_group` (optional ascension metadata; required when `suppression_policy=grouped`)

Current v1 codec note:
- Mutation/ascension component entries currently encode gating/conflicts with `conditions`, `exclusions`, and `conflicts_with`.
- Not every component type uses every field.

## 3. Mutation Components
Mutation components are reusable mob-affecting behavior/stat packages used inside named mutation definitions in `mob_mutators`.
A mutation definition may combine multiple compatible components.

### 3A. Mutation Selection Caps (Pool Request + Global Ceiling)

Mutation selection limits resolve from config plus pool metadata.

Hard rules:
- every mutation pool must define `max_mutators_per_entity`
- the live global maximum is an authoritative ceiling, not a fallback for an omitted pool value
- the effective cap is the lowest of the pool request, live global maximum, and hard runtime budget
- applied mutator count still respects runtime spawn-time guardrails documented in [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- these are mutator-selection limits, not component-entry fields

### Stat / durability

## `max_health_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `max_health_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:max_health_bonus", "parameters": { "amount": 1.0 } }
```

## `max_health_multiplier`

**Category:** `Stat / durability`

**Purpose:**
Applies `max_health_multiplier` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `multiplier` (number, expected `> 0`).

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:max_health_multiplier", "parameters": { "multiplier": 1.1 } }
```

## `attack_damage_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `attack_damage_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:attack_damage_bonus", "parameters": { "amount": 1.0 } }
```

## `attack_damage_multiplier`

**Category:** `Stat / durability`

**Purpose:**
Applies `attack_damage_multiplier` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `multiplier` (number, expected `> 0`).

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:attack_damage_multiplier", "parameters": { "multiplier": 1.1 } }
```

## `armor_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `armor_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:armor_bonus", "parameters": { "amount": 1.0 } }
```

## `armor_multiplier`

**Category:** `Stat / durability`

**Purpose:**
Applies `armor_multiplier` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `multiplier` (number, expected `> 0`).

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:armor_multiplier", "parameters": { "multiplier": 1.1 } }
```

## `armor_toughness_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `armor_toughness_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:armor_toughness_bonus", "parameters": { "amount": 1.0 } }
```

## `movement_speed_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `movement_speed_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:movement_speed_bonus", "parameters": { "amount": 1.0 } }
```

## `movement_speed_multiplier`

**Category:** `Stat / durability`

**Purpose:**
Applies `movement_speed_multiplier` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `multiplier` (number, expected `> 0`).

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:movement_speed_multiplier", "parameters": { "multiplier": 1.1 } }
```

## `follow_range_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `follow_range_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:follow_range_bonus", "parameters": { "amount": 1.0 } }
```

## `knockback_resistance_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `knockback_resistance_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:knockback_resistance_bonus", "parameters": { "amount": 1.0 } }
```

## `xp_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `xp_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:xp_bonus", "parameters": { "amount": 1.0 } }
```

## `loot_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `loot_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:loot_bonus", "parameters": { "amount": 1.0 } }
```

## `reinforcement_chance_bonus`

**Category:** `Stat / durability`

**Purpose:**
Applies `reinforcement_chance_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Stat / durability`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:reinforcement_chance_bonus", "parameters": { "amount": 1.0 } }
```

### Targeting / pursuit

## `wall_sense`

**Category:** `Targeting / pursuit`

**Purpose:**
A hostile mob without a target can acquire an eligible player through walls within follow range, capped at 32 blocks. It still needs a path. Neutral mobs require anger.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:wall_sense"}
```

## `target_range_bonus`

**Category:** `Targeting / pursuit`

**Purpose:**
Applies `target_range_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Targeting / pursuit`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:target_range_bonus", "parameters": { "amount": 1.0 } }
```

## `target_switching`

**Category:** `Targeting / pursuit`

**Purpose:**
Applies `target_switching` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Targeting / pursuit`-focused preset compositions.

**Parameters:**
- `seconds` (number, expected `> 0`).
- Initial design target: may accept min/max or per-phase cooldown keys later.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:target_switching", "parameters": { "seconds": 12.0 } }
```

## `pursuit_speed_boost`

**Category:** `Targeting / pursuit`

**Purpose:**
Applies `pursuit_speed_boost` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Targeting / pursuit`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:pursuit_speed_boost", "parameters": { "amount": 1.0 } }
```

## `anti_kite_behavior`

**Category:** `Targeting / pursuit`

**Purpose:**
Requests faster navigation when the mob fails to close a gap of at least six blocks. Modded brains may replace the navigation request.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:anti_kite_behavior"}
```

## `aggro_lock_window`

**Category:** `Targeting / pursuit`

**Purpose:**
Applies `aggro_lock_window` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Targeting / pursuit`-focused preset compositions.

**Parameters:**
- `seconds` (number, expected `> 0`).
- Initial design target: may accept min/max or per-phase cooldown keys later.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:aggro_lock_window", "parameters": { "seconds": 12.0 } }
```

### Defensive

## `debuff_resistance`

**Category:** `Defensive`

**Purpose:**
Rolls once per incoming harmful effect to reject it before application.

**Parameters:**
Chance `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:debuff_resistance", "parameters": {"amount": 0.25}}
```

## `damage_type_resistance`

**Category:** `Defensive`

**Purpose:**
Reduces matching incoming damage. Damage that bypasses invulnerability is excluded.

**Parameters:**
A registered `damage_type` ID or #tag. Optional `amount` above zero through 1, default 0.25.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:damage_type_resistance", "parameters": {"damage_type": "#minecraft:is_fire", "amount": 0.25}}
```

## `temporary_shield`

**Category:** `Defensive`

**Purpose:**
Applies `temporary_shield` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:temporary_shield", "parameters": { "amount": 1.0 } }
```

## `equip_item`

**Category:** `Equipment / loadout`

**Purpose:**
Applies `equip_item` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Give mutated mobs authored weapons, shields, or armor pieces.
- Add a small number of authored gear upgrades without creating bespoke entity compat logic.

**Parameters:**
- `item` (resource location, required).
- `slot` (string, optional): `auto`, `mainhand`, `offhand`, `head`, `chest`, `legs`, `feet`, `body`.
- `drop_chance` (number, optional): `0.0` to `1.0`.
- `enchantments` (array, optional): entries use `{ "id": "<enchantment_id>", "level": <int>=1 }`.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- `slot` defaults to `auto`; runtime resolves the item's vanilla equipable slot and otherwise falls back to `mainhand`.
- Duplicates are allowed so one mutator may author multiple gear pieces.

**Compatibility Notes:**
- If the mob cannot use the resolved slot or cannot hold the resolved hand item, only this component fails closed.
- Only vanilla equipment slots are supported in v1; extra-slot systems remain compat-sensitive future work.
- When multiple resolved `equip_item` entries target the same slot, later resolved execution order overwrites the earlier slot contents.

**Example Snippet:**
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

## `shield_regen`

**Category:** `Defensive`

**Purpose:**
Applies `shield_regen` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- Intended shape: `amount_per_second` with optional delay/cooldown keys.
- **Schema status:** Initial design target; final key names are not locked yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:shield_regen", "parameters": { "amount_per_second": 1.0 } }
```

## `partial_cc_immunity`

**Category:** `Defensive`

**Purpose:**
Applies `partial_cc_immunity` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:partial_cc_immunity", "parameters": { "amount": 1.0 } }
```

## `projectile_resistance`

**Category:** `Defensive`

**Purpose:**
Reduces incoming projectile damage. Adds to matching damage-type reductions, capped at 100%.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:projectile_resistance", "parameters": {"amount": 0.25}}
```

## `fall_resistance`

**Category:** `Defensive`

**Purpose:**
Applies `fall_resistance` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:fall_resistance", "parameters": { "amount": 1.0 } }
```

## `fire_resistance`

**Category:** `Defensive`

**Purpose:**
Applies `fire_resistance` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:fire_resistance", "parameters": { "amount": 1.0 } }
```

## `explosion_resistance`

**Category:** `Defensive`

**Purpose:**
Applies `explosion_resistance` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Defensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:explosion_resistance", "parameters": { "amount": 1.0 } }
```

### Offensive

## `on_hit_effect`

**Category:** `Offensive`

**Purpose:**
Applies `on_hit_effect` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `effect` (registered mob-effect resource location, required).
- `duration_ticks` (integer `1..12000`, optional, default `100`).
- `amplifier` (integer `0..255`, optional, default `0`).
- `chance` (number `0..1`, optional, default `1`).
- Runs after successful server-side health damage; projectile hits resolve through the damage-source owner.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:on_hit_effect", "parameters": { "effect": "minecraft:slowness" } }
```

## `life_steal`

**Category:** `Offensive`

**Purpose:**
Applies `life_steal` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number greater than `0` and at most `1`).
- The value is the fraction of actual post-mitigation health damage healed by the attacking mob (`0.10` means 10%). Credited damage is capped at the target's health immediately before the hit, so overkill cannot inflate healing.
- Multiple selected lifesteal contributions add together and clamp to a combined ratio of `1.0`.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:life_steal", "parameters": { "amount": 1.0 } }
```

## `bleed_on_hit`

**Category:** `Offensive`

**Purpose:**
Applies `bleed_on_hit` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:bleed_on_hit", "parameters": { "amount": 1.0 } }
```

## `poison_on_hit`

**Category:** `Offensive`

**Purpose:**
Applies `poison_on_hit` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:poison_on_hit", "parameters": { "amount": 1.0 } }
```

## `slow_on_hit`

**Category:** `Offensive`

**Purpose:**
Applies `slow_on_hit` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:slow_on_hit", "parameters": { "amount": 1.0 } }
```

## `knockback_on_hit`

**Category:** `Offensive`

**Purpose:**
Applies `knockback_on_hit` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:knockback_on_hit", "parameters": { "amount": 1.0 } }
```

## `armor_break_on_hit`

**Category:** `Offensive`

**Purpose:**
Applies `armor_break_on_hit` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:armor_break_on_hit", "parameters": { "amount": 1.0 } }
```

## `cooldown_burst_attack`

**Category:** `Offensive`

**Purpose:**
Applies `cooldown_burst_attack` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Offensive`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:cooldown_burst_attack", "parameters": { "amount": 1.0 } }
```

### Summon / spawn

## `reinforcement_summon`

**Category:** `Summon / spawn`

**Purpose:**
An engaged mob attempts one reinforcement every 12 seconds by default, up to three successful calls over its lifetime.

**Parameters:**
Exactly one `entity` ID or `entity_tag`. The resolved mob type persists. Spawn checks include game rules, loaded terrain, lighting and mod vetoes. Bosses and recursive summons are excluded.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:reinforcement_summon", "parameters": {"entity": "minecraft:husk"}}
```

## `summon_cooldown`

**Category:** `Summon / spawn`

**Purpose:**
Sets the interval for `reinforcement_summon` in the same named mutation. Failed attempts wait before retrying.

**Parameters:**
`seconds` from 1 through 3600.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:summon_cooldown", "parameters": {"seconds": 12}}
```

## `summon_cap`

**Category:** `Summon / spawn`

**Purpose:**
Limits successful reinforcements over the caster's lifetime. Requires `reinforcement_summon` in the same named mutation.

**Parameters:**
Integer `max` from 1 through 16.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:summon_cap", "parameters": {"max": 3}}
```

## `summon_entity_table`

**Category:** `Summon / spawn`

**Purpose:**
Applies `summon_entity_table` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Summon / spawn`-focused preset compositions.

**Parameters:**
- Intended shape: `table` (`Identifier`) and/or weighted summon entries.
- **Schema status:** Initial design target; final table schema is not implemented yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:summon_entity_table", "parameters": { "table": "worldawakened:default_reinforcements" } }
```

## `death_spawn`

**Category:** `Summon / spawn`

**Purpose:**
On death, attempts one extra mob independently of the reinforcement cap.

**Parameters:**
Exactly one `entity` ID or `entity_tag`. The resolved mob type persists. Spawn checks include game rules, loaded terrain, lighting and mod vetoes. Bosses and recursive summons are excluded.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:death_spawn", "parameters": {"entity": "minecraft:husk"}}
```

## `phase_spawn`

**Category:** `Summon / spawn`

**Purpose:**
Applies `phase_spawn` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Summon / spawn`-focused preset compositions.

**Parameters:**
- Intended shape: summon target (`entity` or `entity_tag`) plus phase/trigger fields.
- **Schema status:** Initial design target; not finalized in current implementation.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:phase_spawn", "parameters": { "entity_tag": "minecraft:skeletons", "phase": "enraged" } }
```

### Mobility

## `burst_movement`

**Category:** `Mobility`

**Purpose:**
Pushes a grounded mob horizontally toward a visible target 3 to 12 blocks away, within two blocks vertically. Cooldown is 80 ticks.

**Parameters:**
Positive `amount` up to 2.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:burst_movement", "parameters": {"amount": 0.6}}
```

## `short_dash`

**Category:** `Mobility`

**Purpose:**
Applies `short_dash` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Mobility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:short_dash", "parameters": { "amount": 1.0 } }
```

## `teleport_step`

**Category:** `Mobility`

**Purpose:**
Applies `teleport_step` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Mobility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:teleport_step", "parameters": { "amount": 1.0 } }
```

## `jump_boost_behavior`

**Category:** `Mobility`

**Purpose:**
Applies `jump_boost_behavior` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Mobility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:jump_boost_behavior", "parameters": { "amount": 1.0 } }
```

## `water_chase_behavior`

**Category:** `Mobility`

**Purpose:**
Applies `water_chase_behavior` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Mobility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:water_chase_behavior", "parameters": { "amount": 1.0 } }
```

### Projectile / ranged

## `projectile_modifier`

**Category:** `Projectile / ranged`

**Purpose:**
Increases outgoing damage tagged `#minecraft:is_projectile`. The mob must already have a ranged attack.

**Parameters:**
Optional positive `amount` up to 2, default 0.25. The only supported `mode` is `default`.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:projectile_modifier", "parameters": {"amount": 0.25}}
```

## `projectile_split`

**Category:** `Projectile / ranged`

**Purpose:**
Applies `projectile_split` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Projectile / ranged`-focused preset compositions.

**Parameters:**
- `count` (integer, expected `>= 2` for split behavior).
- Optional spread/angle keys are component-specific.
- Initial design target: exact spread schema is not finalized yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:projectile_split", "parameters": { "count": 2 } }
```

## `projectile_status_payload`

**Category:** `Projectile / ranged`

**Purpose:**
Applies `projectile_status_payload` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Projectile / ranged`-focused preset compositions.

**Parameters:**
- `effect` (`namespace:path` string, non-blank).
- Optional duration/amplifier keys are component-specific.
- Initial design target: duration/amplifier fields are not final yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:projectile_status_payload", "parameters": { "effect": "minecraft:slowness" } }
```

## `projectile_velocity_bonus`

**Category:** `Projectile / ranged`

**Purpose:**
Applies `projectile_velocity_bonus` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Projectile / ranged`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:projectile_velocity_bonus", "parameters": { "amount": 1.0 } }
```

## `projectile_tracking_partial`

**Category:** `Projectile / ranged`

**Purpose:**
Applies `projectile_tracking_partial` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Projectile / ranged`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:projectile_tracking_partial", "parameters": { "amount": 1.0 } }
```

### Elemental

## `fire_package`

**Category:** `Elemental`

**Purpose:**
Ignites a surviving target for three seconds on a successful hit.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:fire_package"}
```

## `frost_package`

**Category:** `Elemental`

**Purpose:**
Applies Slowness II for three seconds on a successful hit.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:frost_package"}
```

## `lightning_package`

**Category:** `Elemental`

**Purpose:**
Adds two points of damage and electrical sparks. Spawns no lightning entity.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:lightning_package"}
```

## `poison_package`

**Category:** `Elemental`

**Purpose:**
Applies Poison I for four seconds on a successful hit.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:poison_package"}
```

## `void_package`

**Category:** `Elemental`

**Purpose:**
Applies `void_package` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Elemental`-focused preset compositions.

**Parameters:**
- No required parameters in current validators.
- Planned schema may add optional tuning keys; treat this as non-final.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:void_package" }
```

### Aura / retaliation / death

## `damage_aura`

**Category:** `Aura / retaliation / death`

**Purpose:**
Every 40 ticks an aggressive mob warns up to eight visible players within three blocks. After 12 ticks only those still eligible, visible and in range take damage.

**Parameters:**
Positive `amount` up to 20.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:damage_aura", "parameters": {"amount": 2}}
```

## `slow_aura`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `slow_aura` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:slow_aura", "parameters": { "amount": 1.0 } }
```

## `fear_aura`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `fear_aura` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:fear_aura", "parameters": { "amount": 1.0 } }
```

## `healing_suppression_aura`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `healing_suppression_aura` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:healing_suppression_aura", "parameters": { "amount": 1.0 } }
```

## `ally_buff_aura`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `ally_buff_aura` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:ally_buff_aura", "parameters": { "amount": 1.0 } }
```

## `death_explosion`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `death_explosion` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (explosion power greater than `0` and at most `8`).
- The explosion is server-side, damages entities, does not damage blocks, triggers once, and suppresses synchronous death-explosion chains.
- If selected mutators contribute more than one death explosion, the strongest power wins.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:death_explosion", "parameters": { "amount": 1.0 } }
```

## `death_cloud`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `death_cloud` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:death_cloud", "parameters": { "amount": 1.0 } }
```

## `retaliation_thorns`

**Category:** `Aura / retaliation / death`

**Purpose:**
Returns damage to the attacker after a successful direct melee hit. Reactive damage cannot trigger another retaliation.

**Parameters:**
Positive `amount` up to 20.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:retaliation_thorns", "parameters": {"amount": 2}}
```

## `retaliation_burst`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `retaliation_burst` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:retaliation_burst", "parameters": { "amount": 1.0 } }
```

## `revenge_enrage`

**Category:** `Aura / retaliation / death`

**Purpose:**
Applies `revenge_enrage` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Aura / retaliation / death`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:revenge_enrage", "parameters": { "amount": 1.0 } }
```

### Presentation

## `nameplate_style`

**Category:** `Presentation`

**Purpose:**
Applies `nameplate_style` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Presentation`-focused preset compositions.

**Parameters:**
- Exactly one of:
  - `particle` (`Identifier`) for a registered simple particle type such as `minecraft:flame`
  - `effect` (`Identifier`) for a registered mob effect visual such as `minecraft:strength`
- Optional:
  - `count` (integer, `1..32`)
  - `offset_x` (number, `0..4`)
  - `offset_y` (number, `0..4`)
  - `offset_z` (number, `0..4`)
  - `speed` (number, `0..4`)
  - `interval_ticks` (integer, `1..200`)
- **Schema status:** Initial design target; do not assume final key set yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:nameplate_style", "parameters": { "style": "default" } }
```

## `glow_style`

**Category:** `Presentation`

**Purpose:**
Applies `glow_style` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Primary mutation readability tell using a silhouette outline that stays separate from the base mob texture.
- Works across irregular models (for example spiders) without custom art assets.
- Combine with `effect_particles` or `ambient_particles` when a mutation needs additional authored visual flavor.

**Parameters:**
- `color` (`string`, optional): hex RGB in `#RRGGBB` form. Default `#66ff66`.
- `brightness` (`number`, optional): outline brightness scale range `0.0..1.0`. Default `1.0`.
- `see_through_walls` (`boolean`, optional): default `false`.
- `pulse` (`boolean`, optional): default `false`.
- `pulse_speed` (`number`, optional): range `0.25..3.0`. Default `1.0`.
- `pulse_strength` (`number`, optional): range `0.05..0.35`. Default `0.12`.
- Unsupported/unknown fields fail validation.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.
- Rendering uses the WA-owned custom outline pass (not vanilla status glowing).
- `brightness` scales the outline color intensity and is clamped to `0.0..1.0` at parse/runtime.
- `see_through_walls=true` is opt-in; default behavior respects occlusion.
- Pulse modulates outline alpha gently and does not strobe.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{
  "type": "worldawakened:glow_style",
  "parameters": {
    "color": "#66ff66",
    "brightness": 0.9,
    "see_through_walls": false,
    "pulse": true,
    "pulse_speed": 1.2,
    "pulse_strength": 0.2
  }
}
```

## `effect_particles`

**Category:** `Presentation`

**Purpose:**
Applies `effect_particles` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Reuse the vanilla particle look of a mob effect without applying the gameplay effect.
- Use as the simple recommended path for mutation visuals that should read like potion/status energy.
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Presentation`-focused preset compositions.

**Parameters:**
- `effect_type` (`Identifier`, required): registered vanilla mob-effect ID used only for the particle visual.
- `color` (`string`, optional): hex RGB in `#RRGGBB` form. When present, overrides the default effect particle color.
- `count` (`integer`, optional): particle count per emission tick. Range `1..32`. Default `4`.
- `interval_ticks` (`integer`, optional): emission cadence in ticks. Range `1..200`. Default `12`.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.
- `effect_particles` does not apply the real mob effect.
- `effect_particles` uses standard mob-effect particle mode (`ambient=false`, `visible=true`, `showIcon=false`) for stronger visibility.
- `effect_particles` does not support `particle`, `offset_x`, `offset_y`, `offset_z`, or `speed`; use `ambient_particles` for the advanced emitter path.

**Compatibility Notes:**
- Duplicate entries are currently allowed; keep particle stacks intentional.

**Example Snippet:**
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

## `ambient_particles`

**Category:** `Presentation`

**Purpose:**
Applies `ambient_particles` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Emit direct simple particles such as `minecraft:flame` or `minecraft:smoke`.
- Use as the advanced/flexible emitter path when you want custom spread, density, or cadence.
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Presentation`-focused preset compositions.

**Parameters:**
- `particle` (`Identifier`, required): registered simple particle type ID.
- `color` (`string`, optional): hex RGB in `#RRGGBB` form; used by particles requiring color data (for example `minecraft:dust`).
- `size` (`number`, optional): particle scale for particles requiring size data (for example `minecraft:dust`). Range `0.01..4.0`. Default `1.0`.
- `count` (`integer`, optional): particle count per emission tick. Range `1..32`. Default `4`.
- `offset_x` (`number`, optional): horizontal spread on the X axis. Range `0..4`. Default `0.25`.
- `offset_y` (`number`, optional): vertical spread. Range `0..4`. Default `0.40`.
- `offset_z` (`number`, optional): horizontal spread on the Z axis. Range `0..4`. Default `0.25`.
- `speed` (`number`, optional): particle speed argument. Range `0..4`. Default `0.01`.
- `interval_ticks` (`integer`, optional): emission cadence in ticks. Range `1..200`. Default `12`.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.
- `ambient_particles` accepts only raw simple particle emission fields.
- `ambient_particles` supports data-bearing `minecraft:dust` with optional `color`/`size`; when omitted it uses vanilla dust defaults (redstone red, size `1.0`).
- For non-dust particles, `color` and `size` are accepted and ignored safely.
- `ambient_particles` does not support `effect_type`; use `effect_particles` for vanilla mob-effect visuals.

**Compatibility Notes:**
- Duplicate entries are currently allowed; each resolved emitter stacks independently.

**Example Snippet:**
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

## `ambient_sound_loop`

**Category:** `Presentation`

**Purpose:**
Applies `ambient_sound_loop` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Presentation`-focused preset compositions.

**Parameters:**
- Intended keys: `sound` (`Identifier`) with optional `volume`/`pitch`.
- **Schema status:** Initial design target.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:ambient_sound_loop", "parameters": { "sound": "minecraft:entity.zombie.ambient" } }
```

## `spawn_announcement_style`

**Category:** `Presentation`

**Purpose:**
Applies `spawn_announcement_style` behavior to a named mutation definition in `mob_mutators`.

**Typical Uses:**
- Combine into named elite archetypes, invasion variants, or boss-adjacent mutation presets.
- Fits `Presentation`-focused preset compositions.

**Parameters:**
- Intended style keys such as `style`, `color`, and presentation toggles.
- **Schema status:** Initial design target; do not assume final key set yet.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:spawn_announcement_style", "parameters": { "style": "default" } }
```

## 4. Ascension Components
Ascension components are reusable permanent player-benefit packages used inside named ascension reward definitions.
A reward may combine multiple compatible components.
Live effects are reconciled from saved chosen reward definitions.

Ascension suppression metadata (v1):
- reward-level suppression is always allowed
- component-level suppression requires both:
  - component type metadata support in the registry
  - authored component metadata support (`suppressible_individually` / `suppression_policy`)
- component-level suppression policies (`independent` / `grouped`) require `suppressible_individually=true`
- grouped suppression requires `suppression_policy=grouped` plus a shared `suppression_group`
- grouped suppression resolves and applies as all-linked-components together
- invalid partial suppression states are rejected

### Core stats

## `attribute_modifier`

**Status** implemented for Ascension rewards. Add as many compatible entries as the reward permits. Each enabled entry uses its own reward index for ownership and optional suppression.

```json
{
  "type": "worldawakened:attribute_modifier",
  "parameters": {
    "attribute": "minecraft:block_interaction_range",
    "operation": "add_multiplied_total",
    "amount": 0.1,
    "format": "percent",
    "label": "my_pack.reach"
  },
  "suppressible_individually": true,
  "suppression_policy": "independent"
}
```

Supply a registered `attribute` ID and finite nonzero `amount`. Signed values are allowed. Optional `operation` defaults to `add_value`. Use `add_multiplied_base` for a fraction of the subtotal after additions or `add_multiplied_total` for a multiplicative factor of one plus the amount. Optional `format` accepts `flat` or `percent`. The default is flat for additions and percent for multipliers. Optional `label` is a client language key, such as `"my_pack.reach": "Building reach"`. Omitting it uses the attribute translation. Missing translations fall back to a readable name.

See [examples and migration](DATAPACK_AUTHORING.md#registered-player-attributes).

## `max_health_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `max_health_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:max_health_bonus", "parameters": { "amount": 1.0 } }
```

## `armor_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `armor_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:armor_bonus", "parameters": { "amount": 1.0 } }
```

## `armor_toughness_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `armor_toughness_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:armor_toughness_bonus", "parameters": { "amount": 1.0 } }
```

## `attack_damage_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `attack_damage_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:attack_damage_bonus", "parameters": { "amount": 1.0 } }
```

## `movement_speed_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `movement_speed_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:movement_speed_bonus", "parameters": { "amount": 1.0 } }
```

## `knockback_resistance_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `knockback_resistance_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:knockback_resistance_bonus", "parameters": { "amount": 1.0 } }
```

## `luck_bonus`

**Category:** `Core stats`

**Purpose:**
Applies `luck_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Core stats`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.

**Example Snippet:**
```json
{ "type": "worldawakened:luck_bonus", "parameters": { "amount": 1.0 } }
```

### Survival / mitigation

## `fire_resistance_passive`

**Category:** `Survival / mitigation`

**Purpose:**
Applies `fire_resistance_passive` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Survival / mitigation`-focused preset compositions.

**Parameters:**
- No required parameters in current validators.

**Runtime Notes:**
- Implemented through a WA-owned server runtime carrier keyed by a stable WA-owned source key.
- Reconcile may refresh or remove this carrier without touching shared vanilla or other-mod effect slots.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.
- Current live reconciliation routes this component through a WA-owned runtime carrier that blocks fire-tagged incoming damage without touching shared vanilla/modded effect state.

**Example Snippet:**
```json
{ "type": "worldawakened:fire_resistance_passive" }
```

## `fall_damage_reduction`

**Category:** `Survival / mitigation`

**Purpose:**
Reduces damage tagged `#minecraft:is_fall` after typed resistance.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:fall_damage_reduction", "parameters": {"amount": 0.25}}
```

## `debuff_resistance`

**Category:** `Survival / mitigation`

**Purpose:**
Rolls once per incoming harmful effect to reject it before application.

**Parameters:**
Chance `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:debuff_resistance", "parameters": {"amount": 0.25}}
```

## `damage_type_resistance`

**Category:** `Survival / mitigation`

**Purpose:**
Reduces matching incoming damage. Damage that bypasses invulnerability is excluded.

**Parameters:**
A registered `damage_type` ID or #tag. Optional `amount` above zero through 1, default 0.25.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:damage_type_resistance", "parameters": {"damage_type": "#minecraft:is_fire", "amount": 0.25}}
```

## `healing_efficiency_bonus`

**Category:** `Survival / mitigation`

**Purpose:**
Increases healing received. A value of 0.25 adds 25%.

**Parameters:**
Positive `amount` up to 10.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:healing_efficiency_bonus", "parameters": {"amount": 0.25}}
```

## `extra_revival_buffer`

**Category:** `Survival / mitigation`

**Purpose:**
Adds health points to a successful death-protection item revival. A totem is still consumed normally.

**Parameters:**
Positive `amount` up to 20.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:extra_revival_buffer", "parameters": {"amount": 4}}
```

## `environmental_resistance`

**Category:** `Survival / mitigation`

**Purpose:**
Applies `environmental_resistance` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Survival / mitigation`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:environmental_resistance", "parameters": { "amount": 1.0 } }
```

### Mobility / utility

## `step_height_bonus`

**Category:** `Mobility / utility`

**Purpose:**
Adds blocks to step height.

**Parameters:**
Positive `amount` up to 4.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:step_height_bonus", "parameters": {"amount": 0.5}}
```

## `sprint_efficiency`

**Category:** `Mobility / utility`

**Purpose:**
Reduces exhaustion from sprint distance and sprint jumps. Other hunger costs stay unchanged.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:sprint_efficiency", "parameters": {"amount": 0.25}}
```

## `jump_bonus`

**Category:** `Mobility / utility`

**Purpose:**
Adds to the jump strength attribute in native units.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:jump_bonus", "parameters": {"amount": 0.1}}
```

## `water_mobility_bonus`

**Category:** `Mobility / utility`

**Purpose:**
Adds to water movement efficiency, subject to the native attribute limit.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:water_mobility_bonus", "parameters": {"amount": 0.25}}
```

## `night_vision_passive`

**Category:** `Mobility / utility`

**Purpose:**
Applies `night_vision_passive` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Mobility / utility`-focused preset compositions.

**Parameters:**
- No required parameters in current validators.

**Runtime Notes:**
- Implemented through a WA-owned client visual carrier keyed by a stable WA-owned source key and synced to the owning client.
- Uses a WA-owned lightmap-backed night-vision scale path plus the matching fog-color lift instead of injecting the vanilla `NIGHT_VISION` mob effect.
- Yields when the client already has real vanilla/modded `NIGHT_VISION` so the WA-owned carrier does not double-stack the viewport path and instead reuses the vanilla lightmap scale.

**Defaults / Notes:**
- **Status:** `implemented`.
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**
- Duplicates are rejected unless the component type explicitly allows duplicates.
- Current live reconciliation applies this component through a WA-owned client visual carrier and lightmap hook rather than the shared vanilla `NIGHT_VISION` effect slot.

**Example Snippet:**
```json
{ "type": "worldawakened:night_vision_passive" }
```

## `hostile_wall_sense`

**Category:** `Mobility / utility`

**Purpose:**
Shows nearby non-allied hostile mobs in red through walls. Only the owner sees the outline.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:hostile_wall_sense"}
```

## `loot_detection`

**Category:** `Mobility / utility`

**Purpose:**
Points to the nearest unopened loot-table container within 12 blocks. Does not reveal contents or roll the loot table.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:loot_detection"}
```

## `structure_detection_hint`

**Category:** `Mobility / utility`

**Purpose:**
Applies `structure_detection_hint` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Mobility / utility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:structure_detection_hint", "parameters": { "amount": 1.0 } }
```

### Combat

## `crit_bonus`

**Category:** `Combat`

**Purpose:**
Adds to the damage multiplier of a successful melee critical hit. A 0.25 bonus raises 1.5 to 1.75.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:crit_bonus", "parameters": {"amount": 0.25}}
```

## `attack_reach_bonus`

**Category:** `Combat`

**Purpose:**
Adds blocks to normal entity interaction range, including attacks. Explicit item attack ranges may override it.

**Parameters:**
Positive `amount` up to 6.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:attack_reach_bonus", "parameters": {"amount": 0.5}}
```

## `on_hit_effect_passive`

**Category:** `Combat`

**Purpose:**
Applies a registered effect on a melee, mace or projectile hit that takes health.

**Parameters:**
Required `effect` ID. Optional `chance` above zero through 1 (default 1), `duration_ticks` 1 to 12000 (default 100), `amplifier` 0 to 255 (default 0, at most 8 for instant effects).

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:on_hit_effect_passive", "parameters": {"effect": "minecraft:slowness", "duration_ticks": 60, "chance": 0.25}}
```

## `life_steal_minor`

**Category:** `Combat`

**Purpose:**
Heals a fraction of actual health damage dealt on a melee, mace or projectile hit. Overkill is excluded.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:life_steal_minor", "parameters": {"amount": 0.05}}
```

## `execution_bonus`

**Category:** `Combat`

**Purpose:**
Applies `execution_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Combat`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:execution_bonus", "parameters": { "amount": 1.0 } }
```

## `cooldown_reduction_minor`

**Category:** `Combat`

**Purpose:**
Applies `cooldown_reduction_minor` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Combat`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:cooldown_reduction_minor", "parameters": { "amount": 1.0 } }
```

## `projectile_bonus`

**Category:** `Combat`

**Purpose:**
Applies `projectile_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Combat`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:projectile_bonus", "parameters": { "amount": 1.0 } }
```

## `elemental_affinity`

**Category:** `Combat`

**Purpose:**
Applies `elemental_affinity` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Combat`-focused preset compositions.

**Parameters:**
- Intended keys: `element` plus optional scalar tuning.
- **Schema status:** Initial design target.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:elemental_affinity", "parameters": { "element": "fire" } }
```

### Progression / rewards

## `xp_gain_bonus`

**Category:** `Progression / rewards`

**Purpose:**
Scales positive experience point grants. Fractional points carry until reward reconciliation.

**Parameters:**
Positive `amount` up to 10.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:xp_gain_bonus", "parameters": {"amount": 0.1}}
```

## `loot_quality_bonus`

**Category:** `Progression / rewards`

**Purpose:**
Raises the chance of an additive World Awakened item reward for the killer or chest opener. A bonus of 0.25 changes a 20% chance to 25%.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:loot_quality_bonus", "parameters": {"amount": 0.25}}
```

## `invasion_reward_bonus`

**Category:** `Progression / rewards`

**Purpose:**
During active pressure, raises the eligible killer's additive item chance and positive kill XP. No timeout or warning payout.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:invasion_reward_bonus", "parameters": {"amount": 0.25}}
```

## `mutation_resistance_bonus`

**Category:** `Progression / rewards`

**Purpose:**
Reduces incoming damage attributed to mutated mobs, including projectiles.

**Parameters:**
Fraction `amount` above zero through 1.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:mutation_resistance_bonus", "parameters": {"amount": 0.25}}
```

## `boss_reward_bonus`

**Category:** `Progression / rewards`

**Purpose:**
Applies `boss_reward_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Progression / rewards`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:boss_reward_bonus", "parameters": { "amount": 1.0 } }
```

### World/event utility

## `invasion_warning_bonus`

**Category:** `World/event utility`

**Purpose:**
Applies `invasion_warning_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `World/event utility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:invasion_warning_bonus", "parameters": { "amount": 1.0 } }
```

## `elite_detection`

**Category:** `World/event utility`

**Purpose:**
Outlines nearby mutated mobs in gold. Gold takes priority over the red hostile outline.

**Parameters:**
No parameters.

**Status:** `implemented`

**Example Snippet:**
```json
{"type": "worldawakened:elite_detection"}
```

## `rare_drop_ping`

**Category:** `World/event utility`

**Purpose:**
Applies `rare_drop_ping` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `World/event utility`-focused preset compositions.

**Parameters:**
- No required parameters in current validators.
- Planned schema may add optional tuning keys; treat this as non-final.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:rare_drop_ping" }
```

## `exploration_reward_bonus`

**Category:** `World/event utility`

**Purpose:**
Applies `exploration_reward_bonus` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `World/event utility`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:exploration_reward_bonus", "parameters": { "amount": 1.0 } }
```

### Optional later support

## `ally_minor_aura`

**Category:** `Optional later support`

**Purpose:**
Applies `ally_minor_aura` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Optional later support`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:ally_minor_aura", "parameters": { "amount": 1.0 } }
```

## `shared_detection_aura`

**Category:** `Optional later support`

**Purpose:**
Applies `shared_detection_aura` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Optional later support`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:shared_detection_aura", "parameters": { "amount": 1.0 } }
```

## `support_healing_aura`

**Category:** `Optional later support`

**Purpose:**
Applies `support_healing_aura` behavior to a named ascension reward definition in `ascension_rewards`.

**Typical Uses:**
- Combine into permanent player reward identities selected through ascension offers.
- Fits `Optional later support`-focused preset compositions.

**Parameters:**
- `amount` (number).
- Flat additive scalar unless component-specific behavior states otherwise.
- Initial design target: may gain explicit bounds or extra keys when implemented.

**Defaults / Notes:**
- **Status:** `planned` (initial design target).
- Component entry defaults: `enabled=true`, `priority=0`, `parameters={}`.
- Component-level conditions/conflicts use `conditions`, `exclusions`, and `conflicts_with` in current v1 codecs.

**Compatibility Notes:**

**Example Snippet:**
```json
{ "type": "worldawakened:support_healing_aura", "parameters": { "amount": 1.0 } }
```

## 5. Component Parameter Conventions
- Use flat values for additive fields (`amount`) and multiplicative fields for multipliers (`multiplier`).
- Keep unit names explicit (`seconds`, `count`, `max`, `range_blocks`).
- Prefer `seconds` for durations/cooldowns unless a component explicitly documents ticks.
- Treat range values as block units unless a component says otherwise.
- Use canonical IDs for entity/effect/damage-type references (`namespace:path`).
- Keep booleans explicit and single-purpose.
- Define min/max bounds in validators when adding new numeric parameters.
- Prefer descriptive parameter names over shorthand.

## 6. Validation and Error Behavior
- Unknown component type -> validation error.
- Missing required parameter -> validation error.
- Invalid parameter type/value -> validation error.
- Impossible parameter combination -> validation error.
- Incompatible component combination -> validation error.
- Missing required companion component -> validation error.
- Forbidden companion component present -> validation error.
- Forbidden duplicate policy violation -> validation error.
- `max_instances` exceeded -> validation error.
- Explicit conflict or stacking-group overflow -> validation error.
- Empty components array -> validation error.
- Invalid authored definition disables that object, not unrelated systems.

Recommended error code families:
- `WA_MUTATION_COMPONENT_INVALID`
- `WA_MUTATION_COMPONENT_PARAM_INVALID`
- `WA_MUTATION_COMPONENT_CONFLICT`
- `WA_MUTATION_COMPOSITION_EMPTY`
- `WA_ASCENSION_COMPONENT_INVALID`
- `WA_ASCENSION_COMPONENT_PARAM_INVALID`
- `WA_ASCENSION_COMPONENT_CONFLICT`
- `WA_ASCENSION_COMPOSITION_EMPTY`
- `WA_ASC_COMPONENT_NOT_SUPPRESSIBLE`
- `WA_ASC_SUPPRESSION_GROUP_REQUIRED`
- `WA_ASC_SUPPRESSION_INVALID_PARTIAL`

Current implementation note:
- Runtime diagnostics currently use shared component codes such as `WA_COMPONENT_TYPE_UNKNOWN`, `WA_COMPONENT_PARAMETERS_INVALID`, `WA_COMPONENT_COMPOSITION_INVALID`, and `WA_COMPONENT_ARRAY_EMPTY`.
- Keep this reference aligned with real codec/validator behavior and shipped external example-pack content.

## 7. Built-In Preset Examples
Built-in presets are authored datapack compositions, not privileged code-only identities.

Mutation preset examples:
- `juggernaut_preset` -> `max_health_multiplier` + `armor_bonus` + `knockback_resistance_bonus` + `movement_speed_bonus` (shipped external example-pack content).
- `summoner_preset` -> `reinforcement_summon` + `summon_cooldown` + `summon_cap` + `max_health_bonus` (shipped external example-pack content).
- `hunter_preset` -> `wall_sense` + `target_range_bonus` + `pursuit_speed_boost` (conceptual example).
- `unyielding_hunter` -> `max_health_bonus` + `debuff_resistance` + `wall_sense` (conceptual mutation example).
- `summoner_juggernaut` -> `reinforcement_summon` + `summon_cooldown` + `max_health_multiplier` + `armor_bonus` (conceptual hybrid example).

Ascension preset examples:
- `ember_blood` -> `armor_toughness_bonus` + `attack_damage_bonus` + `fire_resistance_passive` + `healing_efficiency_bonus` (shipped external example-pack content).
- `grave_stride` -> `movement_speed_bonus` + `step_height_bonus` + `night_vision_passive` + `fall_damage_reduction` + `knockback_resistance_bonus` (shipped external example-pack content).
- `predator_sense` -> `hostile_wall_sense` + `loot_detection` + `crit_bonus` (conceptual example).
- `unyielding_will` -> `extra_revival_buffer` + `debuff_resistance` + `mutation_resistance_bonus` (conceptual example).

## 8. Contributor Update Rules
- Update this document in the same change whenever component IDs or schemas change.
- Keep status explicit for every component entry using shared taxonomy labels (`implemented`, `planned`, `reserved`, `deprecated`).
- Keep status labels synchronized with `docs/WEB_AUTHORING_TOOL_SPEC.md` feature-marker expectations.
- Keep composition semantics aligned with shared framework contracts in `docs/SPECIFICATION.md`.
- Keep examples aligned with real codecs, validators, and external example-pack content.
- Do not reintroduce hardcoded preset assumptions in this reference.
- Keep this file as practical authoring documentation, not speculative wishlist text.


## Mutation scaling and penetration

All built-in mutation components accept ordered `parameters.stage_overrides` for existing numeric fields. See [stage-scaled mutations](DATAPACK_AUTHORING.md#stage-scaled-mutations) for complete examples. The component validator checks the base and each resolved row. Scaling is independent of component priority and power.

| Implemented mob component | Parameters and behaviour |
| --- | --- |
| `worldawakened:attribute_modifier` | Registered `attribute` ID, finite `amount` and optional `operation` of `add_value` (default), `add_multiplied_base` or `add_multiplied_total`. Repeatable. Use 0.2 for a 20% multiplier bonus. An unknown ID invalidates the definition. Mobs lacking the attribute skip that component. |
| `worldawakened:armor_penetration` | `amount` greater than 0 and at most 1. Bypasses that fraction of damage prevented by armour. |
| `worldawakened:protection_penetration` | Same range. Applies to the enchantment reduction step, including protection enchantments. |

Penetration affects damage attributed to the mob. Contributions add separately up to 1 per reduction type. If armour would prevent 8 damage, 0.25 armour penetration restores 2 damage before subsequent reductions. Neither component requires an attribute provider.

## Reactive mutation moves

These server components retain the authored mutation identity. All values are resolved when applied and saved on the mob. Attacks only start while a living target is in range. Pending warnings end when the source dies, unloads or loses its valid target. These components leave terrain intact.

### Charged strike

```json
{"type":"worldawakened:charged_strike","parameters":{"range":20,"warning_ticks":30,"radius":2,"damage":6,"cooldown_ticks":100,"shared_pause_ticks":40}}
```

Electric sparks mark a fixed target position. Damage follows the warning, with a collider trace to each victim. Nearby sources within 32 blocks share a pause. At release, a vanilla lightning bolt visual strikes the locked position. The client plays vanilla thunder and impact sounds when the bolt appears. A quiet, higher-pitched lightning impact sound plays once when the warning ring appears. WA applies the configured damage separately, with no ignition or terrain effects.

### Flaring ring

```json
{"type":"worldawakened:flaring_ring","parameters":{"warning_ticks":30,"expansion_speed":0.15,"radius":5,"thickness":0.3,"damage":6,"cooldown_ticks":100,"shared_pause_ticks":60}}
```

The source stops navigation during the pulse. A small flame ring forms for 30 ticks, then expands at 0.15 blocks per tick to radius 5. Its narrow moving edge damages each player once. Flame particles expire after two client ticks so the area behind the edge clears as it moves. A lower-pitched Blaze shoot cue plays when the warning appears. The edge then plays the vanilla Blaze shoot sound on release and every five ticks while advancing. Players whose feet are more than 0.35 blocks above the ground edge are clear. Ground traces follow steps within one block of the original elevation. Walls, missing support, unloaded chunks and larger elevation changes block propagation. Damage uses the same ground trace as particles. Neighbouring Flaring sources share a pause independently from Charged. Expansion speed is limited to 0.25 blocks per tick. Thickness is 0.1 to 0.5 blocks. The editor exposes all Flaring settings.

### Barbed volley

```json
{
  "type": "worldawakened:barbed_volley",
  "parameters": {
    "range": 16,
    "warning_ticks": 40,
    "spread_degrees": 15,
    "projectile_speed": 0.45,
    "damage": 6,
    "cooldown_ticks": 100,
    "shared_pause_ticks": 40
  },
  "power_contribution": 0
}
```

Status: `implemented`. The first half of the warning shows three pointed dripstone spikes orbiting the combat source. The second half points them along a fixed fan aimed at the target's body at lock time. The target can then sidestep or take cover. On release the spikes travel straight, with swept block and victim collision checks. A victim can take damage only once across the entire volley, including overlapping spikes at point-blank range. Each spike stops at solid collision shapes. No terrain changes, server dropped items or recoverable dripstone are created.

| Parameter | Default | Allowed values |
|---|---:|---|
| `range` | 16 | 1 to 48 blocks; maximum travel and combat start distance |
| `warning_ticks` | 40 | Integer 20 to 12000; half orbit, half locked |
| `spread_degrees` | 15 | 0 to 60 degrees from centre to either side |
| `projectile_speed` | 0.45 | 0.05 to 2 blocks per tick |
| `damage` | 6 | 1 to 100 per victim per volley, before normal defenses |
| `cooldown_ticks` | 100 | Integer 1 to 12000 after reserved flight duration |
| `shared_pause_ticks` | 40 | Integer 0 to 12000 after reserved flight duration |

Sources within 32 blocks share the warning, maximum flight duration and additional pause. A bone block break cue starts the warning. The source stops navigation during the warning. Teleport events, death and unload cancel the attack and visuals. Discontinuous movement over two blocks per tick also cancels an unreleased volley. Late observers receive current server samples. Saved cooldowns remain in force after reload; interrupted attacks do not resume.

The mutation editor exposes all seven parameters. Keep the authored mutation ID when replacing its components so Field Notes still identifies the same mutation. The former `barbed_guard` component is removed and rejected as unknown. Saved guard deadlines and passive-retaliation suppression have no runtime authority. Generic `retaliation_thorns` remains independent and should be omitted when authoring a volley-only move.

### Replication

```json
{"type":"worldawakened:replication","parameters":{"warning_threshold":0.5,"copy_count":2,"size":0.55,"health_fraction":0.35,"mutation_chance":1}}
```

At half health the source emits one violet Witch particle puff. The vanilla Evoker prepare-summon sound plays once at the source when at least one copy spawns. Death creates up to two fresh mobs of the source species, copying equipment but no mutation state. Size and base maximum health are reduced. Omit mutation_chance to use the eligible pool's summoned chance. Each replica enters the normal mutation pipeline once. Mutations containing replication or death_spawn are excluded. A saved replica marker independently prevents replication and suppresses equipment drops, loot and XP. Replicas carry no encounter provenance. Copies retain their species' ordinary behaviour, subject to the mob implementation. Placement and spawn permission checks can reduce the count. A local limit of 16 replicas within 16 blocks bounds creation.

Replica-specific chance still composes with the existing global mutation frequency multiplier. Use a narrow pool with only Barbed and Replicating and set the multiplier to 1 when checking a guaranteed roll.

### Verification status

The dedicated GameTest fixture under dev_tests/reactive verifies equipped Vindicator, Evoker and zombie copies, reduced size and health, ground traversal blocked by a wall. Its replica permission listener explicitly grants test spawn permission to isolate copy behaviour. The fixture also checks raised-player clearance, grounded-player damage and one hit per Flaring pulse using controlled server actors. Human jump timing, moving ship transforms, visual readability, save/reload and the forced narrow-pool selection scenario still require live verification.

## Multiple mutation outline colours

Each applied glow_style is saved with its mutation ID and component index. Styles sort by that identity, and identical RGB colours share one cycle step. A single distinct colour retains brightness and pulse. Multiple colours hold for 20 ticks and blend over 5 ticks using a smooth transition. Configure mutators.glow_color_hold_ticks (10–200) and mutators.glow_color_transition_ticks (2–40) in the common server TOML. Timings are sent when tracking starts. Rejoin after changing them to refresh existing tracking sessions.

The cycle and pulse use world time, shared by observers in that dimension. Hidden styles are removed before deduplication and blending. A colour behind a wall therefore requires at least one visible participating style that permits walls. No hidden colour can leak through a transition. Detection remains the fallback when no mutation style is visible. Persistent particle emitters are independent.

Give several mutations the same color to identify a shared role without adding repeated steps. For example, these two glow components can appear in different named mutations.

```json
{"type":"worldawakened:glow_style","parameters":{"color":"#66ccff","brightness":0.9,"pulse":true,"see_through_walls":false}}
```

```json
{"type":"worldawakened:glow_style","parameters":{"color":"#66ccff","brightness":1.0,"see_through_walls":true}}
```

Both represent the same role colour. In open view the first style in stable source order supplies its brightness and pulse. Behind a wall only permitted styles contribute. All source entries remain saved, so removing or suppressing one source leaves the others intact. The mob-aware remove and setSuppressed methods also update current tracking clients.

The scalar WA_GLOW_STYLE field is retired. Mobs with saved resolved glow components can rebuild the owned collection from those current-format component snapshots. The scalar alone cannot override the collection.

## Victim bursts for on_hit_effect

Add optional success_particles to on_hit_effect. The burst is emitted only when the normal chance roll passes and Minecraft accepts a new effect or refresh. Rejected, resisted, unchanged weaker effects and components skipped by mutation selection do not emit a success burst. Registered effects supplied by other mods or KubeJS use the same effect resource ID field.

success_particles uses the ambient particle fields particle, count, offset_x, offset_y, offset_z, speed, color and size. Dust supports color as #RRGGBB and size from 0.01 to 4. Counts range from 1 to 32. Spread and speed range from 0 to 4. The optional cooldown_ticks defaults to 10 and ranges from 5 to 200. It is a visual cooldown only, shared per victim across effects and attackers. Refreshes can still apply during the cooldown. No visual deadline is saved with the victim, so reconnecting or reloading the victim resets only that short cosmetic timer.

Frostbound, Slowness II for three seconds:

```json
{
  "type": "worldawakened:on_hit_effect",
  "parameters": {
    "effect": "minecraft:slowness",
    "duration_ticks": 60,
    "amplifier": 1,
    "chance": 1,
    "success_particles": {
      "particle": "minecraft:snowflake",
      "count": 8,
      "offset_x": 0.3,
      "offset_y": 0.4,
      "offset_z": 0.3,
      "speed": 0.03,
      "cooldown_ticks": 10
    }
  }
}
```

When the attacker also has frost_package, an explicit on_hit_effect for minecraft:slowness owns its chance, duration and amplifier. The package's separate Slowness application is skipped. No duplicate component is required.

For Nullbound, use the actual resource ID registered by the pack. This example uses your_pack:attack_reduction as a placeholder. The custom effect defines the 20% attack reduction. WA applies it for four seconds and emits violet dust:

```json
{
  "type": "worldawakened:on_hit_effect",
  "parameters": {
    "effect": "your_pack:attack_reduction",
    "duration_ticks": 80,
    "amplifier": 0,
    "chance": 1,
    "success_particles": {
      "particle": "minecraft:dust",
      "color": "#aa55ff",
      "size": 1.2,
      "count": 10,
      "offset_x": 0.35,
      "offset_y": 0.45,
      "offset_z": 0.35,
      "speed": 0.02,
      "cooldown_ticks": 10
    }
  }
}
```

For Corrupted, replace your_provider:grievous with the installed provider's registered effect ID. This example applies it for five seconds with green dust:

```json
{
  "type": "worldawakened:on_hit_effect",
  "parameters": {
    "effect": "your_provider:grievous",
    "duration_ticks": 100,
    "amplifier": 0,
    "chance": 1,
    "success_particles": {
      "particle": "minecraft:dust",
      "color": "#55cc55",
      "size": 1,
      "count": 10,
      "offset_x": 0.35,
      "offset_y": 0.45,
      "offset_z": 0.35,
      "speed": 0.02,
      "cooldown_ticks": 10
    }
  }
}
```

These custom effects must exist in the server registry when datapacks load. Unknown effect IDs fail validation. The mutation editor's on-hit component settings include Impact particles with a searchable particle selector, spread, count, speed, colour, size and cooldown controls.

Barbed volley verification: the fixture in dev_tests/barbed checks point-blank and ranged damage, post-lock sidestepping, cover, teleport, unload, death and shared pauses. The Minecraft client smoke checked an Enderman with other mobs in an enclosed area, three spike displays, one warning cue and visual cleanup. A stationary connected player took exactly 6 damage; moving sideways after lock avoided the volley. Human reaction timing, a moving crowd and two connected observers remain unverified.
