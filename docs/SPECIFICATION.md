# World Awakened Specification

World Awakened Framework for Minecraft 26.1.2 + NeoForge 26.1.2.126 on Java 25

- Document status: Active implementation spec (Phase 9 work preserved; default gameplay rollout active)
- Last updated: 2026-12-15
- Mod ID: `worldawakened`
- Base package: `net.sprocketgames.worldawakened`

---

## 0. Document Governance

- This file is the primary design and behavior contract for the mod.
- Sections 1 through 20B and 22 through 24 describe the **current contract**. They govern implementation.
- Section 21 and Section 25 are retained implementation history. They explain how the system arrived here, but never override a current-contract section. Deferred ideas belong in [FUTURE_IDEAS.md](FUTURE_IDEAS.md), not alongside active requirements.
- Whenever this spec is expanded or changed, update these files in the same change:
  - [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md) for concrete user datapack format/schema updates
  - [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md) for canonical mutation/ascension component IDs, statuses, and parameter schema details
  - [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md) for shared condition IDs, wrapper semantics, and scope/status metadata
  - [ACTION_REFERENCE.md](ACTION_REFERENCE.md) for shared action IDs, parameter schema notes, and runtime-status metadata
  - [SCOPE_MATRIX.md](SCOPE_MATRIX.md) for shared scope legality and guaranteed-context contracts
  - [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md) for canonical duplicate/conflict/order/budget/no-op resolution semantics
  - [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md) for command/trace/provenance inspection contracts
  - [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md) for scope-indexing, hot-path limits, and performance guardrails
  - [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md) for diagnostic taxonomy and stable code naming
  - [PRESET_CATALOG.md](PRESET_CATALOG.md) when shipped external example-pack presets/templates or their status taxonomy changes
  - [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md) for built-in gameplay and native-editor product direction
  - [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md) for the bundled Standard progression, rates, roster, and delivery-pass boundaries
  - [FUTURE_IDEAS.md](FUTURE_IDEAS.md) when promoting, removing, or reclassifying deferred ideas
  - [FUTURE_ADMIN_UI.md](FUTURE_ADMIN_UI.md) when promoting, removing, or reshaping the deferred in-game/admin runtime UI feature
  - [README.md](../README.md) for high-level goals, status, and roadmap summary
  - [AGENTS.md](../AGENTS.md) for contributor/agent workflow and guardrails
  - [docs/README.md](README.md) for docs set index/read-order and cross-update matrix
- Update rule:
  - Do not merge behavior or contract changes that leave this spec or its linked companion docs stale.
  - Keep this file aligned with implemented runtime behavior, validation behavior, and command/debug surface.
- New implementation work should not proceed on stale documentation when the mismatch is known.
- Maintain the `Last updated` field at the top of this file on spec revisions.
- `docs/FUTURE_IDEAS.md` is a non-normative backlog and does not alter MVP scope unless an idea is promoted into this spec.
- `docs/FUTURE_ADMIN_UI.md` is a superseded historical proposal; active native-editor scope is defined here and in the simplification plan.

---

## 1. Purpose

Build a server-authoritative progression and difficulty framework intended for modpacks.

The framework must:
- define configurable progression stages
- keep stage IDs and names fully data-driven
- react to progression triggers (dimension entry, boss kills, advancements, etc.)
- scale mob stats/behavior/spawn pressure from current progression context
- support a world-scoped operator-controlled global difficulty modifier for World Awakened-owned numeric difficulty outputs
- support an optional bounded challenge modifier layer (player-scoped or world-scoped by policy)
- evolve loot and exploration rewards with progression
- grant permanent player-scoped ascension choices as progression or optional external difficulty scalars rise
- run invasion-style world events with configurable scaling
- auto-detect compatible mods while allowing explicit disable toggles
- support generic modded boss and mob handling through entity IDs, tags, and datapack classification even without dedicated compat modules
- support user-extensible rules through datapacks
- expose optional world-context inputs (for example world day and player distance from spawn) as datapack rule conditions, not primary trigger types
- support Apotheosis World Tiers as an optional condition/scalar input
- provide a playable, conservative built-in difficulty profile through the canonical datapack engine
- provide an incremental native, server-authoritative configuration interface that round-trips the canonical World Awakened datapack/data contract
- keep gameplay logic on server side
- keep balance/content externalized to data files

Non-goals for v1:
- arbitrary user scripting language
- AI behavior scripting editor
- full replacement of vanilla spawning
- retroactive mutation of already-loaded mobs

---

## 2. Product Pillars

1. Data-driven content
- Pack makers define progression content and balancing data.
- Java provides reusable behavior implementations and evaluators.

2. Server authority
- Rule evaluation and progression state changes occur server-side.
- Client receives only minimum data required for UX and debug overlays.

3. Optional integrations
- Integrations are additive and never required to load core mod.
- Missing integrations should degrade cleanly without crashes.

4. Operator control
- TOML config remains final runtime gate for risky/expensive systems.
- Datapacks can express capability, config decides runtime permission.

5. Generic-first compatibility
- Unknown future boss/mob mods must first be supportable through generic entity ID/tag matching and datapack boss classification.
- Dedicated Java compat should only be added when generic data-driven support is insufficient.

---

## 2A. Glossary

- `stage`: a data-defined progression marker used as a logic condition and progression milestone
- `trigger`: an event-driven detector that emits actions or named events when its conditions match
- `rule`: a declarative condition-to-action object evaluated against runtime context
- `mutation definition`: a named datapack-authored mob mutation composed from one or more mutation components
- `mutation component type`: a Java-registered behavior type used inside mutation definitions
- `mutation pool`: a grouped set of mutators and selection rules used to roll entity mutations
- `ascension offer`: a player-facing set of candidate permanent rewards from which exactly one may be chosen
- `ascension reward`: a permanent player-scoped named datapack definition composed from one or more ascension components
- `ascension component type`: a Java-registered behavior type used inside ascension rewards
- `runtime instance identity`: the canonical identity used to track a concrete runtime occurrence of a templated definition, such as a granted ascension offer for one player
- `pressure tier`: an optional external or pack-defined progression scalar that may gate rules or offers but is not a required built-in World Awakened subsystem in v1
- `pressure tier provider`: a runtime integration, pack-defined source, or derived evaluator that exposes a numeric pressure tier to World Awakened
- `external scalar`: any non-stage numeric or tiered context input supplied by integrations, pack logic, or world state and consumed by World Awakened evaluation
- `global difficulty modifier`: a world-scoped operator baseline scalar for World Awakened-owned numeric difficulty outputs
- `challenge modifier`: an optional bounded scalar layer applied on top of baseline scaling according to scope and policy
- `effective difficulty scalar`: the deterministic resolved scalar output returned by the shared scalar provider after combining baseline World Awakened values with global and optional challenge modifiers

---

## 3. Core Design Model

The entire framework centers on **stages**.

A stage is a data-defined progression marker that can be:
- unlocked by triggers, conditions, or integration signals
- referenced by rules and profiles
- optionally hidden from players
- grouped/tiered for progression logic
- configured with display metadata independently from logic identity

Examples:
- `worldawakened:baseline`
- `worldawakened:nether_opened`
- `worldawakened:end_reached`
- `worldawakened:bosses_awakened`
- `worldawakened:apocalypse`

Hard constraints:
- stage IDs are never hardcoded in Java as progression ordering logic
- stage names are not logic keys
- internal references always use stage IDs (`Identifier`)
- progression order is data-defined, not code-defined

### 3A. Content Distribution Rule

World Awakened ships conservative gameplay-active defaults as embedded datapack resources using the same schema exposed to pack authors. The defaults must pass through the normal resource manager, codecs, validation, dependency resolution, compilation, indexing, and runtime services.

External datapacks remain supported. Normal resource-pack precedence applies: an external resource at the same namespace/path replaces the bundled object, while objects at other IDs are additive and participate in the usual deterministic rules. Optional examples may still be distributed as external datapacks.

Java owns:
- component registries
- component validation and composition safety rules
- execution semantics
- reconciliation and application logic
- persistence logic
- debug and introspection behavior

Datapack content, whether bundled or external, owns:
- example mutation definitions
- example ascension reward definitions
- example ascension offers
- example loot profiles where practical
- example invasion profiles where practical
- example pools/rules/stages where appropriate

Default progression mode for newly created native configurations:
- `PER_PLAYER`

Bundled Standard gameplay:
- uses the `worldawakened:defaults/...` ID family
- contains ranked S0-S6 milestone stages, eleven live-safe mutation archetypes, unified ranked pools with optional curated combinations, composed visible mutation names, three personal Ascension offers, additive mutation loot, and three pressure-event profiles
- keeps one final `mutation_chance` gate per eligible natural spawn
- uses `additional_mutation_chance` as a conditional repeated roll after the first mutation and caps every pool explicitly
- excludes bosses, spawner/trial-spawner mobs, unsupported components, wave spawning, terrain edits, and timeout-based invasion rewards
- can be removed as a family with `general.enable_builtin_gameplay=false`
- is specified in [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md); its numerical balance remains provisional until play-tested

Supported operator-facing modes:
- `GLOBAL` / **Per Server**: one shared phase state.
- `PER_PLAYER` / **Per Player**: individual phase state, automatically shared by FTB Teams members when that optional integration is present.
- Progression has exactly two modes: `per_server` and `per_player`.

### 3B. Shared Scope Model (Canonical)

All systems must use the same scope model. Scopes are runtime contracts, not subsystem-local interpretations.

Canonical scopes:
- `world`
- `player`
- `entity`
- `spawn_event`
- `loot`
- `invasion`
- `event_context`

#### Scope Contracts

`world`
- guaranteed runtime objects: server world context, world progression snapshots, world rule/trigger state
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `world`
- persistence domain: world `SavedData`
- missing-context behavior: never requires player/entity; evaluation still fails closed for unavailable optional providers
- intended use: global progression, world scalars, world-wide invasion state

`player`
- guaranteed runtime objects: concrete player + world context
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `player`
- persistence domain: player `SavedData` (plus world state when explicitly world-owned)
- missing-context behavior: if player context is missing, evaluation fails closed and the owning object is treated as non-matching
- intended use: ascension, per-player progression, player challenge modifiers

`entity`
- guaranteed runtime objects: concrete entity + world context; optional player source context
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `entity`
- persistence domain: world state and ephemeral event state; persistent entity-owned state is optional
- missing-context behavior: if entity disappears or becomes invalid during evaluation, evaluation fails closed
- intended use: entity-targeted checks/effects

`spawn_event`
- guaranteed runtime objects: spawn evaluation snapshot; world context; optional player/entity context
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `spawn_event`
- persistence domain: ephemeral spawn pipeline state unless an action explicitly writes persistent state
- missing-context behavior: absent optional player/entity fields evaluate false for conditions that require them
- intended use: spawn-time eligibility and mutation application decisions

`loot`
- guaranteed runtime objects: canonical loot context snapshot including `loot_context_type`, `target_type`, `target_id`, `loot_table_id` (when applicable), `entity_type` (when applicable), `entity_is_mutated`, `mutation_tags`, `player` (nullable when no player is attributable), `dimension`, stage snapshot, invasion context (active or inactive), compat state, and any scalar inputs allowed for this phase
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `loot`
- persistence domain: ephemeral loot evaluation unless an action explicitly mutates persistent state
- missing-context behavior: player-dependent conditions fail closed when player context is unavailable
- intended use: loot profile injection/reward decisions

`invasion`
- guaranteed runtime objects: invasion scheduler/event context; world context; optional targeted player set
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `invasion`
- persistence domain: world invasion state, cooldowns, and profile runtime state
- missing-context behavior: player-targeted branches fail closed when no player context is present
- intended use: invasion scheduling, active-event context management, pressure-event modifiers, and invasion reward gating

`event_context`
- guaranteed runtime objects: generic trigger/rule snapshot with explicitly documented fields
- legal conditions/actions: any shared condition/action whose `allowed_scopes` includes `event_context`
- persistence domain: depends on resolved concrete scope at execution time
- missing-context behavior: fields not present in the snapshot are treated as unavailable and fail closed
- intended use: shared trigger/rule wrappers where concrete context varies by event

Cross-scope hard rule:
- every condition and action must declare `allowed_scopes`
- using a condition or action outside its declared scopes is a validation error
- scope validation is independent from subsystem ownership (`rules`, `trigger_rules`, `mob_mutators`, `ascension_rewards`, `loot_profiles`, `invasion_profiles`, future systems)

### 3C. Shared Condition System (Canonical)

Purpose:
- one condition model shared across trigger rules, runtime rules, mutation definitions/components, ascension rewards/components, ascension offers, mutation pools, loot profiles, invasion profiles, and native-editor validation

Hard rules:
- all conditions use one canonical shape
- unknown condition type is a validation error
- conditions are server-authoritative
- condition semantics must not drift by subsystem
- conditions are composable
- missing context evaluates `false` unless a condition explicitly documents another behavior

Canonical logical wrappers:
- `all_of`
- `any_of`
- `not`

Wrapper payload rules:
- `all_of.parameters.conditions`: list of child condition nodes, all must pass
- `any_of.parameters.conditions`: list of child condition nodes, at least one must pass
- `not.parameters.condition`: single child condition node to negate
- wrapper nodes support optional `enabled` and `debug_label`
- wrapper status is `planned` in v1 runtime; strict validators may reject wrappers until promoted to `implemented`
- flat condition arrays in currently implemented systems are interpreted as implicit `all_of`

Canonical leaf condition shape:
- `type: Identifier`
- `parameters: object`
- `enabled: boolean` (optional, default `true`)
- `debug_label: string` (optional)

Validation rule:
- shared condition nodes must be validatable independently from the subsystem that references them

Condition catalog status labels use Section `3F` taxonomy.

#### 3C.1 Progression/State Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `stage_unlocked` | True when the target stage is active in the resolved scope snapshot. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "stage": "<resource_location>" }` | `{ "type":"worldawakened:stage_unlocked","parameters":{"stage":"my_pack:nether_opened"} }` | `implemented` | False when the resolved scope has no stage snapshot. |
| `stage_locked` | True when the target stage is not active in the resolved scope snapshot. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "stage": "<resource_location>" }` | `{ "type":"worldawakened:stage_locked","parameters":{"stage":"my_pack:end_reached"} }` | `implemented` | False when the resolved scope has no stage snapshot. |
| `ascension_reward_owned` | True when player scope owns the reward ID. | `player`,`entity`,`spawn_event`,`event_context`,`invasion` | `{ "reward": "<resource_location>" }` | `{ "type":"worldawakened:ascension_reward_owned","parameters":{"reward":"my_pack:ember_blood"} }` | `implemented` | False when player context is unavailable. |
| `ascension_offer_pending` | True when player has a pending runtime offer matching definition ID. | `player`,`event_context` | `{ "offer": "<resource_location>" }` | `{ "type":"worldawakened:ascension_offer_pending","parameters":{"offer":"my_pack:tier2_offer"} }` | `implemented` | False when player context is unavailable. |
| `invasion_active` | True when an invasion runtime is currently active. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "profile_id"?: "<resource_location>" }` | `{ "type":"worldawakened:invasion_active","parameters":{"profile_id":"my_pack:nightfall"} }` | `implemented` | False when invasion runtime context is unavailable. |
| `mutation_present` | True when the target entity carries at least one matching mutation ID/tag. | `entity`,`spawn_event`,`loot`,`event_context` | `{ "mutation_id"?: "<resource_location>", "mutation_tag"?: "<string>" }` | `{ "type":"worldawakened:mutation_present","parameters":{"mutation_tag":"worldawakened:elite"} }` | `planned` | False when entity mutation metadata is unavailable. |
| `rule_consumed` | True when a rule consumed flag exists for the resolved scope key. | `world`,`player`,`entity`,`event_context` | `{ "rule": "<resource_location>" }` | `{ "type":"worldawakened:rule_consumed","parameters":{"rule":"my_pack:lock_after_first_run"} }` | `planned` | False when rule-state snapshot is unavailable. |
| `trigger_consumed` | True when one-shot trigger state exists for the resolved scope key. | `world`,`player`,`event_context` | `{ "trigger": "<resource_location>" }` | `{ "type":"worldawakened:trigger_consumed","parameters":{"trigger":"my_pack:first_nether_entry"} }` | `planned` | False when trigger-state snapshot is unavailable. |

#### 3C.2 World/Time/Environment Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `current_dimension` | Match current dimension ID. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "dimension": "<resource_location>" }` | `{ "type":"worldawakened:current_dimension","parameters":{"dimension":"minecraft:the_nether"} }` | `implemented` | False when dimension cannot be resolved. |
| `current_biome` | Match current biome ID. | `player`,`entity`,`spawn_event`,`loot`,`event_context` | `{ "biome": "<resource_location>" }` | `{ "type":"worldawakened:current_biome","parameters":{"biome":"minecraft:deep_dark"} }` | `implemented` | False when biome cannot be resolved. |
| `world_day_gte` | True when world day is >= threshold. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "value": "<integer>=0" }` | `{ "type":"worldawakened:world_day_gte","parameters":{"value":20} }` | `implemented` | False when world day is unavailable. |
| `moon_phase` | Match moon phase index or named phase set. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "phase"?: "<int_or_name>", "phases"?: ["<int_or_name>", ...] }` | `{ "type":"worldawakened:moon_phase","parameters":{"phases":["full_moon","new_moon"]} }` | `implemented` | False when world day/phase is unavailable. |
| `time_of_day_range` | Match world time-of-day within inclusive range. | `invasion` | `{ "min"?: "<0-23999>", "max"?: "<0-23999>" }` | `{ "type":"worldawakened:time_of_day_range","parameters":{"min":13000,"max":23000} }` | `implemented` | At least one bound. A descending range wraps at tick zero. |
| `item_crafted` | Exact item ID for this trigger. | `player` | `{ "item": "<resource_location>" }` | `{ "type":"worldawakened:item_crafted","parameters":{"item":"minecraft:stone"} }` | `implemented` | Only in a matching trigger rule. |
| `block_placed` | Exact block ID for this trigger. | `player` | `{ "block": "<resource_location>" }` | `{ "type":"worldawakened:block_placed","parameters":{"block":"minecraft:stone"} }` | `implemented` | Only in a matching trigger rule. |
| `block_broken` | Exact block ID for this trigger. | `player` | `{ "block": "<resource_location>" }` | `{ "type":"worldawakened:block_broken","parameters":{"block":"minecraft:stone"} }` | `implemented` | Only in a matching trigger rule. |
| `weather_state` | Match weather state (`clear`,`rain`,`thunder`). | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "state": "<clear/rain/thunder>" }` | `{ "type":"worldawakened:weather_state","parameters":{"state":"thunder"} }` | `planned` | False when weather state cannot be resolved. |
| `structure_context` | Match structure context label or structure ID when available. | `spawn_event`,`loot`,`event_context` | `{ "structure": "<string_or_resource_location>" }` | `{ "type":"worldawakened:structure_context","parameters":{"structure":"minecraft:stronghold"} }` | `implemented` | False when structure context is unavailable. |
| `light_level_range` | Match block/entity light level range. | `entity`,`spawn_event`,`event_context` | `{ "min"?: "<0-15>", "max"?: "<0-15>" }` | `{ "type":"worldawakened:light_level_range","parameters":{"max":7} }` | `planned` | False when light level context is unavailable. |

#### 3C.3 Player Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `player_distance_from_spawn` | Match player distance from shared spawn in blocks. | `player`,`entity`,`spawn_event`,`event_context`,`invasion` | `{ "min"?: "<number>", "max"?: "<number>" }` | `{ "type":"worldawakened:player_distance_from_spawn","parameters":{"min":128,"max":1500} }` | `implemented` | False when player context is unavailable. |
| `player_count_online` | Match online player count range. | `world`,`invasion`,`event_context` | `{ "min"?: "<integer>", "max"?: "<integer>" }` | `{ "type":"worldawakened:player_count_online","parameters":{"min":2} }` | `implemented` | False when server player-count provider is unavailable. |
| `player_health_range` | Match player health range. | `player`,`event_context` | `{ "min"?: "<number>", "max"?: "<number>" }` | `{ "type":"worldawakened:player_health_range","parameters":{"max":8.0} }` | `planned` | False when player health context is unavailable. |
| `player_armor_range` | Match total player armor value range. | `player`,`event_context` | `{ "min"?: "<number>", "max"?: "<number>" }` | `{ "type":"worldawakened:player_armor_range","parameters":{"min":10} }` | `planned` | False when player armor context is unavailable. |
| `player_tag` | Match player scoreboard/team/datapack tag membership. | `player`,`event_context` | `{ "tag": "<string>" }` | `{ "type":"worldawakened:player_tag","parameters":{"tag":"wa_hardcore"} }` | `planned` | False when player tag context is unavailable. |
| `held_item` | Match currently held/offhand item filters. | `player`,`event_context` | `{ "item"?: "<resource_location>", "tag"?: "<item_tag>", "slot"?: "<mainhand/offhand/either>" }` | `{ "type":"worldawakened:held_item","parameters":{"item":"minecraft:totem_of_undying"} }` | `planned` | False when player inventory context is unavailable. |
| `equipped_item` | Match armor/equipment slot item filters. | `player`,`event_context` | `{ "slot": "<head/chest/legs/feet/any>", "item"?: "<resource_location>", "tag"?: "<item_tag>" }` | `{ "type":"worldawakened:equipped_item","parameters":{"slot":"chest","tag":"minecraft:chest_armor"} }` | `planned` | False when player equipment context is unavailable. |
| `effect_active` | Match active effect status/amplifier bounds. | `player`,`entity`,`event_context` | `{ "effect": "<resource_location>", "min_amplifier"?: "<int>", "max_amplifier"?: "<int>" }` | `{ "type":"worldawakened:effect_active","parameters":{"effect":"minecraft:strength","min_amplifier":1} }` | `planned` | False when effect context is unavailable. |

#### 3C.4 Entity Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `entity_type` | Match exact entity type ID. | `entity`,`spawn_event`,`loot`,`event_context` | `{ "entity": "<resource_location>" }` | `{ "type":"worldawakened:entity_type","parameters":{"entity":"minecraft:zombie"} }` | `implemented` | False when entity context is unavailable. |
| `entity_tag` | Match entity type tag membership. | `entity`,`spawn_event`,`loot`,`event_context` | `{ "tag": "<entity_tag_resource_location>" }` | `{ "type":"worldawakened:entity_tag","parameters":{"tag":"minecraft:raiders"} }` | `implemented` | False when entity context is unavailable. |
| `entity_is_boss` | True when entity is classified as boss. | `entity`,`spawn_event`,`loot`,`event_context` | `{}` | `{ "type":"worldawakened:entity_is_boss","parameters":{} }` | `planned` | False when entity context is unavailable. |
| `entity_not_boss` | True when entity exists and is not classified as boss. | `entity`,`spawn_event`,`loot`,`event_context` | `{}` | `{ "type":"worldawakened:entity_not_boss","parameters":{} }` | `implemented` | False when entity context is unavailable. |
| `entity_is_mutated` | True when entity carries World Awakened mutation state. | `entity`,`spawn_event`,`loot`,`event_context` | `{}` | `{ "type":"worldawakened:entity_is_mutated","parameters":{} }` | `implemented` | False when entity context is unavailable. |
| `entity_health_range` | Match entity health range. | `entity`,`event_context` | `{ "min"?: "<number>", "max"?: "<number>" }` | `{ "type":"worldawakened:entity_health_range","parameters":{"max":20.0} }` | `planned` | False when entity health context is unavailable. |
| `entity_on_fire` | True when entity burn state is active. | `entity`,`spawn_event`,`event_context` | `{}` | `{ "type":"worldawakened:entity_on_fire","parameters":{} }` | `planned` | False when entity context is unavailable. |
| `entity_hostile` | True when entity resolves to hostile category/classification. | `entity`,`spawn_event`,`loot`,`event_context` | `{}` | `{ "type":"worldawakened:entity_hostile","parameters":{} }` | `planned` | False when hostility classifier context is unavailable. |
| `entity_passive` | True when entity resolves to passive category/classification. | `entity`,`spawn_event`,`loot`,`event_context` | `{}` | `{ "type":"worldawakened:entity_passive","parameters":{} }` | `planned` | False when passive classifier context is unavailable. |

#### 3C.5 External/Integration/Config Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `loaded_mod` | True when a mod ID is present in the loaded mod list. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "mod": "<string_mod_id>" }` | `{ "type":"worldawakened:loaded_mod","parameters":{"mod":"apotheosis"} }` | `implemented` | False when loaded-mod provider is unavailable. |
| `config_toggle_enabled` | True when a config toggle path resolves true. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "config_gate": "<dot_path>" }` | `{ "type":"worldawakened:config_toggle_enabled","parameters":{"config_gate":"compat.apotheosis.enabled"} }` | `implemented` | False when toggle map is unavailable or key missing. |
| `apotheosis_world_tier_compare` | Compare external Apotheosis world tier using operator/value or set-membership payloads. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "op"?: "<comparison_operator>", "value"?: "<number>", "tier"?: "<number>", "values"?: ["<number>", ...] }` | `{ "type":"worldawakened:apotheosis_world_tier_compare","parameters":{"op":">=","value":3} }` | `implemented` | False when Apotheosis provider/config gate is unavailable, tier context is missing, or comparison does not match. |
| `external_scalar_range` | Match a named external scalar against min/max. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "scalar": "<string>", "min"?: "<number>", "max"?: "<number>" }` | `{ "type":"worldawakened:external_scalar_range","parameters":{"scalar":"pressure_tier","min":2} }` | `planned` | False when external scalar provider/key is unavailable. |
| `integration_active` | True when a named integration profile is active. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "integration": "<string_or_resource_location>" }` | `{ "type":"worldawakened:integration_active","parameters":{"integration":"apotheosis"} }` | `planned` | False when integration activation context is unavailable. |

#### 3C.6 Random/Event Context Conditions

| Condition | Purpose | Valid scopes | Parameter schema | Example payload | Status | Missing-context behavior |
| --- | --- | --- | --- | --- | --- | --- |
| `random_chance` | Deterministic probabilistic gate for the evaluation snapshot. | `world`,`player`,`entity`,`spawn_event`,`loot`,`invasion`,`event_context` | `{ "chance": "<0.0-1.0>" }` | `{ "type":"worldawakened:random_chance","parameters":{"chance":0.35} }` | `implemented` | False when deterministic roll context is unavailable. |
| `event_type` | Match event type identifier in current event snapshot. | `spawn_event`,`loot`,`invasion`,`event_context` | `{ "event": "<resource_location_or_string>" }` | `{ "type":"worldawakened:event_type","parameters":{"event":"worldawakened:entity_killed"} }` | `implemented` | False when event-type field is unavailable. |
| `loot_table` | Match the active loot table ID in current loot context. | `loot`,`event_context` | `{ "id": "<resource_location>" }` | `{ "type":"worldawakened:loot_table","parameters":{"id":"minecraft:chests/simple_dungeon"} }` | `implemented` | False when loot-table context is unavailable. |
| `invasion_tag` | Match invasion-tag metadata in invasion or invasion-reward context (required condition contract for Phase 8 v1 completion). | `spawn_event`,`loot`,`invasion`,`event_context` | `{ "tag": "<string>" }` | `{ "type":"worldawakened:invasion_tag","parameters":{"tag":"undead"} }` | `implemented` | False when invasion-tag context is unavailable. |
| `recent_trigger` | Match whether a named trigger recently fired within a bounded window. | `world`,`player`,`event_context` | `{ "trigger": "<resource_location>", "within_seconds"?: "<integer>" }` | `{ "type":"worldawakened:recent_trigger","parameters":{"trigger":"my_pack:nether_entry","within_seconds":60} }` | `planned` | False when recent-trigger cache is unavailable. |
| `source_scope_match` | Match the source scope of the current wrapped event context. | `event_context` | `{ "scope": "<world/player/entity/spawn_event/loot/invasion>" }` | `{ "type":"worldawakened:source_scope_match","parameters":{"scope":"player"} }` | `planned` | False when source scope metadata is unavailable. |

### 3D. Shared Action System (Canonical)

Purpose:
- one action model shared across trigger outputs, runtime rules, event/profile execution, and native-editor validation

Hard rules:
- all actions use one canonical shape
- unknown action type is a validation error
- actions execute only in valid scopes
- every action declares idempotency behavior
- every action declares persistence behavior
- runtime enforces bounded queue execution and recursion protection

Canonical action shape:
- `type: Identifier`
- `parameters: object`
- `enabled: boolean` (optional, default `true`)
- `priority: integer` (optional, default `0`)
- `debug_label: string` (optional)

Execution guarantees:
- actions execute from a bounded queue
- idempotent actions must be safe under repeated evaluation
- non-idempotent actions must document repeat protections
- action chains must not recurse unboundedly
- invalid actions disable only the owning object unless framework integrity is broken

Action catalog status labels use Section `3F` taxonomy.

#### 3D.1 Progression/State Actions

| Action | Purpose | Valid scopes | Parameter schema | Idempotent | Persistent | Ordering notes | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `unlock_stage` | Unlock a stage in resolved scope context. | `world`,`player` | `{ "stage": "<resource_location>" }` | yes | yes | executes before downstream stage-dependent actions in same queue pass | `implemented` |
| `lock_stage` | Lock a stage in resolved scope context (policy-gated). | `world`,`player` | `{ "stage": "<resource_location>" }` | yes | yes | ordered with stage unlocks by action priority then queue order | `implemented` |
| `emit_named_event` | Emit a named internal event for downstream processing. | `world`,`player`,`entity`,`event_context` | `{ "event": "<resource_location>" }` | no | no | event emissions append to bounded event queue | `implemented` |
| `increment_counter` | Increment named counter by delta. | `world`,`player`,`event_context` | `{ "counter": "<string>", "amount"?: "<integer>" }` | no | yes | deterministic by priority then authored order | `implemented` |
| `record_unlock_condition` | Record one native-editor phase condition and gate later actions until the authored flat AND/OR group is satisfied. | `world`,`player` | `{ "group_token": "<string>", "condition_token": "<string>", "condition_tokens": ["<string>"], "mode": "all|any" }` | yes | yes | editor emits priority `1000`; later actions execute only when the group is satisfied | `implemented` |
| `set_counter` | Set named counter to explicit value. | `world`,`player`,`event_context` | `{ "counter": "<string>", "value": "<integer>" }` | yes | yes | executes after increments at same priority only if explicitly ordered | `planned` |
| `start_cooldown` | Start/update cooldown key with fixed duration. | `world`,`player`,`entity`,`event_context` | `{ "key": "<string>", "duration_seconds": "<number>" }` | no | yes | repeated applications refresh or extend by policy | `planned` |
| `mark_rule_consumed` | Mark rule consumed for resolved scope key. | `world`,`player`,`entity`,`event_context` | `{ "rule"?: "<resource_location>" }` | yes | yes | should execute late in chain after gating actions | `implemented` |
| `set_world_scalar` | Set/add/multiply world scalar value. | `world`,`event_context` | `{ "key": "<string>", "op"?: "<set/add/multiply>", "value": "<number>" }` | no | yes | op semantics deterministic; last-writer rules apply by queue order | `implemented` |
| `set_player_scalar` | Set/add/multiply player scalar value. | `player`,`event_context` | `{ "key": "<string>", "op"?: "<set/add/multiply>", "value": "<number>" }` | no | yes | requires concrete player context | `planned` |
| `set_temp_invasion_modifier` | Apply temporary invasion scalar override. | `invasion`,`world`,`event_context` | `{ "key": "<string>", "value": "<number>", "duration_seconds"?: "<number>" }` | no | no | expiry handling must be deterministic and bounded | `planned` |

#### 3D.2 Ascension Actions

| Action | Purpose | Valid scopes | Parameter schema | Idempotent | Persistent | Ordering notes | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `grant_ascension_offer` | Grant an ascension offer runtime instance. | `player`,`event_context` | `{ "offer": "<resource_location>", "source_key"?: "<string>" }` | yes | yes | `once_per_player` blocks any prior pending/resolved instance; explicit `once_per_source` dedupes by `(player, offer, source_key)` | `implemented` |
| `revoke_ascension_reward` | Revoke a chosen ascension reward (policy/admin gated). | `player`,`event_context` | `{ "reward": "<resource_location>" }` | yes | yes | should run before reconcile/apply pass | `planned` |
| `queue_ascension_offer` | Queue offer when one-pending policy blocks immediate grant. | `player`,`event_context` | `{ "offer": "<resource_location>", "source_key"?: "<string>" }` | yes | yes | queue dedupe is keyed by runtime instance identity | `planned` |

#### 3D.3 Mutation/Spawn Actions

| Action | Purpose | Valid scopes | Parameter schema | Idempotent | Persistent | Ordering notes | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `apply_mutator_pool` | Apply mutator pool selection to target spawn/entity context. | `spawn_event`,`entity`,`event_context` | `{ "pool": "<resource_location>" }` | no | no | runs after eligibility filters, before final spawn finalize | `planned` |
| `apply_stat_profile` | Apply named stat profile package to target context. | `spawn_event`,`entity`,`event_context` | `{ "profile": "<resource_location>" }` | no | no | conflicts resolved by shared composition priority | `planned` |
| `attach_spawn_metadata` | Attach deterministic metadata to spawned entity context. | `spawn_event`,`event_context` | `{ "key": "<string>", "value": "<json_value>" }` | yes | no | metadata writes are deterministic by action ordering | `planned` |

#### 3D.4 Loot/Reward Actions

| Action | Purpose | Valid scopes | Parameter schema | Idempotent | Persistent | Ordering notes | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `inject_loot_profile` | Inject loot profile into current loot evaluation. | `loot`,`event_context` | `{ "profile": "<resource_location>" }` | no | no | additive merge/replace policies apply deterministically | `planned` |
| `drop_reward_table` | Trigger explicit reward table drop. | `loot`,`entity`,`event_context` | `{ "table": "<resource_location>" }` | no | no | bounded by anti-recursion drop guards | `planned` |
| `grant_reward` | Grant non-loot-table reward payload. | `player`,`loot`,`invasion`,`event_context` | `{ "reward_type": "<string>", "payload": "<object>" }` | no | yes | reward handler must document dedupe behavior | `planned` |

#### 3D.5 Invasion/Event Actions

| Action | Purpose | Valid scopes | Parameter schema | Idempotent | Persistent | Ordering notes | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `trigger_invasion_profile` | Trigger invasion profile immediately. | `world`,`invasion`,`event_context` | `{ "profile": "<resource_location>" }` | no | yes | conflicts resolved by invasion priority/concurrency policy | `planned` |
| `schedule_invasion_check` | Schedule invasion chance check by key/time. | `world`,`invasion`,`event_context` | `{ "profile"?: "<resource_location>", "delay_seconds"?: "<number>" }` | yes | yes | scheduler dedupes by key and due-time policy | `planned` |
| `send_warning_message` | Send warning/system message to player(s). | `world`,`player`,`invasion`,`event_context` | `{ "message": "<text_component_or_string>", "audience"?: "<player/nearby/world>" }` | no | no | ordered late for user-facing observability | `implemented` |

### 3E. Shared Component Composition and Conflict Model

This section is the canonical composition contract for both mutation components and ascension components.
Detailed resolver pipeline and examples are defined in [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md).

Hard rules:
- components do not stack by accident
- duplicate semantics are explicit per component type
- conflicts are explicit and validated
- execution order is deterministic
- incompatible compositions fail validation (no silent misbehavior)

Canonical composition concepts:
- `conflicts_with`
- `stacking_group`
- `duplicate_policy`
- `exclusive_with`
- `max_instances`
- `composition_priority`
- `requires_component_types`
- `forbidden_component_types`

Duplicate policies:
- `reject`
- `allow_identical`
- `stack`
- `last_wins`
- `merge`

Stacking categories:
- additive stats
- multiplicative stats
- behavioral toggles
- elemental packages
- summon controls
- presentation layers
- aura/retaliation effects
- utility/passive effects

Required composition rules:
- additive and multiplicative effects must declare deterministic ordering (authored order + `composition_priority`)
- elemental packages must declare whether they are mutually exclusive
- summon helper components are invalid without required summon core components
- presentation components may stack only when the component type explicitly allows it
- utility/passive components must document duplicate behavior
- deterministic ordering is required: authored order first, then explicit priority semantics
- impossible compositions must be rejected at validation time

Required diagnostics:
- unknown component type
- missing required companion component
- forbidden duplicate
- max instances exceeded
- explicit conflict hit
- stacking group overflow
- budget exceeded (where budget is configured)

### 3F. Shared Status Taxonomy (Canonical)

One lifecycle vocabulary is required across conditions, actions, components, and major object-shape extensions.

Canonical statuses:
- `implemented`
- `planned`
- `reserved`
- `deprecated`

Required coverage rule:
- every condition, action, component, and major object-shape extension must carry one of these statuses in documentation/reference metadata

Definitions:

`implemented`
- exists in runtime code now
- supported by codecs/validators as active feature
- may be used in shipped examples
- should be active in web tooling

`planned`
- designed/documented but not fully runtime-supported
- strict validation modes must block it; permissive modes may warn
- may appear in docs as future capability

`reserved`
- identifier/shape intentionally held
- no runtime behavior guarantee
- invalid for authored runtime content until promoted

`deprecated`
- recognized for compatibility/migration only
- not recommended for new authored content
- should emit warnings with migration guidance when possible

Validation mode rule:
- `implemented`: allowed
- `planned`: warning or error depending on validation mode
- `reserved`: error
- `deprecated`: warning with migration note

Docs/tooling rule:
- identical status labels must be used in:
  - this spec
  - `docs/DATAPACK_AUTHORING.md`
  - `docs/COMPONENT_REFERENCE.md`
  - future native-editor validation outputs

---

## 4. Stage System

### 4.1 Stage Definition

Each stage is a datapack object with fields:
- `id: Identifier` (required)
- `aliases: Identifier[]` (optional advanced datapack-only compatibility IDs)
- `display_name: ComponentLike` (required)
- `short_name: ComponentLike` (optional)
- `description: ComponentLike` (optional)
- `icon` (optional item/entity/icon ref)
- `sort_index: int` (default 0)
- `visible_to_players: bool` (default true)
- `enabled: bool` (default true)
- `tags: string[] | resource tags` (optional)
- `style` (optional color/style hint)
- `progression_group: string` (optional)
- `unlock_policy: cumulative | exclusive_group | replace_group` (default cumulative)
- `default_unlocked: bool` (default false)

Enabled `default_unlocked` stages are reconciled idempotently into the selected progression bucket when that bucket is first accessed. Their recorded unlock source is `default_unlocked`; initialization does not emit a normal milestone trigger.

### 4.1A Parallel Stage Groups

World Awakened supports multiple independent progression tracks simultaneously.

A world may have several stage groups active at the same time. Examples:

- `worldawakened:nether_opened`
- `worldawakened:magic_progression_3`
- `worldawakened:tech_progression_2`

These stages may belong to different `progression_group` values and progress independently.

Rules:
- stage groups are logical partitions of progression state
- unlocking a stage in one group must not implicitly modify stages in another group
- rule conditions may reference stages across groups simultaneously
- progression ordering within a group is data-defined through rule and trigger design, not through implicit numeric ordering
- groups may implement mutually exclusive policies when `unlock_policy` specifies `exclusive_group` or `replace_group`

Design goal:
- allow multiple pack-defined progression tracks (technology, magic, exploration, etc.) to coexist without forcing a single linear progression axis

### 4.2 Identity and Naming Rules

- Stage IDs must be unique across all loaded data packs.
- A stage alias resolves to exactly one canonical stage ID. Canonical IDs always win direct lookup; an alias may not duplicate a canonical ID, repeat within one stage, or be shared by multiple stages. Such conflicts disable the invalid stage definitions during reload, and ambiguous aliases fail closed if malformed data reaches the runtime.
- Aliases are preserved for advanced datapack and save compatibility, but are intentionally not exposed by the simplified World Phases editor.
- Display names may change without code changes.
- Any user-facing text is presentation only.
- Rules and APIs must resolve stage IDs at validation/load time.

### 4.3 Stage State Persistence

World Awakened uses namespaced `SavedDataType` codecs in Overworld storage for world, player and team progression, native config and profile overrides. Each codec reads and writes the corresponding World Awakened NBT fields. This build targets new 26.1.2 worlds and does not migrate saves from older Minecraft versions.

Persist world-level state via `SavedData`:
- unlocked stage IDs
- unlock timestamps
- unlock source metadata
- active group stage (if exclusive/replace policy used)
- invasion cooldown trackers
- world scalar values
- global difficulty modifier value and bounds context
- world-scoped challenge modifier value and policy trackers when enabled

Optional per-player state:
- visited dimensions
- player stage states (for `PER_PLAYER` mode)
- trigger counters/cooldowns
- debug inspection flags
- ascension pending and resolved offers
- chosen and forfeited ascension rewards
- player-scoped challenge modifier value and cooldown/usage trackers when enabled

### 4.4 Stage API Contract

Core API methods:
- `isStageUnlocked(stageId)`
- `unlockStage(stageId, source)`
- `lockStage(stageId)`
- `getUnlockedStages()`
- `getHighestStageInGroup(groupId)`
- `getEffectiveStageContext(world, player?, entity?)`

API behavior requirements:
- idempotent unlock calls
- clear result status (`unlocked`, `already_unlocked`, `blocked`, `invalid`)
- event hook dispatch for successful unlocks

### 4.5 Save Data Ownership and Mode Transition Rules

State ownership must remain clearly separated.

World-level state owns:
- unlocked stages
- stage unlock timestamps
- invasion cooldown trackers
- world scalar values
- global difficulty modifier state
- world-scoped challenge modifier state and vote state when enabled

Player-level state owns:
- visited dimensions
- per-player stage state when `PER_PLAYER` mode is active
- player trigger cooldowns
- debug inspection flags
- pending ascension offers
- resolved ascension offers
- chosen ascension rewards
- forfeited ascension rewards
- player-scoped challenge modifier value and associated cooldown/usage state when enabled

FTB-team-level state owns only phase, trigger and rule progress. Ascension offers, chosen rewards and reward effects always remain in player UUID-owned state.

Mode transitions must not corrupt existing save data.

Fallback rules:
- the native editor permits a mode change while state contains only automatically default-unlocked phases; it refuses changes once meaningful phase, trigger, or rule progress exists, and never merges, overwrites, or silently migrates progress
- Creating, joining or leaving an FTB party changes the progression owner without merging solo and party history. In Per Player mode, coalesce membership changes until the end of the server tick. Check the affected online player's completed advancements against the final owner's trigger state and reconcile their personal phase-linked offers. A one-member party still owns its phases.
- without an attributed player, Per Player spawn-time mutation evaluation fails closed rather than borrowing another player's state
- removed stages remain recorded in save data but marked inactive
- renamed stages should resolve through a valid stage alias where provided; runtime state and stage filters are canonicalized before active-stage evaluation

---

## 5. Progression Modes

### Player progress and notifications

- The server selects one current journal phase from enabled, player-visible active phases with `journal_current` (default true). The latest unlock timestamp wins, then the highest sort index and lexically greatest canonical ID. This projection leaves cumulative progression, ownership, triggers and visibility elsewhere unchanged. The left column scrolls through the full current phase description and clickable personal claims. The right column scrolls independently and lists applied attribute sums and reconciled passive totals with runtime caps, boolean abilities, resolved damage types and separate on-hit rolls. Bonus entries use the theme body colour with an optional Journal override. The pending button glow follows the themed silhouette and becomes static under reduced motion. The rebindable J mapping invokes this command. Opening the next offer uses the ordinary server-authoritative flow. The journal never grants or selects a reward.
- Global Settings stores an optional single-line journal_title per world (plain text, up to 64 UTF-16 units). The server sends it on each journal open. A blank value uses the client translation for worldawakened.journal.title.
- A phase banner goes only to members of the progression owner that unlocked a visible phase. The client queues visible unlocks in order and counts only visible HUD ticks (eight seconds by default, configurable from one to sixty). The heading uses the journal title, with the phase name, preview and localised bound-key prompt below it. Server `announce_stage_unlocks` and client `show_stage_toasts` control banners independently of read state. The global theme controls its trim, type and colours. Resource packs may replace the `worldawakened:phase_unlocked` cue. The client respects stage, sound and motion preferences.
- Journal receipts live in individual player saved data, keyed by progression owner, canonical stage ID and unlock timestamp. First observation of an owner establishes a quiet baseline. Subsequent visible unlocks, including shared progress while offline, remain unread across sessions. Hidden, disabled and automatic starting stages never raise badges. Acknowledgement requires the matching server-issued view token and covers only the visible unlocks included in that view. Reading has no effect on pending offers. Latest Entry acknowledges visible phase events in that snapshot together, including superseded milestones. Its `[!]` prefix reflects only the displayed phase. On acknowledgement, also record the corresponding personal chapter when the selected recap has one chapter per `stage_unlocked` condition in order and the displayed stage occurs exactly once. Validate the same owner, unlock timestamp and selected recap. Other chapters remain unread.
- On choice resolution the server stores a display snapshot with the original offer title, narrative, theme and resolved choice under the player's instance ID. Inspection checks personal ownership and returns one display without a selection revision. Older claims use resolved data and available definitions. Administrative reversal removes the snapshot. Inspection cannot reconcile or change rewards.
- The first opening of a pending offer can present its formatted description before cards. Persist viewed pending IDs per player, clear them on resolution or reset and skip the sequence for deferred choices or blank descriptions. Wait for a click or keyboard advance on every page. Reduced motion presents static prose. Consume advance input before the cards can be selected. Show the visible choice range and total only when the cards need multiple pages. Preserve the normal confirmation protocol and retain complete prose in Inspect. Optional reward `flavour_text` replaces the description on compact cards only. See [theme controls](ASCENSION_THEMES.md#offer-introductions-and-pending-choices).
- Optional `narratives` deliver by stage, player action or explicit recipient. One inbox per UUID persists pending, viewed and completed states. Live receipts match the player, definition, session and reload generation. Preview and replay have no receipts. Automatic presentation waits behind pending choices unless the narrative sets `allow_while_ascension_pending` to true. The opt-in allows playback while offers are deferred and preserves the combat, idle and closed-screen checks. Narrative pages can display a PNG at an authored maximum size that fits the viewport and preserves its aspect ratio. No story grants rewards or protection.
- Optional `journal_entries` provide one server-selected recap with optional illustrated chapters and combat-discovered mutator pages. Conditions use effective stage ownership and personal receipts. Highest eligible main order wins with same-order optional variations and stable ID ties. Discoveries, read markers and flags remain personal across ownership changes. The Field Notes button and unread entries use a shared `[!]` prefix coloured by the theme setting `colors.journal_unread`. The button clears when no unread entries remain. Recheck access on each request. The complete recap and all its chapters share one eligibility decision. The client paginates wrapped paragraphs and remembers the two reading positions while open. The Story So Far and Chapters show `[!]` while the selected recap contains unread chapters. Full story starts at the first unread chapter. Showing a chapter’s final page acknowledges only that chapter using the player’s current recap token, publication generation and an eligibility recheck. Personal chapter keys derive from the namespace, authored title and paragraphs. Quick recap, previews and browsing the index leave chapter receipts untouched. Chapter reads never grant gameplay progression. Only authoring permissions expose the complete catalogue. See [format and behaviour](NARRATIVES_AND_JOURNAL.md).
- The client indicator uses a gold exclamation for unread phases, unread chapters or unfinished stories and a purple diamond for pending choices. Counters come from server state on changes, including team membership, reset, reload and player lifecycle events. Player preferences control anchor, offsets, badges, key, motion and prompts. See [journal resources](ASCENSION_THEMES.md#journal-indicator-resources).
- FTB Teams personal teams use the player's UUID. Shared parties use the current team identifier for phases and player-scope trigger and rule state. No state is merged when membership changes. Each player's Ascension and recorded visits remain personal.
- The optional Jade provider exposes a bounded mutation summary with rarity, name and applied abilities. Details mode expands the ability list. Players can disable it through Jade or `show_affix_names`.
- A successful criterion grant that first completes an advancement is sufficient even without a display. Revocations and additional alternatives after completion do not fire a second completion. A player trigger may additionally match the exact work target with `item_crafted(item)`, `block_placed(block)` or `block_broken(block)` in the matching event. The parameter is a registry ID. Recipe-specific gates use a recipe advancement.

### 5.1 GLOBAL / Per Server
- One world progression state shared by all players.
- Unlock from any valid source affects all players.

### 5.2 PER_PLAYER / Per Player
- Player-specific stage state and trigger context.
- World-level events can still read aggregate context if configured.
- Operator/admin commands that inspect or mutate progression state must support explicit `player` targeting in this mode; no-target command variants may still resolve to the executing player or global fallback for convenience, but they are not sufficient as the only operator path.

### 5.3 Greenfield progression identifiers

Only `per_server` and `per_player` are accepted. WorldAwakened is greenfield and does not migrate
abandoned development-era progression identifiers.

### 5.4 Ascension Scope Across Progression Modes

Ascension choices are primarily player-scoped even when world progression is global.

Rules:
- global world progression may trigger an ascension offer for each eligible player independently
- per-player progression may trigger ascension offers from that player's own progression state
- player choice results never become world-global in v1

---

## 5A. Ascension Choice System

The Ascension Choice System is a permanent player progression reward layer that responds to rising difficulty or progression milestones.

### 5A.1 Purpose and Design Goals

Goals:
- make progression feel like transformation, not only punishment
- give players meaningful long-term build choices
- support replayability through mutually exclusive selections
- remain data-driven in content while keeping effect behavior Java-defined

Hard design rules:
- each qualifying offer instance allows exactly one permanent choice
- rejected options for that offer become permanently forfeited
- resolved offers must never reopen for reselection

### 5A.2 Core Model and Lifecycle

Terminology:
- ascension choice: a single selectable permanent reward
- ascension offer: a set of candidate rewards shown together
- ascension tier link: the mapping between progression context and an offer definition

Recommended v1 lifecycle:
1. a qualifying progression event occurs
2. the engine checks player eligibility for a new offer
3. the offer becomes pending for that player
4. the player receives a clickable message
5. the player opens the ascension GUI
6. the player selects exactly one reward
7. the selection is persisted
8. the offer becomes resolved and cannot be changed

Optional behavior:
- pending offers may remain until chosen
- reminder notifications may repeat if configured
- v1 should keep only one pending offer visible at a time per player and queue later offers if needed

### 5A.2A Offer Definition Identity vs Runtime Instance Identity

Ascension offers need two separate identity layers.

Definition identity:
- the offer definition ID identifies the reusable offer template from datapack content

Runtime instance identity:
- each player-facing granted offer is tracked by a runtime instance key
- v1 canonical instance key should be `(player UUID, offer definition ID, source progression key)`
- the source progression key should be the stage ID, pressure tier key, explicit rule source ID, or another canonical grant source when available
- if no distinct source progression key exists, the engine may fall back to the offer definition ID as the source key for v1

Rules:
- `offer_repeat_policy = once_per_player` is the safe default: any pending or resolved instance of the same offer blocks another grant to that player, regardless of source key
- `offer_repeat_policy = once_per_source` is the explicit advanced repeatable mode: grant behavior is idempotent on runtime instance identity, while a genuinely different source progression key may create another instance
- reminders, pending-state checks, forfeiture state, and resolution state must attach to the runtime instance identity
- duplicate grant attempts for the same runtime instance must not create a second pending offer
- closing the choice screen never consumes or deletes a pending offer

### 5A.3 Trigger Sources and Scope

### 5A.3A Pressure Tier Terminology

For v1, `pressure tier` is always an optional external or pack-defined progression scalar.

Rules:
- it is not a required built-in World Awakened core subsystem in v1
- packs may map it from external mods, custom rules, or other pack-defined logic
- if a pack does not define or expose pressure-tier context, pressure-tier conditions simply evaluate false or do not match

Offers may be triggered by:
- stage unlock
- pressure tier increase
- Apotheosis world tier increase
- explicit `grant_ascension_offer` rule action

Recommended v1 trigger path:
- stage unlock
- optionally pressure-tier threshold if that system exists in the pack

Scope rules:
- ascension offers are player-scoped
- even in `GLOBAL` world progression mode, each player resolves their own ascension rewards
- shared or world-global ascension selection is out of scope for v1

### 5A.4 GUI and Chat Entry Flow

Required UX:
- when a new offer becomes available, send a chat or system message
- the message includes clickable text that opens the ascension GUI
- the GUI shows offer title, description when provided, and a small candidate set

Each reward card should show:
- display name
- short description
- icon
- optional rarity or style hints

Selection rules:
- selecting a reward requires explicit confirmation
- the client only requests the selection
- the server validates pending state, reward eligibility, and lockout rules
- once confirmed, the GUI closes or updates to resolved state

#### 5A.4A Presentation and acknowledgement

The real screen shows an immutable view of the active personal offer. Its ordered cards carry localisable names, descriptions, validated icon references, optional rarity IDs, labels and colours, and separate signed effect summaries. Configured values come from the reward definition. Generated candidates use the persisted resolved definition including its numerical values. Preview, re-opening, resizing, resource reload and drawing must never invoke the gameplay roll. Preserve candidate order and frozen choices when saving or explicitly reopening an instance.

Selecting a card changes only client focus and selection. Confirm Ascension sends the reward and runtime instance IDs, a server-issued view revision and a per-attempt request ID. A server view belongs to one connected player, pending runtime and datapack generation. Only the active instance can be confirmed through the screen. A new opening, replacement or datapack reload invalidates an older view. Eligibility, membership, lockout and authoritative application remain in the server choice path. Commands retain their explicit administrative semantics.

The client waits for a matching result without resubmitting. A rejected choice produces a localised explanation. Recoverable failures allow a new selection and stale views close. Acceptance follows the committed choice and reconciliation. Only then may completion play. Animations are disposable and never alter persistence. Escape or Decide Later before confirmation leaves the offer pending. Pending reminders on login respect the existing notification and reminder switches.

The optional offer field `theme` overrides the world's `ascension_theme` setting. Both are namespaced identifiers. Missing offer assignments inherit. Missing world settings default to `worldawakened:default`. The client resolves available resources in offer, world, bundled order and retains a basic texture-independent screen if all fail. [Ascension themes](ASCENSION_THEMES.md) defines presentation, resource reload, controls, sound and animation options. The global and per-offer editor pickers accept installed or manually entered IDs. Preview reuses the real interface with isolated deterministic examples, without sending a claim or writing campaign state.

### 5A.5 Persistence Rules

Ascension state is player-scoped persistent data.

Persist:
- pending offer IDs
- resolved offer IDs
- chosen reward IDs
- forfeited reward IDs by offer
- unlock timestamps
- source stage or tier metadata for audit and debug

Hard rules:
- chosen rewards are permanent unless future admin or debug tooling explicitly revokes them
- forfeited rewards from a resolved offer must never reappear for that same offer
- operator/admin reversal must be explicit; low-level reward removal and runtime-offer reopen/clear paths must not be conflated
- if a chosen reward definition is later removed, the saved chosen reward ID remains recorded, the effect is no longer applied once reconciliation detects the missing definition, no automatic substitution occurs, and a structured warning should be emitted for operators in validation/debug output
- a generated reward persists its fully resolved component parameters and final generated display name in the player offer instance; a reload, configured-effect descriptor edit, or generated-name limit edit never rewrites an existing pending or chosen reward

### 5A.6 Reward Definition Schema

Ascension rewards are named datapack-authored definitions composed from ascension components.

Each reward definition should support:
- `id`
- `display_name`
- `description`
- `icon`
- `enabled`
- `components[]`
- `rarity`
- `tags[]`
- `tier_weight` or `offer_weight`
- `unique_group`
- `exclusion_tags[]`
- `requires_conditions[]` (shared condition nodes from Section `3C`)
- `forbidden_conditions[]` (shared condition nodes from Section `3C`)
- `ui_style`
- `max_rank` (reserved for future, default `1`)

Design rule:
- datapacks define what reward can appear and when
- datapacks define reward component combinations and parameters
- Java defines what each ascension component type actually does
- component duplicate/conflict/ordering semantics must follow shared composition rules in Section `3E`
- `offer_weight` is used when selecting rewards within a concrete offer candidate set
- `tier_weight` is used only for higher-level tier or pool-driven reward generation when that generation mode exists

Identity boundary:
- reward ID is the authored identity used by offers, persistence, and inspect/debug output
- component types are behavior primitives and are not the user-facing reward identity
- reusable configured Ascension effects may provide presentation-only `name_descriptor` and `description` fields. Generated names use only descriptors from the final resolved effects, ordered by power with deterministic tie resolution; they do not alter selection, rarity, ownership, or component execution.

### 5A.7 Ascension Component Types

Examples of v1 ascension component types:
- `max_health_bonus`
- `movement_speed_bonus`
- `armor_bonus`
- `attack_damage_bonus`
- `knockback_resistance_bonus`
- `luck_bonus`
- `xp_gain_bonus`
- `loot_quality_bonus`
- `debuff_resistance`
- `fire_resistance_passive`
- `extra_revival_buffer`
- `night_vision_passive`
- `fall_damage_reduction`
- `healing_efficiency_bonus`
- `hostile_wall_sense`
- `elite_detection`
- `invasion_reward_bonus`
- `mutation_resistance_bonus`

All ascension component applications must be:
- permanent
- server-authoritative
- safely reapplied on login and respawn when needed
- inspectable through debug tools

All 30 built-in player components are implemented. The repeatable `worldawakened:attribute_modifier` resolves a registered attribute and a Minecraft operation. Each reward index owns a stable modifier ID. The server rebuilds these transient modifiers from saved claims on login, respawn and reconciliation. Removal targets owned modifiers only. Card summaries and inspection use translated names and raw or percentage displays. The journal combines matching operations using Minecraft stacking rules. See [registered attributes](DATAPACK_AUTHORING.md#registered-player-attributes). The [component reference](COMPONENT_REFERENCE.md#4-ascension-components) specifies the authoritative values, units, limits and triggers. The server projects chosen, unsuppressed components onto owned attribute modifiers and a passive state rebuilt on reconciliation. Active passives are cleared when disabled. A reload refreshes online owners. XP fractions live only until the next reconciliation.

Hostile and elite detection send private, short-lived entity IDs within 16 blocks. Loot detection points to an unopened loot-table container within 12 blocks. These effects never set global entity glow or open a container. The new detection payload requires matching client and server builds.

Loot quality scales only additive World Awakened item chances. The pressure reward adds to this bonus on eligible entity kills during active pressure and increases positive kill XP. It creates no completion payout, bypass of profile gates or changes to external loot. Both use existing player attribution. The pressure multiplier on spawned mobs is unaffected.

### 5A.8 Offer Definition Schema

Ascension offers are datapack objects that map progression context to a candidate reward pool.

Fields:
- `id`
- `display_name`
- `description`
- `enabled`
- `trigger_conditions[]` (shared condition nodes from Section `3C`)
- `stage_filters`
- `pressure_tier_filters`
- `apotheosis_tier_filters`
- `choice_count`
- `selection_count`
- `candidate_rewards[]`
- `candidate_reward_tags[]`
- `offer_mode`
- `weighting_rules`
- `ui_priority`
- `allow_duplicates_across_players`
- `offer_repeat_policy`
- `reward_repeat_policy`

Offer modes:
- `explicit_list`
- `weighted_from_pool`
- `weighted_from_tag_group`

Recommended v1:
- `selection_count = 1`
- `explicit_list` and `weighted_from_pool` only

Weighted pool and tag draws use one server-only random UUID per save, the player UUID and the offer ID. The canonical Overworld world_progression record stores ascension_draw_id. On startup or an earlier weighted draw, a new or missing identity is marked dirty and flushed once before use. Existing hands and reward history remain authoritative. Copying the save copies the identity. Authored candidates keep their order and weighted tag additions use ascending namespaced ID for stable sampling without replacement. Explicit and generated choices retain their own selection rules.

### 5A.9 Selection and Lockout Rules

Rules:
- a player may select exactly one reward from an offer
- once selected, the offer becomes resolved
- all unchosen rewards in that offer become permanently forfeited
- `reward_repeat_policy = block_all` means previously chosen and previously forfeited rewards do not appear again for that player later
- `reward_repeat_policy = allow_forfeited_only` means forfeited rewards may reappear later, but chosen rewards remain blocked
- `reward_repeat_policy = allow_all` means previously chosen and previously forfeited rewards may both reappear later if the authored offer logic still selects them
- `unique_group` may block future similar rewards

Suggested evaluation precedence:
1. already chosen reward exclusion
2. forfeited reward exclusion
3. `unique_group` exclusion
4. `requires_conditions` and `forbidden_conditions`
5. weighted selection or explicit display ordering

### 5A.10 Runtime Application Rules

Chosen rewards are the source of truth. Live effects are derived from saved chosen rewards.

Required reapplication points:
- player login
- player respawn
- datapack reload when reward definitions remain valid
- dimension change only if an effect implementation requires refresh

Offer availability and personal qualification:
- each enabled offer must have an explicit availability source: a World Phase link (`stage_filters`) or an explicit trigger/rule action that grants the offer
- empty offer conditions do not implicitly grant an offer
- bundled Standard offers follow the Ignition, Fracture, and World Awakened phase unlocks and default to `once_per_player`
- phase unlock evaluation covers every currently online eligible player; login and respawn reconcile still-missing phase-linked offers for players who were offline
- A completing criterion grant runs the live advancement pipeline immediately. Login and party changes check completed advancement IDs against enabled personal one-shot triggers still unconsumed by the current owner and editor milestone groups.
- Recovery checks completed advancements in completion order. Each required group uses the earliest grant among its alternatives. Equal timestamps retain compiled priority order. Recovery uses the normal matcher and action pipeline restricted to those candidates. Sharing an advancement ID does not replay world triggers, ordinary repeatable triggers or generic event rules.
- A queued phase banner only ages on client ticks where its HUD layer rendered. Journal acknowledgement and ordinary datapack refresh leave the queue intact. An explicit reset, owner switch or logout clears stale banners.

Application model:
- rewards grant persistent player state or modifiers
- component handlers reconcile active bonuses from saved selections
- player reward reconciliation must be additive-first
- reconciliation may apply, refresh, or remove only World Awakened-owned modifiers/effects identified by stable WA-owned keys
- reconciliation must not clear, replace, or normalize third-party modifiers/effects from vanilla or other mods
- if an external attribute/effect carrier required by a WA component is unavailable or cannot be safely owned, that component must fail closed with structured diagnostics and must not corrupt unrelated player state
- client-side visual affordances for long-lived passive rewards must use WA-owned client visual carriers driven from synced WA-owned state, not shared vanilla effect slots or player options
- repeated login or respawn must not duplicate stack the same reward component outcomes
- if a chosen reward definition is missing during reconciliation, its saved ID remains recorded but its live effect is not applied

### 5A.10A Player Reward Ownership and Carrier Reconciliation Contract

World Awakened player reward reconciliation must be additive-first and ownership-scoped.

Hard rules:
- saved chosen reward IDs remain the source of truth for permanent reward ownership
- World Awakened may apply, refresh, reconcile, or remove only World Awakened-owned state, including WA-owned modifiers, WA-owned carrier entries, WA-owned flags, and other WA-tracked runtime state
- where live effects or passives are represented through a WA-owned carrier model, reconciliation must target carrier state rather than broadly mutating shared vanilla or third-party effect surfaces
- World Awakened must not clear, normalize, rebuild, or overwrite the full player attribute/effect surface
- World Awakened must not remove third-party or vanilla attribute modifiers/effects unless a future explicitly documented compat path allows it
- every World Awakened-applied persistent modifier, carrier entry, or equivalent contribution must use a stable World Awakened-owned identity key
- components that depend on optional runtime surfaces must declare or document that dependency clearly enough for validation, debugging, and future compat expansion
- reconciliation must target World Awakened-owned contributions by stable identity, not by broad attribute wipe, effect-category wipe, or foreign-state normalization
- repeated login, respawn, suppression change, and reconcile passes must not duplicate-stack World Awakened-owned contributions

Failure behavior:
- if a reward component requires a WA-owned carrier type that does not yet exist for that behavior class, the component must fail closed until such a carrier exists
- if a required external attribute, effect channel, visual channel, or compat hook is missing, the affected World Awakened component must fail closed
- failure of one World Awakened reward component must not corrupt unrelated player state or remove unrelated third-party state
- failures must emit structured diagnostics with player, reward, and component identity where possible

Design rule:
- reward ownership is permanent saved state
- carrier state is WA-owned runtime application state derived from saved ownership plus other WA-owned policy state such as suppression
- live effects, modifiers, or visuals are projections from WA-owned carriers where supported

### 5A.10AA WA-Owned Carrier Model

World Awakened may use owned carrier models as the runtime application surface for passive reward effects.

Purpose:
- preserve strict ownership boundaries
- avoid broad mutation of shared vanilla or third-party effect surfaces
- support safe reconciliation, suppression, and debug inspection
- separate saved ownership state from live applied state

Hard rules:
- carrier state is derived from saved chosen rewards and other WA-owned runtime policy state
- carrier state is World Awakened-owned runtime state
- carriers must use stable WA-owned identities
- reconciliation may rebuild or refresh carrier state, but must not mutate foreign state outside WA-owned identities
- carrier rebuilds must be deterministic
- carrier failure must disable only the affected component or branch, not unrelated reward ownership state

Carrier classes may include:
- gameplay/passive carriers for server-authoritative passive behavior
- visual/client carriers for client-facing visual behavior where direct use of shared effect surfaces would violate ownership safety

Carrier behavior rule:
- World Awakened does not treat broad vanilla potion-effect application as the default ownership model for passive rewards
- reward components must use the safest available WA-owned application surface:
  - stable WA-owned attribute modifiers where appropriate
  - WA-owned gameplay/passive carriers for server-authoritative passive behavior
  - WA-owned visual/client carriers for client-facing visual behavior
  - otherwise fail closed until a safe owned carrier exists

Night-vision style visual rule:
- effects whose primary behavior is client visual presentation must not rely on shared foreign vanilla effect state when World Awakened needs ownership-safe reconciliation, suppression, or removal
- such effects should use a WA-owned client visual carrier synchronized from server-authoritative WA-owned state
- until a safe WA-owned visual carrier exists, these components fail closed

Performance rule:
- carrier systems must be event-driven and reconciliation-based
- carrier rebuilds occur only on ownership-changing or lifecycle-changing events such as login, respawn, reward selection change, suppression change, datapack reload, and other explicitly documented reconcile points
- carrier systems must not require broad per-tick rescans of all owned rewards/components for normal operation
- client visual carriers must synchronize on state change, not every tick

Current implementation contract:
- ascension reconciliation currently supports WA-owned attribute modifiers plus WA-owned passive carriers for `fire_resistance_passive` and `night_vision_passive`
- `fire_resistance_passive` is enforced through a WA-owned server runtime carrier that blocks fire-tagged incoming damage
- `night_vision_passive` is enforced through a WA-owned client visual carrier driven from synced owned-carrier state and the client lightmap path; it does not occupy the shared vanilla `NIGHT_VISION` effect slot
- when the client already has real vanilla/modded `NIGHT_VISION`, the WA-owned night-vision carrier yields to the vanilla-owned runtime surface instead of double-stacking
- future mutation and other subsystem effect handlers must route refreshable/revocable runtime effects through the same owned-carrier model

### 5A.10B Ascension Reward Suppression (v1)

World Awakened supports temporary suppression of chosen ascension rewards.

Purpose:
- allow players to temporarily disable unwanted or situational reward effects
- preserve permanence of reward ownership while improving usability
- avoid cases where a chosen reward harms moment-to-moment gameplay experience

Hard rules:
- suppression does not remove ownership
- suppression does not change chosen reward identity
- suppression does not reopen an offer
- suppression does not clear forfeiture state
- suppression affects only live application of reward effects
- suppressed rewards remain recorded in saved player ascension state
- suppression and re-enabling must be server-authoritative

v1 suppression model:
- suppression is reward-scoped by default
- component-level suppression is allowed only when the component type and component metadata declare safe support
- if a reward contains no independently suppressible components, suppression applies to the whole reward
- if a reward contains grouped components, those components suppress together according to shared composition rules

Design rule:
- reward ownership is permanent
- live reward application is suppressible where safe
- suppression is a usability control, not a respec system

### 5A.10C Suppression Scope and Component Rules

Suppression state may exist at two levels.

Reward-level suppression:
- always valid
- disables live application of the reward as a whole

Component-level suppression:
- optional
- allowed only when the component type and component metadata allow component-level suppression
- must not violate grouped suppression rules
- must not leave the reward in an invalid partial state

Component suppression hard rules:
- component entries may declare `suppressible_individually: true|false`
- component entries may declare `suppression_policy: reward_only | independent | grouped`
- component entries may declare `suppression_group` when using grouped suppression
- default behavior is `reward_only`
- component-level policies (`independent` and `grouped`) require `suppressible_individually=true` on that component entry
- grouped suppression requests must resolve deterministically to the full linked group
- invalid partial suppression states are rejected and must not apply

Examples:
- `movement_speed_bonus`: may be independently suppressible
- `night_vision_passive`: may be independently suppressible
- elemental/summon package components: typically grouped, not independently suppressible
- companion/helper components in grouped packages: suppress together as one group

### 5A.10D Persistence and Reconciliation Rules for Suppression

Suppression state is player-scoped persistent state.

Persist:
- suppressed reward IDs
- suppressed component keys per reward when component-level suppression is used
- suppression timestamps for inspect/debug audit output

Reconciliation rules:
- login, respawn, datapack reload, and manual reconcile must respect suppression state
- suppressed rewards/components must not apply live effects while suppressed
- re-enabling a suppressed reward/component must re-enter normal reconciliation and apply only World Awakened-owned state
- repeated suppression or re-enable operations must not duplicate-stack effects
- suppression must not remove or rewrite foreign vanilla or third-party state

Failure behavior:
- if a reward or component cannot be safely suppressed independently, reject the suppression request
- if a referenced suppressed reward/component definition is missing, preserve suppression state and emit structured diagnostics
- failures disable only the affected suppression branch and must not corrupt reward ownership state

### 5A.10E Suppression Command and UX Surface (v1)

v1 command support:
- `/wa ascension suppress reward <player> <reward_id>`
- `/wa ascension unsuppress reward <player> <reward_id>`
- `/wa ascension suppress component <player> <reward_id> <component_key>`
- `/wa ascension unsuppress component <player> <reward_id> <component_key>`
- `/wa ascension reconcile <player>`
- `/wa ascension inspect <player>`

`component_key` command format:
- canonical form: `index|namespace:component_type` (example: `0|worldawakened:movement_speed_bonus`)
- index-only shorthand (example: `0`) is accepted
- inspect/suggestion output should provide canonical keys

Player-safe self-service may optionally include:
- self-targeted suppress/unsuppress commands when server policy allows
- GUI toggles for suppressible rewards/components in a future client UX pass

Required inspect output:
- chosen reward IDs
- whether each reward is active or suppressed
- whether any components are independently suppressed
- whether suppression was rejected due to grouping or component-support rules
- live-applied versus owned-but-suppressed state

Design rule:
- player-facing output should clearly distinguish:
  - owned
  - active
  - suppressed
  - missing definition
  - degraded or skipped component state

### 5A.11 Validation and Debug Expectations

On datapack reload (and config reload for config-owned settings), validate:
- duplicate reward IDs
- duplicate offer IDs
- missing reward references
- `choice_count < 1`
- `selection_count != 1` in v1
- no valid candidate rewards after filtering
- empty `components[]`
- unknown component types
- invalid component parameters
- incompatible component compositions
- duplicate component types when duplicates are unsupported
- component compositions with no valid runtime result
- invalid icon references
- contradictory or impossible conditions
- offers that can never trigger

All ascension condition/action and component composition validation semantics must stay aligned with shared contracts in Sections `3C`, `3D`, `3E`, and `3F`.

Required debug and command support:
- `/wa ascension list <player>`
- `/wa ascension pending <player>`
- `/wa ascension open <player>`
- `/wa ascension grant_offer <player> <offer_id>`
- `/wa ascension choose <player> <instance_id> <reward_id>`
- `/wa ascension active <player> <reward_id>`
- `/wa ascension suppress reward <player> <reward_id>`
- `/wa ascension unsuppress reward <player> <reward_id>`
- `/wa ascension suppress component <player> <reward_id> <component_key>`
- `/wa ascension unsuppress component <player> <reward_id> <component_key>`
- `/wa ascension reconcile <player>`
- `/wa ascension revoke <player> <reward_id>`
- `/wa ascension reopen <player> <instance_id>`
- `/wa ascension clear <player> <instance_id>`
- `/wa ascension inspect <player>`
- `/wa debug reset player <player> ascension`
- `/wa debug clear player <player> ascension_instance <instance_id>`

Inspect output should show:
- pending offers
- resolved offers
- chosen rewards
- forfeited rewards
- active permanent effects
- source stages or tiers for each reward

Debug trace should be able to explain:
- why an offer triggered
- why a reward was eligible or ineligible
- whether a reward was filtered by forfeiture, `unique_group`, or missing definition state
- whether a reward revoke reopened one or more resolved offer instances
- whether an operator/debug clear removed pending history, resolved history, or both

Example ascension inspect/debug lines:
- `Chosen Ascension Reward: my_pack:unyielding_hunter`
- `Components: hostile_wall_sense, debuff_resistance, attack_damage_bonus`

### 5A.12 v1 Recommendation

Keep the first implementation tight:
- trigger offers from stage unlocks
- allow one pending offer at a time per player
- open GUI from clickable chat message
- show 2 or 3 rewards
- allow exactly 1 choice
- keep rewards passive and permanent
- do not allow rerolls, expiry, or rank upgrades in v1

Hard line:
- datapacks choose which rewards can appear and when
- datapacks author component compositions
- Java defines how ascension component types function
- player choice is permanent and exclusive per offer
- forfeited options stay lost

---

## 5B. Difficulty and Challenge Modifiers

World Awakened exposes two optional scalar layers for operator/player tuning:
- global difficulty modifier (world-scoped baseline)
- challenge modifier (optional layer with scope and policy controls)

Hard contract:
- these systems affect only World Awakened-owned numeric difficulty outputs
- these systems never mutate stage unlock/progression state
- these systems never change trigger eligibility or trigger execution identity
- scalar composition is deterministic and resolved through one shared provider

### 5B.0 Phase 6 Scope Boundary (Normative)

Phase 6 implements only:
1. conservative spawn-pressure scalars and category modifiers
2. optional per-dimension pressure baselines
3. shared effective-difficulty scalar provider
4. global difficulty modifier config and command surface
5. optional challenge modifier scope/policy/bounds/step/cooldown handling with optional vote flow
6. rule-engine runtime guardrails (`maximum_rules_evaluated_per_event`, `maximum_actions_per_rule`)
7. debug/evaluate/inspect surfaces for pressure/difficulty/challenge

Phase 6 must not add:
- new progression systems or hidden pressure-tier progression
- stage unlock/progression changes driven by difficulty/challenge
- trigger eligibility changes driven by difficulty/challenge
- full spawn-engine replacement
- retroactive mutation or retroactive pressure application to already-loaded entities
- duplicate subsystem-specific scalar composition code

### 5B.1 Hard Semantic Rule: Allowed and Disallowed Effects

Global and challenge modifiers may affect only World Awakened-owned numeric difficulty outputs.

Explicitly allowed in Phase 6:
- spawn-pressure scalar outputs
- category pressure modifiers
- World Awakened-owned mutation intensity/chance/weight outputs explicitly wired to the shared scalar provider
- World Awakened-owned invasion pressure-event scaling parameters (for example active-event pressure modifiers) explicitly wired to the shared scalar provider
- other World Awakened-owned chance/weight/intensity outputs explicitly wired to the shared scalar provider

Difficulty and challenge modifiers must never affect progression contracts:
- stage unlock logic
- progression trigger eligibility
- stage advancement state

Explicitly disallowed:
- stage unlock state
- stage progression state
- trigger eligibility
- one-shot/cooldown rule identity semantics
- non-World Awakened foreign system state
- unrelated vanilla or modded runtime state

Any future subsystem that wants difficulty/challenge influence must opt in explicitly through the shared scalar provider contract.

### 5B.2 Global Difficulty Modifier

Purpose:
- operator-controlled world baseline intensity scalar
- tuning without datapack edits

Scope:
- world-scoped only
- config and authorized command controlled
- applies across progression modes (`GLOBAL`, `PER_PLAYER`)

Required config shape:
```toml
[difficulty.global]
enabled = true
value = 1.0
min_value = 0.75
max_value = 1.50
```

Behavior:
- if disabled, resolved global modifier is `1.0`
- active value must stay within configured bounds
- invalid default/bounds emits `WA_DIFFICULTY_GLOBAL_INVALID`
- persisted value outside updated bounds is clamped on load with structured warning
- reset returns to configured default (or explicit canonical reset target when policy defines one)

### 5B.3 Optional Challenge Modifier System

Purpose:
- accessibility lowering when policy allows
- opt-in escalation for stronger players when policy allows
- mixed-skill support without datapack edits

Supported scope modes:
- `auto`
- `player`
- `world`

Required config shape:
```toml
[difficulty.challenge]
enabled = true
scope_mode = "auto" # auto | player | world
allow_player_adjustment = true
allow_raise = true
allow_lower = true
default_value = 1.0
min_value = 0.75
max_value = 1.50
step = 0.10
cooldown_minutes = 120
max_changes_per_player = 5
max_world_changes = 10
require_vote_in_global = true
vote_threshold = 0.60
vote_timeout_seconds = 120
admin_override = true
```

Behavior:
- if disabled, resolved challenge modifier is `1.0`
- challenge value is bounded and step-constrained
- requests must respect scope mode, permissions, policy gates, cooldown, usage caps, and vote requirements when enabled
- persisted value outside updated bounds is clamped on load with structured warning

### 5B.4 Scope Resolution Rules

`auto` resolution:
- `GLOBAL` progression mode should prefer world scope unless policy explicitly defines otherwise
- `PER_PLAYER` progression mode should prefer player scope unless policy explicitly defines otherwise
- if no valid scope is resolvable, reject with diagnostics

Forced modes:
- `player` requires player-scope-capable context and allowed policy
- `world` requires world-scope-capable context and allowed policy

Safety rules:
- unsupported or invalid combinations must reject with diagnostics
- use `WA_CHALLENGE_SCOPE_INVALID` for invalid scope configuration/resolution
- use `WA_CHALLENGE_MODE_UNSUPPORTED` for unsupported mode combinations
- do not silently switch to another scope after command parsing without reporting it

### 5B.5 Bounds, Step, Cooldown, and Usage Semantics

Policy gates:
- `allow_player_adjustment`
- `allow_raise`
- `allow_lower`
- `max_changes_per_player`
- `max_world_changes`
- `cooldown_minutes`

Step legality and numeric stability:
- values must align to the configured step grid relative to policy baseline (`default_value` and bounds contract)
- do not validate legality with raw double-equality comparisons
- use stable decimal math or integer step-unit normalization
- invalid step/cooldown config emits `WA_CHALLENGE_STEP_INVALID`

Commit semantics:
- failed or rejected requests do not consume cooldown
- failed or rejected requests do not increment usage counters
- only successful committed changes consume cooldown and usage

Tracking buckets:
- world-scoped challenge writes track world cooldown/usage
- player-scoped writes track per-player cooldown/usage
- vote state is tracked separately when vote mode is enabled

### 5B.6 Vote Flow for World Scope

Vote flow in Phase 6 applies only to world-scoped challenge changes when required by policy.

Vote lifecycle state must include:
- pending target value
- initiator identity when relevant
- start time and timeout
- voter eligibility snapshot or explicit eligibility policy reference
- yes/no tallies
- final resolution state

Vote behavior:
- no overlapping active votes for the same world challenge target bucket
- expired votes fail cleanly and apply no change
- successful vote applies exactly one committed challenge change
- failed or expired vote does not consume challenge cooldown/usage unless policy explicitly says otherwise
- admin/operator vote bypass is allowed only when `admin_override` policy allows it

Vote validation:
- if vote is required but vote config is missing/invalid, emit `WA_CHALLENGE_VOTE_CONFIG_INVALID`
- disable the affected vote path or challenge branch by policy
- never half-enable a broken vote branch

### 5B.7 Persistence Model and Load Behavior

World-scoped persisted state includes:
- global difficulty modifier current value
- world challenge value (when world scope is used/enabled)
- world challenge cooldown/usage state
- active vote state when vote flow is enabled
- world-level provenance/audit fields needed for debug output

Player-scoped persisted state includes:
- per-player challenge value (when player scope is used/enabled)
- per-player challenge cooldown/usage state
- player-level provenance/audit fields needed for debug output

Load behavior:
- clamp out-of-range persisted values to safe bounds
- emit structured warnings for clamped/migrated values
- clear invalid transient vote state safely when config no longer supports it
- never crash world load solely because challenge state became invalid

### 5B.8 Shared Effective-Difficulty Scalar Provider Contract

World Awakened must use one shared service (for example `EffectiveDifficultyScalarService`) for Phase 6 scalar composition.

Architecture rules:
- all Phase 6 consumers resolve through this shared service
- no subsystem may reimplement composition order locally
- composition order is fixed and deterministic

Required conceptual inputs:
- `base_wa_value`
- `dimension_pressure_baseline` (Phase 6 pressure paths)
- `global_difficulty_modifier`
- `challenge_modifier`
- `integration_scalars` (optional, commonly `1.0` in Phase 6)
- clamp policy and hard caps

Required order for spawn-pressure paths:
```text
effective_spawn_pressure =
  base_pressure
  * dimension_pressure_baseline
  * global_difficulty_modifier
  * challenge_modifier
  * integration_scalars
```

This composition order is canonical and must not be reordered by subsystem code.

Rules:
- missing dimension baseline defaults to `1.0`
- dimension baseline is applied before global/challenge/integration layers
- final value is clamped by hard safety caps before use

Required debug breakdown payload from the provider:
- `base_value`
- `dimension_baseline`
- `global_modifier`
- `challenge_modifier`
- `integration_scalars` (named)
- `unclamped_effective_value`
- `clamped_effective_value`
- `clamp_reason` (when applicable)
- `challenge_scope_used`
- `policy_gates_consulted`
- provenance/source fields suitable for inspect/debug output

### 5B.9 Command Surface (Phase 6)

Required commands:
- `/wa difficulty global get`
- `/wa difficulty global set <value>`
- `/wa difficulty global reset`
- `/wa difficulty personal get`
- `/wa difficulty personal set <value>`
- `/wa difficulty world get`
- `/wa difficulty world set <value>`
- `/wa difficulty vote yes`
- `/wa difficulty vote no`

Command rules:
- reject unauthorized callers
- reject out-of-bounds and step-invalid values
- reject invalid/unsupported scope combinations
- reject disallowed policy transitions (raise/lower disallowed, adjustment disabled, usage exhausted)
- reject writes during active cooldown
- reject vote commands when no eligible vote is active
- surface exact rejection category (bounds, scope invalid, policy disallow, cooldown, usage exhausted, vote required/inactive, unauthorized, unsupported mode)
- successful writes persist immediately to the correct world/player bucket

### 5B.10 Validation and Failure Rules

Validate and report:
- invalid global defaults/bounds
- invalid challenge scope/mode combinations
- invalid challenge min/max/default configuration
- invalid challenge step/cooldown configuration
- vote-required paths with invalid vote configuration

Canonical diagnostics:
- `WA_DIFFICULTY_GLOBAL_INVALID`
- `WA_CHALLENGE_SCOPE_INVALID`
- `WA_CHALLENGE_BOUNDS_INVALID`
- `WA_CHALLENGE_STEP_INVALID`
- `WA_CHALLENGE_VOTE_CONFIG_INVALID`
- `WA_CHALLENGE_MODE_UNSUPPORTED`

Failure behavior:
- fail closed at object/branch level where possible
- keep unrelated subsystems running
- do not replace canonical diagnostics with vague generic codes when a canonical code exists

### 5B.11 Shared Design Rules and API Contract

Design rules:
- progression controls unlock state and trigger eligibility
- global/challenge modifiers control only bounded World Awakened-owned numeric intensity layers
- shared scalar provider is the single composition source of truth

Conceptual API contract:
- `getEffectiveDifficultyScalar(world, player?, context)`
- `getPressureScalarBreakdown(world, player?, dimension, position?, context)`

---

## 6. Apotheosis World Tier Support

Goal:
Integrate Apotheosis World Tiers when present, without introducing hard dependency.

### 6.1 Runtime Activation

Apotheosis integration active only if:
1. Apotheosis mod is loaded
2. `compat.apotheosis.enabled = true`
3. Integration profile and rules are enabled

If any gate fails:
- Apotheosis-specific conditions evaluate false or are skipped
- data errors become validation warnings where appropriate
- no crashes

### 6.2 v1 Scope

World tier can be used as:
- condition provider
- stage unlock trigger provider
- scalar input for mutators/spawn pressure
- scalar input for loot
- scalar input for invasions

### 6.3 Supported Condition Semantics

- `current_apotheosis_world_tier == X`
- `current_apotheosis_world_tier >= X`
- `current_apotheosis_world_tier in [a,b,c]`

### 6.4 Mapping Modes

- `independent`: stages and tiers separate, rules can reference both
- `derived_stage`: configured tier thresholds unlock stages
- `scalar`: tier only modifies numeric scaling
- `hybrid`: derived stage + scalar modifiers together

`derived_stage` runtime contract:
- `integration_profiles.stage_hooks[]` may contain `worldawakened:tier_threshold_unlock`
- `parameters.tier` is treated as a minimum threshold (`>=`)
- `parameters.unlock_stage` identifies the WA stage to unlock
- reconciliation is server-authoritative and idempotent
- reconciliation runs on player login/respawn and on a bounded periodic server-level pass so external Apotheosis tier changes are picked up without requiring a WA-specific command
- direct tier-aware conditions/filters remain available for advanced packs even when `derived_stage` is used as the primary authoring path

### 6.5 Safety Rules

- no hard class references without safe gating
- integration code isolated in `compat.apotheosis`
- log when Apotheosis-tagged data is skipped
- integration remains read-only unless explicit upstream API contract requires writes

### 6.6 Apotheosis Loot Compatibility Rules

When Apotheosis integration is active, World Awakened must treat Apotheosis world-tier loot behavior as authoritative for Apotheosis-managed tier-gated loot outcomes.

Authority rules:
- Apotheosis remains authoritative for its own world-tier chest loot scaling
- Apotheosis remains authoritative for affix loot generation
- Apotheosis remains authoritative for gem-related loot generation
- Apotheosis remains authoritative for any other Apotheosis-owned tier-gated loot outcomes
- World Awakened may extend loot results, but must not replace or suppress Apotheosis-owned world-tier behavior

Allowed World Awakened behavior:
- inject additional loot entries
- add bonus pools
- add conditional stage-based rewards
- add conditional mutation or invasion rewards
- scale World Awakened-owned injected rewards using Apotheosis world tier when configured

Forbidden World Awakened behavior while Apotheosis loot compat is active:
- replacing Apotheosis-managed chest loot behavior
- removing Apotheosis tier-gated loot paths
- bypassing Apotheosis world-tier loot conditions
- forcing destructive loot-table replacement on targets known to be affected by Apotheosis world-tier loot handling

Execution and composition rules:
- World Awakened loot behavior must compose with Apotheosis rather than override it
- World Awakened should assume Apotheosis world-tier logic may already have modified loot quality, rarity, or selection weight before World Awakened-owned reward extensions are applied
- World Awakened must treat its own loot effects as additive unless a future explicitly documented compat-safe exception exists

Preferred behavior on Apotheosis-sensitive loot targets:
- `inject`
- `add_bonus_pool`

Restricted behavior on Apotheosis-sensitive loot targets:
- `replace_entries`
- `remove_entries`

If a restricted behavior is encountered:
- validation should emit a structured warning or error
- the profile should be blocked, downgraded to a safe additive mode, or disabled according to the active validation policy
- the engine must never silently destroy Apotheosis tier-gated loot behavior

Apotheosis-sensitive loot target detection:
A loot target is Apotheosis-sensitive when any of the following is true:
- the target is known to be modified by Apotheosis world-tier loot conditions
- the target contains Apotheosis world-tier-gated outcomes
- the target is explicitly marked as Apotheosis-sensitive by compat metadata or future compat registries

Validation requirements when Apotheosis compat is active:
- detect and report unsafe replacement or removal behavior against Apotheosis-sensitive targets
- detect and report incompatible loot profile modes
- detect and report attempted destructive overrides of Apotheosis-owned tier-gated loot paths

Validation output should include:
- World Awakened loot profile ID
- target loot table ID
- blocked or unsafe mode
- canonical error or warning code
- fallback action taken

Recommended canonical diagnostics:
- `WA_APOTHEOSIS_LOOT_OVERRIDE_BLOCKED`
- `WA_APOTHEOSIS_LOOT_MODE_UNSAFE`
- `WA_APOTHEOSIS_LOOT_TARGET_SENSITIVE`

Fallback behavior preference order:
1. block the unsafe operation and log it
2. preserve Apotheosis behavior unchanged
3. apply only safe additive World Awakened rewards when possible
4. otherwise disable the offending World Awakened loot profile branch

Design rule:
Apotheosis world tier and World Awakened progression should synergize, not compete.

That means:
- Apotheosis controls its own tier-based loot progression
- World Awakened adds contextual progression rewards on top
- both systems may influence final rewards without one erasing the other

Future compatibility note:
If a later Apotheosis version exposes explicit compat APIs, metadata, or registries for loot-stage interaction, World Awakened should prefer those over heuristic target detection.

---

## 7. Trigger Engine

A trigger consumes events and emits actions or rule events.

Responsibility split:
- triggers react directly to external events
- rules react to evaluated runtime context snapshots

### 7.1 Trigger Types (v1)

- player enters dimension
- player completes advancement
- entity with configured tag/ID dies
- configured boss dies
- item crafted
- block placed
- block broken
- command/manual debug trigger
- bounded world-day milestone evaluation event
- Apotheosis tier threshold reached
- integration-specific signal event

World-context thresholds remain shared authored conditions rather than hardcoded progression. `worldawakened:world_day_milestone` is a generic once-per-second Overworld evaluation event; an authored `world_day_gte` condition supplies the threshold and normal one-shot trigger state supplies persistence. Distance-from-spawn remains condition-only and event-driven by the surrounding rule context.

### 7.2 Trigger Output Actions

Trigger outputs use the shared action model in Section `3D`.

v1 trigger runtime currently executes the implemented trigger subset:
- `unlock_stage`
- `lock_stage`
- `emit_named_event`
- `increment_counter`
- `send_warning_message`
- `grant_ascension_offer`

Additional shared actions remain valid framework contracts but may be `planned` in trigger execution until promoted.

### 7.3 Trigger Rule Schema

Fields:
- `id`
- `enabled`
- `priority`
- `trigger_type`
- `conditions[]`
- `actions[]`
- `cooldown`
- `one_shot`
- `source_scope: world | player` (v1 trigger subset of Section `3B`)

Execution rules:
- higher priority resolves first
- one-shot triggers persist consumed state
- cooldown keyed by scope and trigger ID
- `conditions[]` entries must use the canonical shared condition node shape (Section `3C`)
- `actions[]` entries must use the canonical shared action node shape (Section `3D`)
- condition/action scope checks are enforced against the declared trigger source scope

### 7.4 Boss Kill Classification

Boss-kill triggers must not rely exclusively on hardcoded entity lists.

Supported boss classification inputs:
- explicit entity ID match
- entity tag match
- datapack-provided boss flag maps
- dedicated compat provider result when available

Resolution order:
1. explicit entity ID rule
2. entity tag match
3. datapack boss flag map
4. integration-provided classification

### 7.5 Selector and Entity Matching Semantics

Selectors determine which entities, mobs, or bosses are targeted by triggers, rules, mutators, and invasion profile context filters.

Supported match types:
- explicit entity ID
- entity tag
- namespace wildcard
- mob category
- datapack boss flag map
- blacklist selectors

Matching precedence:
1. explicit entity ID
2. explicit entity tag
3. namespace wildcard
4. mob category
5. datapack boss flag map
6. default eligibility maps

Combination rules:
- positive selector entries are ORed by default
- blacklist entries always apply as AND exclusions
- blacklist matches always override positive matches

Selector implementations must compile into cached matchers during datapack reload to avoid runtime parsing in hot paths.

---

## 8. Rule Engine

Rules are declarative `conditions -> actions` objects.

### 8.1 Rule Schema

- `id`
- `enabled`
- `priority`
- `conditions[]`
- `actions[]`
- `weight` (for weighted selections)
- `chance`
- `cooldown`
- `execution_scope: world | player | entity | spawn_event` (v1 implemented subset of Section `3B`)
- `tags[]`
- `conditions[]` must use shared canonical condition nodes (Section `3C`)
- `actions[]` must use shared canonical action nodes (Section `3D`)

### 8.2 Condition Types (v1)

Rules consume shared conditions from Section `3C`; they do not define a separate condition model.

Current runtime-implemented subset for `rules`:
- `stage_unlocked`
- `stage_locked`
- `ascension_reward_owned`
- `ascension_offer_pending`
- `current_dimension`
- `current_biome`
- `world_day_gte`
- `player_distance_from_spawn`
- `loaded_mod`
- `config_toggle_enabled`
- `entity_type`
- `entity_tag`
- `entity_not_boss`
- `entity_is_mutated`
- `player_count_online`
- `random_chance`
- `moon_phase`
- `structure_context`
- `invasion_active`

### 8.2A Optional World-Context Condition Semantics

World-context conditions are optional datapack-driven inputs from the shared condition catalog (Section `3C.2`). They must not be treated as primary built-in progression systems.

Supported optional world-context conditions include:
- `world_day_gte`
  - true when world day is greater than or equal to the configured threshold
  - payload uses shared `parameters` with `value` (integer day threshold)
- `player_distance_from_spawn`
  - true when the player's distance from world spawn is within the configured range
  - payload uses shared `parameters` with `min` and/or `max` (inclusive; at least one required)

Design rules:
- these conditions are optional and datapack-driven
- World Awakened progression must not rely on them as primary progression systems
- pack authors may use them to build custom scaling rules where useful
- if a condition cannot be evaluated in the current context, it evaluates false

### 8.3 Action Types (v1)

Rules consume shared actions from Section `3D`; they do not define a separate action model.

Current runtime-implemented subset for `rules`:
- `unlock_stage`
- `lock_stage`
- `grant_ascension_offer`
- `send_warning_message`
- `mark_rule_consumed`
- `set_world_scalar`

Accepted-but-planned deferred action handlers:
- `apply_mutator_pool`
- `apply_stat_profile`
- `inject_loot_profile`
- `trigger_invasion_profile`
- `drop_reward_table`
- `set_temp_invasion_modifier`

### 8.4 Evaluation Guarantees

- deterministic condition parsing and validation
- bounded action queue execution (no infinite loops)
- per-rule cooldown and chance handling
- structured debug trace for rule decisions in debug mode
- shared scope validation before condition/action evaluation
- recursion guard and same-pass reroll protections

### 8.5 Rule Conflict Resolution

When multiple rules, mutators, profiles, or integrations match the same context, the engine must resolve them deterministically.

Rule evaluation order:
1. filter by enabled state
2. filter by config gates
3. filter by integration gates
4. filter by selector, entity, and execution scope matches
5. filter by stage, tier, optional world-context, and datapack conditions
6. sort by priority, highest first
7. apply cooldown validation
8. apply one-shot validation
9. apply chance roll
10. execute actions

Conflict policies:

Stat profile conflicts:
- attribute modifiers stack unless explicitly marked exclusive
- mutators with identical `stacking_group` obey `max_stack_count`
- exclusive mutators cancel lower-priority candidates

Action conflicts:
- `unlock_stage` is idempotent and always safe
- `lock_stage` only succeeds if allowed by config policy
- `grant_ascension_offer` is idempotent per player and offer identity
- `set_world_scalar` uses last-writer-wins after priority sorting

Loot conflicts:
- `replace_entries` overrides inject-style entries unless blocked by integration safety rules
- inject-style entries merge additively unless config forbids them
- when Apotheosis integration is active and a target is Apotheosis-sensitive, World Awakened loot changes must remain additive (`inject`, `add_bonus_pool`) and must not destructively override Apotheosis-owned tier-gated loot behavior

Invasion conflicts:
- if multiple invasion rules trigger simultaneously, only the highest-priority rule executes unless the invasion profile explicitly allows concurrency

Integration conflicts:
- datapack rules always override integration defaults
- explicit datapack configuration takes precedence over integration-provided data

### 8.6 Recursion and Re-evaluation Safety

- rule recursion must be prevented
- repeated evaluation within the same tick must not reroll the same outcome for the same evaluation context
- action execution must not create unbounded self-triggering loops

### 8.7 Rule Execution Contract (Normative)

This section locks exact rule-engine mechanics for deterministic runtime behavior.

#### 8.7.1 Evaluation Buckets by Scope/Context

Rules must compile into scope buckets at reload time:
- `world`
- `player`
- `entity`
- `spawn_event`

Each bucket may include secondary indexes:
- by stage references used in conditions
- by selector/entity/tag usage
- by integration/config gate dependencies

Hard rules:
- a rule is evaluated only in its declared `execution_scope`
- cross-scope fallback evaluation is not allowed
- adding later scopes (`loot`, `invasion`, `event_context`) must preserve the same bucket/index contract

#### 8.7.2 Reload-Time Compilation and Indexing

Rule processing during datapack reload must compile:
- typed condition nodes and parameter validators
- typed action nodes and parameter validators
- scope legality flags
- selector/tag/entity matchers
- stage/integration/config dependency indexes
- priority-sorted candidate lists per scope bucket

Hot-path rule evaluation must not parse raw JSON.

#### 8.7.3 Canonical Rule Pipeline Sequence

For each event pass and selected scope bucket, rules must execute in this exact sequence:
1. acquire immutable event snapshot + scope context
2. fetch precompiled candidate list for the scope bucket
3. filter `enabled`
4. filter config gates
5. filter integration gates
6. filter context/selector eligibility
7. evaluate condition nodes
8. sort by effective priority (stable tiebreaker)
9. enforce cooldown
10. enforce one-shot/consumed flags
11. apply chance
12. enqueue actions
13. resolve bounded action queue
14. persist consumed/cooldown writes
15. emit trace summary

No step may be skipped or reordered by subsystem-specific behavior.

#### 8.7.4 Cache Invalidation and Reload Guarantees

Required invalidation behavior:
- datapack reload invalidates all compiled rule buckets/indexes and rebuilds them atomically
- config reload invalidates dependent gate/index views used by rule matching
- runtime state changes never mutate compiled definitions

Atomicity rule:
- evaluation must use either the old compiled graph or the new compiled graph, never a mixed graph

#### 8.7.5 Single-Pass Meaning for Rule Eligibility

Single-pass means:
- one snapshot per event pass
- eligibility is computed from pre-action snapshot state
- actions from the pass do not cause same-pass candidate expansion/re-evaluation
- newly unlocked stages or state writes only affect future passes

Even if an action would make another rule eligible, that newly eligible rule waits until the next pass.

#### 8.7.6 Debug Trace Attachment Points

A trace record must attach at minimum to:
- pass start (snapshot and scope bucket)
- per-rule decision (`matched`/`rejected` + reason)
- per-action enqueue/dequeue decision
- pass end (state writes and outcome summary)

Trace fields and provenance shape must follow [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md).

### 8.8 Rule Engine Performance Guarantees

This section is normative for hot-path performance behavior.
Detailed limits and guardrails are defined in [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md).

Hard guarantees:
- rule evaluation complexity must be `O(bucket_size)`, never `O(total_rules)`
- rules must be scope-indexed during reload and evaluated from the active scope bucket only
- rule selectors and typed nodes must be compiled during reload
- event pipelines must remain bounded and deterministic
- spawn-time mutation resolution must respect strict mutator/component guardrails

Runtime safety contract:
- no unbounded full-collection scans in event or spawn hot paths
- no runtime datapack JSON parsing in rule or mutator hot paths
- budget exceedance must emit diagnostics and apply policy-defined branch/object handling without crashing unrelated systems
- `maximum_rules_evaluated_per_event` enforcement must truncate at a deterministic boundary and emit `WA_PERF_RULE_EVENT_LIMIT_EXCEEDED` with event/scope/count context
- `maximum_actions_per_rule` enforcement must emit `WA_PERF_RULE_ACTION_COUNT_EXCEEDED` and follow validation policy (warn at minimum; may disable offending object branch by policy)
- no hidden reroll/retry logic may compensate for truncated candidates
- candidate ordering before truncation must already be deterministic (never hash-iteration dependent)

---

## Runtime Evaluation Graph and Execution Semantics

This section is normative. It defines the exact runtime order in which World Awakened evaluates progression, triggers, rules, mutators, loot effects, and invasions.

### Runtime Evaluation Layers

All World Awakened logic executes within explicit runtime layers:

Layer 0: static data load
- datapack object parsing
- codec validation
- selector compilation
- rule graph compilation
- integration activation resolution
- config gate resolution
- validation summary generation

Layer 1: persistent state read
- world stage state
- player progression state
- player ascension state
- invasion state
- cooldown state
- counters and scalars

Layer 2: event capture
- vanilla event hook
- NeoForge event hook
- compat signal hook
- command or debug trigger

Layer 3: trigger evaluation
- trigger rule matching
- trigger cooldown checks
- trigger one-shot checks
- trigger actions emitted

Layer 4: rule evaluation
- generic rules evaluated from current context
- condition tree execution
- bounded action queue built

Layer 5: action application
- stage unlock or lock
- ascension offer grant and reward-state reconciliation
- scalar updates
- mutator application
- invasion scheduling
- loot profile activation
- reward emission

Layer 6: client and debug output
- toasts and messages
- optional debug overlay sync
- command and query output
- structured trace logging

Hard rules:
- later runtime layers must never mutate compiled definitions created by earlier layers during live gameplay
- runtime actions operate on state, not on loaded content definitions

### Event-to-Action Pipeline

All live gameplay events must pass through this canonical flow:
1. receive event context
2. build evaluation context snapshot
3. resolve progression mode context
4. evaluate trigger rules
5. apply trigger outputs
6. evaluate generic rules
7. build bounded action queue
8. resolve action conflicts
9. apply actions
10. emit notifications and debug trace

Evaluation context snapshot must include where applicable:
- world reference
- player reference
- entity reference
- dimension
- biome
- structure context when known
- active stages
- config gates
- loaded integrations
- Apotheosis tier context when active
- global difficulty modifier context
- challenge modifier context (if enabled)
- effective difficulty scalar context
- player ascension state when relevant
- current cooldown state
- random source handle
- event type and event payload

Hard rule:
- the snapshot is immutable for the duration of a single evaluation pass except for explicit state changes applied during action application

This prevents mid-pass rule drift.

### Spawn Event Pipeline

Spawn-path logic must remain tightly bounded and deterministic.

For an eligible spawn event:
1. receive spawn event
2. reject immediately if feature or config gates disable processing
3. build spawn evaluation context snapshot
4. resolve active stage context
5. resolve external scalar context
6. match trigger rules bound to `spawn_event` if any
7. match generic spawn rules
8. collect candidate mutation pools
9. filter by selectors and exclusions
10. filter by boss rules and compat restrictions
11. roll candidate mutators
12. enforce stack and exclusivity constraints
13. apply stat profile changes
14. apply behavioral mutators
15. attach provenance and debug metadata
16. finalize spawn

External scalar context should include when enabled:
- global difficulty modifier
- challenge modifier (resolved per scope)
- effective difficulty scalar
- integration-provided scalars (such as Apotheosis tier scalars when active)

Hard guarantees:
- no datapack parsing in this path
- no unbounded rerolls
- no recursive re-entry from mutator application
- no more than one final application pass per entity spawn
- if the spawn event has already been cancelled, denied, or invalidated by an upstream mod or hook, World Awakened must skip mutation processing and exit without retry behavior

Failure behavior:
- if no valid mutator or rule matches, the entity spawns normally
- optional debug trace may still record the rejection chain
- if World Awakened spawn processing fails, log structured diagnostics and complete the spawn without applying World Awakened modifications

### Loot Evaluation Pipeline

Canonical loot context contract (minimum fields):
- `loot_context_type`
- `target_type`
- `target_id`
- `loot_table_id` (when relevant)
- `entity_type` (when relevant)
- `entity_is_mutated`
- `mutation_tags`
- `player` (nullable when no player is attributable)
- `dimension`
- stage context snapshot
- invasion context snapshot (always present as active or inactive state)
- compat state snapshot
- scalar inputs explicitly allowed for this phase (`scalar_inputs`; Phase 7 reward pipeline excludes difficulty/challenge scalar influence)

Evaluation lock:
- all loot-profile matching and reward-profile condition evaluation must operate exclusively against this canonical loot context snapshot
- missing required context fields fail closed (`false`) for the affected branch; no partial-evaluation fallback is allowed

Supported v1 loot contexts:
- entity kill
- container/structure loot tables
- invasion rewards
- stage unlock rewards

Canonical short evaluation model:
1. gameplay event triggers loot evaluation
2. engine builds canonical loot context
3. all eligible compiled loot profiles are evaluated by conditions
4. matching profiles contribute weighted entries/intents
5. resolver combines matching entries deterministically
6. final result is injected/granted once

Loot/reward modification must occur through one bounded canonical reward-resolution flow:
1. receive reward-capable event context
2. identify target loot table or drop context
3. build reward evaluation context snapshot
4. resolve active stage context
5. gather reward contributors (for example matched loot profiles and other explicit WA reward-intent contributors)
6. normalize contributor intents into one reward-resolution candidate set
7. sort contributors and profile branches deterministically
8. apply config restrictions and integration safety restrictions for sensitive targets (including Apotheosis when active)
9. enforce per-event duplicate-prevention and repeatability policy (`non-repeatable` by default, explicit repeatable marker required to apply more than once)
10. resolve final replace/inject/remove/bonus semantics into one final reward result
11. apply rewards once from the resolved result
12. emit trace and final modified loot/reward output

Required behavior:
- reward-capable systems must not apply rewards directly; they only contribute reward intent/eligibility markers
- one canonical resolver owns final reward assembly and application
- loot profile evaluation and contributor evaluation remain read-only until the final apply-once step
- loot profiles are condition-driven definitions and must not require or support direct manual assignment to entities, mutation pools, mutators, structures, invasion profiles, or invasions
- direct attachment-based reward lookup paths are forbidden in Phase 7
- replace semantics apply before inject semantics when both are present in the same resolved context
- invalid loot entries disable the containing loot profile and do not trigger automatic substitution
- if an unsafe loot mode is blocked by compat safety rules, fallback handling must be explicit and logged; Apotheosis-owned tier-gated behavior must remain intact
- a reward contributor/profile must not apply more than once per event unless explicitly marked repeatable
- matching must fail closed when required context fields are missing
- invalid profile references or bad condition parameters disable only the broken profile/branch and must not disable the entire reward system
- mutated mob bonus drops are triggered by mutated-mob provenance, but final reward resolution still runs through this shared loot profile pipeline (no separate mutated-mob reward engine)

### Invasion Evaluation Pipeline

Invasion logic must be explicit because it affects global pacing, mutation pressure, and player-facing event state.

Invasion pressure-event lifecycle:
1. scheduler tick or command trigger starts evaluation
2. check global invasion feature gate
3. check current active-state and cooldown gates
4. choose an allowed loaded dimension that currently contains a player and build its scheduler context snapshot
5. evaluate invasion trigger conditions
6. match/select invasion profile deterministically
7. activate invasion runtime state
8. show the warning timer and event name to eligible players in the selected dimension
9. apply temporary invasion pressure modifier
10. expose invasion runtime context to mutation/reward/debug paths
11. maintain active duration
12. end invasion and emit a concise ending notice
13. cleanup runtime state and remove temporary pressure modifier
14. enter cooldown state

The scheduler selects an occupied dimension deterministically, uses the active phases of one living non-spectator at a time and takes at most one chance roll per profile per pass. Separate players cannot combine partial qualifications. Global and profile cooldowns remain server-wide. The chosen dimension persists with the event. Only players who currently meet the phase gates in that dimension see its timer. Warning, countdown and end are client presentation. Mutation pools, reward checks, tags, rules and pressure see an inactive event until the warning expires. Recheck participants after travel, respawn and relog. Time and random checks govern starting an event, never the duration of an event already running.

Hard rules:
- Phase 8 v1 invasions are event-state systems, not WA-owned spawn orchestration systems
- World Awakened must not implement WA-owned wave spawning in Phase 8 v1
- World Awakened must not implement WA-owned spawn orchestration in Phase 8 v1
- World Awakened must not implement invasion spawn composition control in Phase 8 v1
- World Awakened must not perform WA-owned invasion entity spawning in Phase 8 v1
- vanilla and other mods continue owning actual mob spawning
- World Awakened invasion logic influences spawn outcomes only through context and pressure modifiers
- invasion-gated mutation pools become eligible through shared conditions/context, not through hidden spawn scripts
- periodic profiles restricted to the Nether or another dimension must be evaluated in that dimension rather than against the Overworld scheduler context
- a periodic profile is not eligible when none of its allowed dimensions currently contains a player
- significant timeout rewards remain forbidden without bounded participation accounting; the bundled profiles therefore define none
- failed activation/end/cleanup paths must degrade safely without leaving the invasion permanently stuck active

### Stage Unlock Propagation Rules

Stage changes can affect future evaluation, but they must not retroactively rewrite the already-running pass unless explicitly documented otherwise.

Propagation contract:
- stage unlocks become authoritative immediately after the action application phase completes
- rules evaluated later in the same event pass may only see newly unlocked stages if the engine explicitly supports multi-pass resolution
- v1 uses single-pass resolution

v1 rule:
- event snapshots use pre-action stage context
- action results apply after evaluation
- newly unlocked stages affect subsequent events, not the currently running event pass

Optional future extension:
- a bounded second-pass resolver may be added later for explicitly advanced rules, but it is out of scope for v1

### Single-Pass Stage Propagation Guarantee

World Awakened uses single-pass evaluation semantics in v1.

Rule:
- stage unlocks never re-evaluate the same event that triggered them

Example:
- boss kill event occurs
- rule unlocks stage `worldawakened:bosses_awakened`
- the same event does not re-run rule evaluation with that new stage active

The newly unlocked stage affects only subsequent events.

Purpose:
- prevent recursive rule cascades
- maintain deterministic evaluation order
- avoid accidental duplicate rewards, repeated mutation rolls, or same-event reprocessing

Future versions may optionally introduce bounded multi-pass evaluation, but this is explicitly out of scope for v1.

### Re-entrancy and Recursion Guards

World Awakened must prevent self-triggered runaway behavior.

The following must be guarded:
- rule actions causing the same rule to refire indefinitely
- mutator application causing repeated spawn re-processing
- invasion reward logic retriggering invasion rules
- stage unlock actions recursively retriggering identical unlocks

Required safeguards:
- per-pass evaluation token
- action queue depth limit
- recursion detection for rule IDs
- spawn-processing marker on the entity
- one-shot and cooldown persistence
- explicit no-reentry zones for invasion resolution
- spawn-processing must not re-enter for externally redirected or World Awakened-induced follow-up spawns unless the specific path is explicitly marked compat-safe

Failure behavior:
- abort the recursive branch
- log a structured warning
- preserve server stability over feature completion
- World Awakened may only remove, rewrite, refresh, or suppress state it owns; foreign or unknown state must be preserved unless a documented compat contract explicitly says otherwise

### Runtime Caching Model

All runtime evaluation must use compiled or cached objects produced at datapack reload time.

Required caches:
- compiled stage lookup map
- compiled rule objects
- compiled trigger objects
- compiled ascension reward definitions
- compiled ascension offer matchers
- compiled selector matchers
- compiled mutator pool matchers
- compiled loot profile matchers
- compiled invasion profile matchers
- compat activation registry
- boss classification cache

Cache invalidation rules:
- datapack reload invalidates and rebuilds all compiled objects
- config reload invalidates runtime gate views as needed
- live gameplay must never mutate compiled definitions

Performance rule:
- no JSON tree walking during spawn paths or other hot paths
- expensive selector and tag resolution should be precompiled during reload; if that is impossible for a specific hook, the result must be resolved once and cached before repeated hot-path use

### Runtime Reload and Compiled Graph Ownership Contract

World Awakened compiled definitions are immutable runtime content graphs created during datapack reload.

Hard rules:
- live gameplay must never mutate compiled definitions
- datapack reload must atomically replace compiled graphs
- evaluation must use either the old compiled graph or the new compiled graph, never a mixed graph
- SavedData, runtime instance state, and WA-owned carrier state are mutable runtime state; compiled datapack definitions are not
- removed or invalid definitions must disable only the affected object and dependent branches, not unrelated systems

Migration and removal behavior:
- if a chosen ascension reward definition is removed, the saved reward ID remains recorded but no live effect is applied
- if a mutator definition is removed, existing already-mutated entities keep their persisted provenance until despawn or rebuild policy applies
- if a runtime instance references a removed object, inspect/debug output must report that state explicitly
- if a carrier-backed component references a removed or unsupported definition, the carrier branch fails closed and remains inspectable
- no automatic substitution to a different definition occurs unless a future migration contract explicitly allows it

### External Capability / Attribute / Hook Fail-Closed Contract

World Awakened must assume that other mods may add entities, attributes, effects, equipment systems, render paths, or hook behavior that are absent, transformed, or incompatible in some environments.

Hard rules:
- World Awakened components may only act on runtime capabilities, attributes, hooks, or channels that are known to exist in the current context
- absent or incompatible external state must fail closed for the affected World Awakened branch/component only
- World Awakened must not treat missing optional external state as permission to rewrite fallback state broadly
- World Awakened must not corrupt entity or player state when an expected external capability, attribute, integration surface, or visual channel is unavailable

Examples:
- missing player attribute required by a reward component -> skip that component with diagnostic
- missing gameplay carrier type for a passive effect -> fail closed for that component
- missing visual carrier for a client-facing passive effect -> fail closed for that component
- missing entity hook required by a mutator behavior -> skip that component or mutator branch with diagnostic
- missing compat provider -> evaluate false or disable the affected compat-owned branch

Design rule:
- preserve stability and ownership boundaries over feature completion

### Debug Trace Contract

Every major evaluation path must be traceable in debug mode.

### Debug Trace ID

Each evaluation pass should produce a unique trace identifier.

Purpose:
- correlate multi-stage rule evaluations across logs
- simplify debugging in multiplayer environments
- allow operators to trace complex rule chains

Example debug output:
- `Trace ID: 8F3A2`
- `Event: entity_spawn`
- `Stage Context: worldawakened:nether_opened`
- `Eligible Pools: undead_tier_1, overworld_night_stage_2`
- `Selected Pool: undead_tier_1`
- `Applied Mutation: my_pack:summoner_juggernaut`
- `Applied Mutation Components: reinforcement_summon, summon_cooldown, max_health_multiplier, armor_bonus`
- `Rejected Mutation: my_pack:glass_cannon (component conflict)`

Trace IDs must remain stable throughout the entire evaluation pass.

Debug traces should be structured around:
- event type
- context snapshot summary
- matched objects
- rejected objects
- rejection reasons
- executed actions
- final state changes

Required rejection reason categories:
- feature disabled
- config gate failed
- integration inactive
- selector mismatch
- stage condition failed
- world-context condition unavailable
- forfeited by resolved offer
- unique-group conflict
- cooldown active
- one-shot consumed
- chance roll failed
- exclusive conflict
- hard cap reached
- invalid referenced object
- invasion cooldown active

Traceable systems:
- trigger evaluation
- rule evaluation
- ascension offer triggering and reward selection
- mutator selection
- loot profile selection
- invasion scheduling
- invasion active-state maintenance
- stage unlock attempts

Command and debug output must summarize rather than dumping raw internals unless explicitly requested in operator mode.

### Failure Isolation Rules

A broken World Awakened object must not crash unrelated systems unless the framework cannot safely continue.

Isolation rules:
- invalid trigger disables only that trigger object
- invalid ascension reward disables only that reward object
- invalid ascension offer disables only that offer object
- invalid mutator disables only that mutator object
- invalid pool disables only that pool object
- invalid loot profile disables only that profile
- invalid invasion profile disables only that profile
- invalid stage is severe because other objects may depend on it

Stage failure policy:
- if a referenced stage ID is invalid, dependent objects fail validation and are disabled
- if baseline or otherwise required core stage data is missing and startup depends on it, startup may fail with a clear error

Runtime failure policy:
- hot-path runtime errors should fail closed for the affected World Awakened action; only framework-integrity failures may justify aborting startup or hard-failing the subsystem
- optional runtime-surface failures must remain branch-local and inspectable; they must not trigger broad fallback mutation of foreign state
- isolated failures must emit structured diagnostics

### Priority, Chance, and Cooldown Ordering

All candidate objects using these controls evaluate in the same canonical order:
1. enabled
2. config gate
3. integration gate
4. selector, entity, and context match
5. stage, tier, and optional world-context conditions
6. priority sort
7. cooldown check
8. one-shot check
9. chance roll
10. final execution

Hard rules:
- chance rolls occur only after full eligibility is known
- cooldown failures do not consume chance rolls
- one-shot consumed state blocks evaluation before chance roll
- priority affects order of consideration, not validity

### Multi-System Interaction Rules

When a single event can affect multiple World Awakened systems, the engine processes them in this order unless a subsystem explicitly documents otherwise:
1. triggers
2. stage actions
3. ascension offer actions
4. scalar and state actions
5. spawn and mutator actions
6. loot actions
7. invasion scheduling
8. notifications and debug output

Examples:
- boss kill event: trigger, unlock stage, grant ascension offer if eligible, apply reward or loot, schedule retaliation invasion, notify
- player enters Nether: trigger, unlock stage, optionally grant ascension offer, update future mutator eligibility for later spawns, notify

### Single Source of Truth Rules

To prevent split-brain behavior:
- loaded datapack definitions are the source of truth for content definitions
- TOML config is the source of truth for runtime permission gates
- `SavedData` is the source of truth for persistent stage and event state
- saved chosen ascension reward IDs are the source of truth for permanent ascension effects
- the live evaluation snapshot is the source of truth for a single event pass
- integration providers are the source of truth only for the data they explicitly expose

No subsystem may silently override another subsystem's truth domain outside the documented precedence rules.

---

## 9. Mob Mutator System

Mob mutations are named datapack-authored definitions composed from mutation components.

### 9.1 Goals

- spawn-time variant generation with controllable rarity
- stage/context-gated elite behavior
- configurable rewards and readable debug provenance
- generated-only rarity appearances: optional name colour/label, glow, and restrained particles are resolved from the completed rarity tier, persisted on the entity, and never replace curated mutator visuals

### 9.2 Mutation Definition Fields

- `id`
- `display_name`
- `enabled`
- `components[]`
- `rarity`
- `weight`
- `stacking_group`
- `exclusive_with[]`
- `max_stack_count`
- `eligible_entities[]`
- `eligible_entity_tags[]`
- `excluded_entities[]`
- `excluded_entity_tags[]`
- `required_conditions[]` (shared condition nodes from Section `3C`)
- `reward_modifier{}`
- `visuals{}`
- `sounds{}`
- `applies_to_bosses`
- `applies_to_invaders`

### 9.2A Identity Boundary

- mutation definition ID is the authored identity used in datapacks, pools, inspect output, and debug traces
- mutation component types are behavior primitives and are not the user-facing mutation identity
- names such as Juggernaut or Summoner are datapack-authored example-pack presets, not privileged Java constants
- mutation component duplicate/conflict/ordering semantics must follow shared composition rules in Section `3E`

### 9.3 Application Contexts

Supported:
- `on_spawn`
- `on_invasion_spawn`
- `on_special_event_spawn`

Default:
- `on_spawn`

### 9.4 v1 Mutation Component Types

Examples:
- `max_health_bonus`
- `max_health_multiplier`
- `attack_damage_bonus`
- `attack_damage_multiplier`
- `armor_bonus`
- `armor_multiplier`
- `armor_toughness_bonus`
- `movement_speed_bonus`
- `movement_speed_multiplier`
- `follow_range_bonus`
- `knockback_resistance_bonus`
- `wall_sense`
- `target_range_bonus`
- `pursuit_speed_boost`
- `anti_kite_behavior`
- `debuff_resistance`
- `damage_type_resistance`
- `temporary_shield`
- `projectile_resistance`
- `on_hit_effect`
- `life_steal`
- `reinforcement_summon`
- `summon_cooldown`
- `summon_cap`
- `death_spawn`
- `burst_movement`
- `projectile_modifier`
- `fire_package`
- `frost_package`
- `lightning_package`
- `poison_package`
- `damage_aura`
- `death_explosion`
- `retaliation_thorns`
- `equip_item`
- `glow_style`
- `effect_particles`
- `ambient_particles`

All 41 built-in mob components are implemented, including two reinforcement modifiers that require a named mutation containing `reinforcement_summon`. The [component reference](COMPONENT_REFERENCE.md) defines their parameters. AI, summon and combat traits persist on the mob and run only when the mutation system is enabled. No retroactive mutation occurs on reload.

A summon requires a valid mob type, loaded site, spawn permission and non-recursive origin. It cannot summon bosses. Wall sense uses normal navigation. Anti-kite and burst movement cannot teleport the owner. Area damage requires a warning and a second visibility and range check. Thorns and aura damage cannot chain attacks.

Core live combat-handler contract:
- `on_hit_effect` applies a validated registered mob effect after successful server-side damage; parameters are `effect`, optional `duration_ticks` (`1..12000`, default `100`), optional `amplifier` (`0..255`, default `0`), and optional `chance` (`0..1`, default `1`)
- `life_steal.amount` is a ratio in `(0,1]` of actual post-mitigation health damage, capped at the victim's health immediately before the hit so overkill cannot inflate healing; resolved contributions add and clamp to `1.0`
- `death_explosion.amount` is explosion power in `(0,8]`; the strongest resolved contribution wins, fires once, uses no block interaction, and cannot synchronously chain into another WA death explosion
- spawn application writes bounded, compiled combat state to the mob; combat hot paths must not parse component JSON or scan datapack definition collections
- successful curated mutation application composes the resolved mutators' authored display names with the vanilla entity name and delegates overhead visibility to the client mutation-nameplate policy; generated results instead use their final persisted effect-descriptor prefix (up to the bounded global setting) with the vanilla entity name. A pre-existing custom name is authoritative and must be preserved; naming never changes persistence/despawn behavior.

### 9.5 Stat Domains

- max health
- attack damage
- armor
- armor toughness
- movement speed
- follow range
- knockback resistance
- reinforcement chance
- loot bonus chance
- XP bonus

### 9.6 Behavior Domains

- on-hit effect package
- on-death effect package
- reinforcement summon pulse
- target switching rule
- temporary shield state
- cooldown burst action
- projectile modifier
- elemental status package

### 9.7 Spawn-Time Selection Pipeline

At eligible spawn:
1. build effective stage context
2. collect external scalars (including Apotheosis if active)
3. resolve candidate mutation pools through compiled selector indexes
4. filter by entity eligibility and exclusion
5. filter by config gates and boss restrictions
6. roll weighted mutator candidates
7. enforce stack/exclusive rules and component-composition validation outcomes
8. apply mutators and stat deltas
9. write persistent metadata for inspect/debug

Selection constraints:
- spawn-time evaluation must run in bounded passes
- mutator rerolls must respect a global reroll limit
- mutator selection must never loop indefinitely
- spawn-time results must be deterministic for a given spawn event context

### 9.7B Spawn Hook Coexistence and External Spawn Controller Contract

World Awakened must assume that other mods may also inspect, deny, transform, redirect, or otherwise modify spawn events.

Hard coexistence rules:
- World Awakened is additive-first on spawn hooks in v1
- World Awakened must not assume it is the sole authority over spawn eligibility
- if an upstream hook or external mod denies/cancels a spawn, World Awakened must not retry, recreate, or reintroduce that spawn
- if another mod transforms or replaces the spawning entity/context before World Awakened mutation evaluation, World Awakened evaluates only the final surviving spawn context exposed by the hook
- World Awakened must not force a denied spawn back into existence through mutator or pool logic
- World Awakened must not recursively process spawns created indirectly by its own spawn-time effects unless a future subsystem explicitly documents safe handling

Safe default behavior:
- react to eligible spawn events
- mutate only when the spawn remains valid after upstream processing
- in `per_player` progression mode, attribute spawn-time mutator evaluation to a nearby player or fail closed when no player attribution exists
- fail closed when required spawn context is unavailable or invalidated by another mod
- preserve server stability and compatibility over feature completion

Design rule:
- World Awakened is not a full replacement for vanilla or external spawn-rule engines in v1
- World Awakened extends eligible spawn outcomes; it does not seize authoritative control over all spawning

### 9.7C Mutator Ownership and Runtime-Surface Fail-Closed Contract

Mutator application must remain ownership-scoped, capability-aware, and additive-first in mixed-mod environments.

Hard rules:
- spawn-time mutator handlers may mutate only World Awakened-owned runtime state, provenance, and owned projections for that mutator branch
- World Awakened must not clear, normalize, rebuild, or overwrite foreign entity modifier/effect/capability state to force mutator compatibility
- the `equip_item` mutation component may replace only the targeted vanilla equipment slot selected for that component; if the mob cannot use the resolved slot or hold the resolved hand item, only that component fails closed
- each long-lived mutator projection must use a stable World Awakened-owned identity key where that projection model exists
- mutator branches may execute only when required entity runtime surfaces, capabilities, or hooks are present and compatible
- components that depend on optional runtime surfaces must declare or document that dependency clearly enough for validation, debugging, and future compat expansion
- missing or incompatible runtime surfaces must fail closed for the affected mutator component or branch only
- one mutator branch failure must not corrupt unrelated entity/player state or remove unrelated third-party state

Required diagnostics:
- missing required entity capability/hook/runtime surface should emit structured branch-level diagnostics
- skipped mutator components due to unavailable surfaces should emit structured branch-level diagnostics
- runtime instances/provenance that reference removed definitions must remain inspectable and non-fatal

Inspect contract:
- `/wa mob inspect` must expose:
  - persisted mutation provenance
  - currently resolvable definition state
  - failed-closed mutator component state
  - preserved-foreign-state intent where relevant on WA-managed runtime surfaces

Code mapping expectation:
- `WA_ENTITY_RUNTIME_SURFACE_MISSING`
- `WA_MUTATOR_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE`
- `WA_RUNTIME_INSTANCE_MISSING_DEFINITION`
- `WA_FOREIGN_STATE_PRESERVATION_REQUIRED`

### 9.7D Optional Runtime-Surface Compatibility Contract (v1)

Some World Awakened mutator and reward components may depend on optional runtime surfaces beyond vanilla baseline behavior.

Examples of optional runtime surfaces:
- extra equipment slot systems
- custom or non-vanilla combat/damage hooks
- boss-runtime metadata or classification surfaces
- custom attribute surfaces exposed by compatible mods
- custom projectile or hit-processing hooks
- client-visual presentation channels where relevant to owned carrier-backed effects

v1 design rule:
- these runtime surfaces are optional and compat-sensitive
- World Awakened must not assume they exist in every modpack
- components that require unavailable or unsupported runtime surfaces must fail closed for that branch/component only
- World Awakened must not invent broad compatibility fallback by rewriting foreign state or bypassing ownership rules

Hard rules:
- optional runtime surfaces do not become implied requirements for the core framework
- absence of an optional runtime surface must disable only the affected component, mutator branch, or reward branch
- World Awakened must preserve foreign or unknown runtime state rather than mutate it as fallback behavior
- inspect/debug output must explain when a component was skipped because its required runtime surface was unavailable
- compat-sensitive behavior must remain additive-first and ownership-safe

Examples:
- a reward component that requires a Curios-style slot surface fails closed if that slot system is absent
- a mutator component that depends on a custom combat hook fails closed if the hook is unavailable
- a boss-sensitive mutator branch may depend on boss-classification/runtime data and fail closed if that data is unavailable
- a carrier-backed visual reward component fails closed until an appropriate WA-owned visual carrier exists

### 9.7E Mutator Evaluation Narrowing Contract

Mutator evaluation must aggressively narrow candidate pools before evaluating mutators.

Hard rules:
- spawn evaluation must not iterate all mutation pools for each spawn event
- selector indexing must reduce evaluation to a small candidate pool set
- mutator evaluation must operate only on candidate pools selected by compiled selector indexes

Required spawn pipeline shape:

spawn event
-> resolve entity selector indexes
-> resolve candidate mutation pools
-> evaluate stage/scalar/condition filters
-> perform pool selection
-> apply selected pool mutation_chance gate
-> evaluate candidate mutators
-> repeat the conditional additional-mutation roll within the effective cap
-> resolve either ordinary compatible candidates or one eligible curated combination
-> apply composition rules
-> enforce component-count guardrails
-> apply mutator components

Performance rule:
- spawn evaluation complexity must scale with candidate pools, not total defined pools
- evaluation complexity target: `O(candidate_pools)`, not `O(all_pools x all_mutators)`

Design rule:
- pools are the primary narrowing boundary for mutator evaluation
- pool resolution should normally produce a small candidate set for any spawn context

### 9.7F Mutator Provenance and Identity Contract

Every mutated entity must carry deterministic mutation provenance metadata.

Purpose:
- allow `/wa mob inspect` to explain how a mob was mutated
- prevent duplicate or accidental reapplication of mutators
- support debugging, balancing, and compatibility investigation

Required metadata fields:
- `WA_MUTATION_SOURCE_POOL`
- `WA_MUTATION_IDS`
- `WA_MUTATION_COMPONENTS`
- `WA_MUTATION_RESOLVED_COMPONENTS` (full resolved component type, source ID, parameters, and power)
- `WA_MUTATION_STAGE_CONTEXT`
- `WA_MUTATION_TRACE_ID`

Hard rules:
- provenance metadata must be written when a mutator is applied
- provenance metadata must survive entity lifetime unless the entity is rebuilt or despawns
- provenance metadata must uniquely identify which mutators produced the entity's current state
- `/wa mob inspect` must be able to surface this metadata clearly

Design rule:
- mutation provenance is part of entity runtime state and must remain inspectable
- persisted runtime component values, including combat values, are authoritative for
  an already-mutated entity; pack reloads or editor changes must not rewrite its
  attributes, attack behaviour, death behaviour, or visual state

### 9.7G Mutation Recursion Guard

Mutator application must not create uncontrolled mutation recursion through entity spawning effects.

Examples of mutators that may cause recursion:
- summoner
- necromancer-style reinforcement mutators
- split-on-death entity behavior
- reinforcement spawning mechanics

Hard rules:
- entities created by a mutator must not automatically re-enter the full mutation pipeline unless explicitly allowed by policy
- mutation depth must be bounded

Acceptable guard mechanisms include:
- mutation depth tracking
- spawn reason filtering
- WA-origin entity markers
- explicit recursion policy flags

Recommended baseline behavior:
- entities created by mutator-driven spawn effects should default to mutation depth = `1`
- entities created by mutators should not trigger additional mutator evaluation unless explicitly configured

Design rule:
- mutator-driven entity creation must remain bounded and predictable
- runaway spawn loops must be impossible under normal configuration

### 9.8 Mutator Spawn-Time Guardrails

Rules:
- spawn-time mutator guardrails in v1 are enforced only with global/per-object count limits (`max_mutators_per_spawn`, `max_components_per_mutator`)
- mutator composition is defined by resolved component behavior, not authored per-component cost metadata

Design rule:
- spawn-time guardrails must remain deterministic and bounded

---

## 10. Mutation Pools

Mutation pools are context-gated groups used for mutator rolling.

Fields:
- `id`
- `enabled`
- `weight`
- `mutation_chance` (required, range `0.0..1.0`)
- `additional_mutation_chance` (required, range `0.0..1.0`)
- `max_mutators_per_entity` (required, minimum `1`)
- `combination_mode` (`any_compatible` by default, or `curated`)
- `rare_combinations[]` (optional weighted whole-combination definitions)
- `conditions[]`
- `stage_filters`
- `mutation_rarity_filters` (exact and minimum-threshold mutation-rarity eligibility only; no loot chance/weight/quantity modification)
- `apotheosis_tier_filters`
- `eligible_dimensions[]`
- `eligible_biomes[]`
- `eligible_entities[]`
- `allow_from_spawner`
- `allow_from_trial_spawner`
- `mutators[]`

Use cases:
- `undead_tier_1`
- `overworld_night_stage_2`
- `apotheosis_high_tier_elites`
- `endgame_invaders`

Runtime notes:
- spawner and trial spawner sources are excluded by default and must be opted into per pool
- mutation chance is evaluated only after pool selection:
  - `1.0` skips rolling and always proceeds
  - `0.0` fails closed with `WA_MUTATION_CHANCE_FAILED`
  - `(0.0, 1.0)` performs one deterministic roll per selected pool evaluation
- after the initial roll succeeds, each further slot performs one conditional `additional_mutation_chance` roll; evaluation stops on the first failure, the pool maximum, lack of a compatible candidate, or a global runtime budget
- `any_compatible` uses ordinary mutator weights for each successful slot without selecting the same mutator twice
- `curated` resolves an eligible authored combination as a whole, weighted against other eligible combinations of the resolved size; this avoids making a combination depend on first selecting one of its members
- curated combination entity lists inherit the parent pool when empty and otherwise must be a subset of the parent entity list
- invalid, incompatible, duplicate, over-cap, or unavailable combinations are rejected; runtime failure safely falls back to one ordinary valid mutator
- when progression mode is `per_player`, spawn-time mutator stage context is resolved from the nearest nearby non-spectator player; if no player can be attributed, the mutator pass fails closed

---

## 11. Spawn Pressure System

Purpose:
Increase world threat level without replacing vanilla spawning pipeline.

### 11.1 Adjustable Parameters

Phase 6 pressure outputs must remain explicit, conservative, and WA-owned.

Allowed Phase 6 pressure outputs:
- elite/mutator chance
- invasion/event-related pressure hooks where World Awakened defines the numeric output
- hostile-category scalar/cap multiplier adjustments
- special-event composition tuning only when already bounded and WA-owned

Do not silently mutate arbitrary spawn internals outside documented World Awakened-owned paths.

### 11.1A Dimension Pressure Baselines

World Awakened may optionally define baseline spawn pressure per dimension.

Purpose:
- provide simple dimension-level difficulty tuning without requiring rule objects
- allow pack authors to scale hostile pressure naturally across world layers

Optional configuration example:
- `minecraft:overworld = 1.0`
- `minecraft:nether = 1.25`
- `minecraft:end = 1.50`

Behavior rules:
- this baseline multiplies the base spawn pressure values
- global/challenge/integration scalar layers apply after the dimension baseline
- dimension baselines are applied only to World Awakened-owned spawn pressure calculations
- absent dimension entry defaults to `1.0`
- invalid dimension IDs or entries must not crash world load
- invalid entries emit structured diagnostics and fail closed for the affected baseline entry

Scalar order example:
- `effective_spawn_pressure = base_pressure * dimension_pressure_baseline * global_difficulty_modifier * challenge_modifier * integration_scalars`

### 11.2 Guardrails

- config hard caps for all multipliers
- obey peaceful mode
- obey vanilla or NeoForge category restrictions when exposed by the hook; otherwise fail closed and do not apply the modifier
- if category restriction data is unavailable/unsafe in the hook, fail closed and do not apply modifier branch
- bounded rerolls only
- no uncontrolled spawn loops
- repeated evaluation within the same tick/context must not reroll unpredictably
- deterministic output for identical world/player/dimension/config/runtime snapshots
- fallback behavior when no pool/profile matches

### 11.3 Optional Apotheosis Inputs

- elite spawn chance scalar
- mutator chance scalar
- invasion pressure-event modifier scalar
- reward quality scalar (reserved for post-Phase 7 reward-scaling work)

### 11.4 Scalar Composition Contract

For World Awakened-owned numeric difficulty outputs, scalar composition is deterministic and centralized through the shared provider contract in Section `5B.8`.

For non-pressure WA-owned scalar consumers:
- `effective_value = base_wa_value * global_difficulty_modifier * challenge_modifier * integration_scalars`

Rules:
- global difficulty modifier is world-scoped baseline
- challenge modifier is optional and resolved by scope/policy
- stage progression still controls unlock-state and eligibility, not these scalar layers
- trigger eligibility remains progression/condition-driven and must not be rewritten by scalar layers
- all consumers resolve via the shared scalar provider; no local composition-order variants are allowed
- Phase 7 reward/loot pipelines are explicitly excluded from difficulty/challenge scalar influence until a later phase promotes reward-scaling domains.

---

## 12. Loot Evolution System

Purpose:
Progress exploration and combat rewards alongside stage context.

### 12.1 Supported Targets

- chest/structure loot tables
- invasion rewards
- mutated mob bonus drops
- boss bonus rolls
- stage unlock reward drops

### 12.2 Loot Profile Schema

- `id`
- `enabled`
- `target_loot_tables[]`
- `conditions[]`
- `apotheosis_tier_filters`
- `stage_filters`
- `replace_mode: inject | replace_entries | remove_entries | add_bonus_pool`
- `entries[]`
- `weight_multiplier`
- `quality_scalar`
- `config_gate`
- `mod_conditions`

Native authored extensions:
- `profile_type: mob | chest`
- `authoring.display_name`, `authoring.description`, and `authoring.item_chance`
- `authoring.target_entities[]` for exact Mob Loot eligibility
- `authoring.eligible_dimensions[]` for an any-of dimension restriction (empty means unrestricted)
- `authoring.bonus_xp` for Mob Loot only (`extra` or `multiplier`, independent chance)

Live integration rules:
- Mob Loot is evaluated from the death-drop and experience-drop paths with separate deterministic
  rolls for items and XP. XP is additive/scaled only after vanilla XP calculation and respects
  suppression/cancellation of the vanilla experience event.
- NeoForge loads `data/worldawakened/loot_modifiers/profile_loot.json` directly and orders the modifier by its decoded priority.
- Chest Loot is evaluated from the NeoForge global loot modifier only when a supported server-side
  container generation context and queried loot-table ID are available. It injects into the
  generated list once; reopening an already generated container does not generate another bonus.
- Normal native-editor authoring is additive `inject` only. Destructive legacy modes remain data
  supported but are not exposed as ordinary editor controls.
- A mutation-rarity filter only decides whether a profile is eligible for the current
  mutated entity. It never changes that profile's authored item chance, quantities,
  weights, or reward entries.

### 12.3 Design Rule

Prefer loot table injection/modifier hooks over building an isolated loot engine.

### 12.4 Apotheosis Composition Guardrails

When Apotheosis compat is active, loot composition must follow Section 6.6.

Guardrails:
- treat Apotheosis-owned tier-gated loot behavior as authoritative
- compose World Awakened loot effects additively on Apotheosis-sensitive targets
- allow destructive loot modes only when explicitly verified compat-safe in a documented future exception
- enforce explicit fallback behavior (block, downgrade, or disable) with structured diagnostics when a profile is unsafe

### 12.5 Phase 7 Reward Evolution Refinement Contract

Reward evolution remains a downstream event system in Phase 7 and does not become a second progression engine.

Event-source boundary:
- reward evaluation is triggered only by explicit World Awakened reward-capable events
- canonical early sources include `worldawakened:entity_killed` and `worldawakened:invasion_completed`
- additional sources are allowed only when explicitly defined as World Awakened-owned reward-capable events

Single-resolver guardrail:
- all reward-capable subsystem branches (mutator/elite/invasion/loot-profile and future explicit reward contributors) must flow through one canonical reward-resolution pipeline
- reward-capable subsystems contribute reward intent/eligibility markers; they do not directly apply final rewards
- the canonical resolver is the only path that may apply final reward outcomes
- per-event duplicate contributor/profile application is blocked by default unless explicitly marked repeatable

Loot profile activation model:
- loot profiles are conditional reward definitions authored in datapacks (`what`, `when`, and weighted likelihood), not direct assignment records
- loot profiles are never manually attached to entities, mutation pools, mutators, structures, invasion profiles, or invasions
- loot profiles activate only when their conditions match the canonical loot evaluation context
- canonical Phase 7 loot context minimum keys: `loot_context_type`, `target_type`, `target_id`, `loot_table_id` (when relevant), `entity_type` (when relevant), `entity_is_mutated`, `mutation_tags`, `player` (nullable when no player is attributable), `dimension`, stage snapshot, invasion context (active or inactive), compat state, and scalar input policy context
- all loot-profile condition evaluation must run exclusively against the canonical loot context snapshot
- Loot `stage_filters` evaluate against the effective active-stage context, not the complete
  unlocked-stage history. Each progression group contributes its currently active stage; cumulative
  history remains available for progression inspection but does not keep earlier loot bands live.
  Independent groups remain independent, and legacy saved group cursors fall back only within their
  own group, never to a globally highest stage.
- missing required context in a profile branch must fail closed (`false`) and must not trigger partial branch evaluation
- useful Phase 7 condition patterns include `worldawakened:loot_table`, `worldawakened:entity_is_mutated`, `worldawakened:invasion_active` (optionally with `profile_id`), and `worldawakened:invasion_tag`

Progression-boundary rules:
- reward resolution must not unlock stages
- reward resolution must not alter trigger eligibility
- reward resolution must not mutate rule execution identity or same-pass rule snapshots

Default behavior and ownership rules:
- default loot behavior is additive/inject-only
- World Awakened may add bonus drops, bonus XP, explicit reward-table outcomes, or other WA-owned reward payloads
- World Awakened must not remove or replace vanilla drops by default
- destructive replacement/removal behavior requires explicit policy enablement
- reward logic must remain WA-owned and must not mutate unrelated vanilla or third-party systems

Determinism and attribution rules:
- for a given evaluation snapshot, reward resolution must be deterministic
- profile/contributor selection ordering and weighted decisions must use deterministic ordering/roll semantics
- each applied reward branch must remain attributable to source event, matched profile, and applied outcome
- final reward application occurs once per resolved event pass, not once per contributing subsystem

Phase boundary rule:
- difficulty/challenge scalar layers do not influence Phase 7 reward outputs
- reward scaling domains may be introduced only in a later explicitly documented phase

---

## 13. Invasion Event System

Separate from vanilla raids.

### 13.1 Event Goals

- provide configurable high-threat world events
- integrate with stage and optional external scalars
- surface warnings and clear reward loop

### 13.2 Invasion Profile Schema

- `id`
- `display_name`
- `enabled`
- `trigger_mode`
- `conditions[]`
- `stage_filters`
- `dimensions[]`
- `biome_filters[]`
- `min_players`
- `cooldown_seconds`
- `warning_seconds`
- `duration_seconds`
- `pressure_modifier`
- `reward_profile`
- `tags[]`

Phase 8 v1 invasion profile rule:
- invasion profiles are pressure-event definitions, not spawn plans
- Phase 8 v1 invasion profiles must not require wave or spawn-composition fields

### 13.2A Invasion Runtime Context Contract (Phase 8 v1)

During active invasion, runtime context must expose at minimum:
- `invasion_active`
- `invasion_profile_id`
- `invasion_tags`
- `invasion_display_name`
- `invasion_start_time`
- `invasion_remaining_duration`
- `warning_active`
- `pressure_modifier`

This context must be readable by:
- mutation pool conditions
- loot/reward profile conditions
- debug/inspect command surfaces

### 13.2B Required Invasion Condition Shapes (Phase 8 v1)

The shared condition model must support both forms in Phase 8 v1:

General active check:

```json
{
  "type": "worldawakened:invasion_active",
  "parameters": {}
}
```

Profile-specific active check:

```json
{
  "type": "worldawakened:invasion_active",
  "parameters": {
    "profile_id": "worldawakened:undead_siege"
  }
}
```

Behavior:
- no active invasion -> `false`
- active invasion + no `profile_id` -> `true`
- active invasion + `profile_id` provided -> `true` only when active profile matches
- missing invasion state/context fails closed (`false`)

Required invasion tag condition in v1:

```json
{
  "type": "worldawakened:invasion_tag",
  "parameters": {
    "tag": "undead"
  }
}
```

Behavior:
- `true` when the active invasion profile contains the requested tag
- `false` when no invasion is active
- `false` when the tag is absent on the active profile
- fail closed safely when invasion context is unavailable

### 13.2C Invasion-Gated Mutation Pool Balance Rule

Invasion-gated mutation pools gain eligibility from invasion context and conditions.

Hard rule:
- invasion-gated eligibility must not automatically apply additional scalar amplification
- eligibility and scalar amplification are separate concerns and must remain independently authored/policy-controlled

### 13.2D Regression Anti-Patterns (Phase 7/8/Editor Lock)

Do not reintroduce:
- direct attachment systems for rewards
- wave-based invasion spawning
- hidden scalar stacking across unrelated subsystems
- duplicated/parallel reward pipelines
- schema divergence between runtime contracts and native-editor payloads
- hardcoded entity or loot catalogs for registry-aware authoring
- editor behavior that bypasses runtime validation or becomes gameplay authority

### 13.3 Trigger Modes

- `random_periodic`
- `stage_unlock_reaction`
- `boss_retaliation`
- `structure_proximity`
- `command_forced`
- `time_based`
- `apotheosis_tier_threshold`

### 13.4 Reward Strategy

- profile-driven reward generation
- optional reward gating based on active invasion profile/tags
- no wave-completion coupling in Phase 8 v1

---

## 14. Compatibility Framework

### 14.1 Goals

- detect supported mods automatically
- expose per-integration config toggles
- allow datapack conditional integration data
- keep integration behavior explicit and inspectable
- allow most boss/mob mods to function without dedicated compat code

### 14.2 Integration Profile Schema

- `mod_id`
- `display_name`
- `enabled_by_default`
- `config_key`
- `stage_hooks[]`
- `trigger_hooks[]`
- `entity_tags` / `boss_tags`
- `loot_targets`
- `special_conditions`
- `notes`

For `mod_id = apotheosis`, `loot_targets` may be used as compat metadata to identify Apotheosis-sensitive loot targets for the enforcement rules in Section 6.6.

### 14.3 Generic Boss and Mob Support Without Dedicated Compat

The core framework must support modded entities generically through datapack-driven classification and targeting.

Generic support includes:
- rules targeting modded entity IDs directly
- rules targeting modded entity tags
- boss kill triggers based on configured IDs/tags/maps
- mutator eligibility for modded entities via IDs/tags
- invasion profile conditions/tags that reference modded entity context where applicable
- loot and reward rules conditioned on modded entity context where supported

This means many content mods that add mobs or bosses can be supported by pack authors without any Java compat module.

### 14.4 When Dedicated Compat Is Needed

Dedicated integration should be added later only if a mod exposes important behavior that cannot be expressed through generic entity targeting alone.

Typical reasons for deep compat:
- custom boss classification API
- custom progression/tier systems
- custom events not visible through standard entity or death hooks
- special loot/reward systems worth reading directly
- unusual spawn pipelines that bypass normal hooks

Deep compat modules remain optional and should live alongside the generic system, not replace it.

### 14.5 Runtime Enable Rule

Integration active only if:
1. mod is loaded
2. integration config toggle is enabled
3. integration profile/object is enabled

### 14.6 Apotheosis Profile

Dedicated profile requirements:
- `mod_id = apotheosis`
- world-tier condition provider
- world-tier trigger provider
- simple stage-derivation path through `stage_hooks[]` using `worldawakened:tier_threshold_unlock`
- optional scalar provider for:
  - mutation pressure outputs
  - mutation pool eligibility/scalar gates
  - reward scaling outputs
- compat-safe identification of Apotheosis-sensitive loot targets when metadata is available

---

## 15. Configuration Contract (TOML)

Baseline config groups (v1):

### 15.1 General
```toml
[general]
enable_mod = true
enable_builtin_gameplay = true
debug_logging = false
enable_debug_commands = true
validation_logging = true
```

### 15.2 Progression
```toml
[progression]
mode = "global"
announce_stage_unlocks = true
allow_hidden_stages_in_debug = true
```

### 15.3 Mutators
```toml
[mutators]
enable_mutators = true
max_mutators_per_mob = 2
respect_boss_blacklist = true
apply_on_spawn_only = true
```

### 15.4 Spawning
```toml
[spawning]
enable_spawn_scaling = true
allow_pack_size_adjustments = true
allow_special_reinforcements = true
natural_spawn_scaling_cap = 2.0
```

### 15.5 Loot
```toml
[loot]
enable_loot_evolution = true
inject_only = true
allow_entry_replacement = false
```

### 15.6 Invasions
```toml
[invasions]
enable_invasions = true
global_cooldown_minutes = 90
warning_seconds = 20
max_concurrent_invasions = 1
```

### 15.6A Ascension
```toml
[ascension]
enable_ascension = true
one_pending_offer_per_player = true
remind_pending_offers = true
reminder_minutes = 30
allow_admin_revoke = true
```

### 15.6B Global Difficulty Modifier
Detailed behavior contract: Section 5B.2.

Recommended configuration shape:
```toml
[difficulty.global]
enabled = true
value = 1.0
min_value = 0.75
max_value = 1.50
```

### 15.6C Optional Challenge Modifier System
Detailed behavior contract: Sections 5B.3 through 5B.11.

Recommended configuration shape:
```toml
[difficulty.challenge]
enabled = true
scope_mode = "auto" # auto | player | world
allow_player_adjustment = true
allow_raise = true
allow_lower = true
default_value = 1.0
min_value = 0.75
max_value = 1.50
step = 0.10
cooldown_minutes = 120
max_changes_per_player = 5
max_world_changes = 10
require_vote_in_global = true
vote_threshold = 0.60
vote_timeout_seconds = 120
admin_override = true
```

### 15.7 Compatibility
```toml
[compat]
auto_detect = true
default_enable_detected_integrations = true

[compat.apotheosis]
enabled = true
mode = "hybrid" # independent | derived_stage | scalar | hybrid
allow_world_tier_conditions = true
allow_world_tier_stage_unlocks = true
allow_world_tier_loot_scaling = true
loot_unsafe_mode_policy = "block" # block | downgrade_additive | disable_profile_branch
# Phase 9 pressure-event meaning: influences mutation pressure/pool eligibility/reward scaling only
# and must not assume wave spawning/composition/unit orchestration.
allow_world_tier_invasion_scaling = true
allow_world_tier_mutator_scaling = true
```

### 15.8 Client
```toml
[client]
show_affix_names = true
mutation_nameplates = true
mutation_nameplate_distance = 12.0
show_stage_toasts = true
show_invasion_warning_overlay = true
show_ascension_notifications = true
```

Mutation overhead nameplates are client-controlled independently of Jade's `show_affix_names` option and mutation outlines. The maximum camera-to-mob distance is configurable from 1 to 64 blocks, default 12. Clear camera-to-eye collision visibility is always required; names use only the depth-tested rendering path. Server mutation naming preserves the custom name and identity but never forces it always visible. Loading current saved mutation provenance clears any saved always-visible flag. Ownership is synced by entity ID and UUID on tracking and live application, including generated mutations and mutated replicas. Ordinary named entities are outside this policy. See the performance budget for raycast caching and frame limits.

---

## 16. Datapack Object Sets

Required custom object types:
- `stages`
- `trigger_rules`
- `rules`
- `ascension_rewards`
- `ascension_offers`
- `mob_mutators`
- `mutation_pools`
- `loot_profiles`
- `invasion_profiles`
- `integration_profiles`

Path convention:
- datapack objects load from `data/<namespace>/<object_type>/*.json`
- example: `data/worldawakened/ascension_rewards/ember_blood.json` -> `worldawakened:ember_blood`
- do not add an extra `worldawakened/` folder layer under the namespace folder

Optional mapping datasets:
- entity type to boss flags
- entity type to default mutation eligibility
- item to icon/loot metadata
- structure/loot table to category hints
- optional later ascension reward pool mappings

Design note:
- `entity type to boss flags` exists specifically so pack authors can classify future modded bosses without waiting for dedicated compat code.

Implementation note:
- object load should support datapack reload
- object disable should be granular

Detailed authoring contract:
- `docs/DATAPACK_AUTHORING.md`

### 16.1 Datapack Schema Versioning

All World Awakened datapack objects may optionally include:
- `schema_version: integer`

Behavior:
- missing version defaults to schema version `1`
- newer schema handlers should preserve compatibility with earlier supported schema versions unless the newer handler explicitly declares that version incompatible and raises a validation error
- incompatible schema versions must raise validation errors
- schema validation errors disable the offending object and must not crash the mod by themselves

---

## 17. JSON Shape Requirements

### 17.0 Shared Object Field

All World Awakened object types may optionally include:
- `schema_version`

### 17.0A Shared Condition Node (Canonical)

All condition arrays (`conditions`, `requires_conditions`, `forbidden_conditions`, `trigger_conditions`, component-level `conditions`) must use:
- `type`
- `parameters`
- optional `enabled`
- optional `debug_label`

Logical wrappers are also condition nodes:
- `all_of` with `parameters.conditions[]`
- `any_of` with `parameters.conditions[]`
- `not` with `parameters.condition`

Conditions must declare allowed scopes through shared metadata and are invalid outside allowed scopes.

### 17.0B Shared Action Node (Canonical)

All action arrays (`actions`) must use:
- `type`
- `parameters`
- optional `enabled`
- optional `priority`
- optional `debug_label`

Actions must declare:
- allowed scopes
- idempotency behavior
- persistence behavior

### 17.0C Shared Scope Fields

Scope-bearing objects must use canonical scope IDs from Section `3B`.

v1 currently implemented scope fields:
- `trigger_rule.source_scope`: `world | player`
- `rule.execution_scope`: `world | player | entity | spawn_event`

Additional canonical scope IDs (`loot`, `invasion`, `event_context`) are framework-level contracts and may appear in future object shapes when promoted.

### 17.0D Shared Status Metadata

All condition/action/component catalogs and major object-shape extensions must use status labels from Section `3F`:
- `implemented`
- `planned`
- `reserved`
- `deprecated`

### 17.0E Shared Component Composition Metadata

Component-bearing objects (`mutator.json`, `ascension_reward.json`) must honor shared composition semantics (Section `3E`) with explicit metadata where applicable:
- `stacking_group`
- `duplicate_policy`
- `max_instances`
- `composition_priority`
- `conflicts_with`
- `exclusive_with`
- `requires_component_types`
- `forbidden_component_types`

### 17.1 `stage.json`
Required support:
- `id`
- `aliases`
- `display_name`
- `description`
- `icon`
- `sort_index`
- `visible_to_players`
- `tags`
- `default_unlocked`
- `progression_group`
- `unlock_policy`

### 17.2 `mutator.json`
Required support:
- `id`
- `display_name`
- `components[]`
- `enabled`
- `weight`
- `eligibility`
- `conditions`
- component composition options (`enabled`, `priority`, `parameters`, `conditions`, `exclusions`, `conflicts_with`, plus shared composition metadata from Section `3E`)
- stacking rules
- visuals

### 17.3 `mutation_pool.json`
Required support:
- `id`
- `enabled`
- `conditions`
- mutator refs
- weights
- stage filters
- Apotheosis tier filters

### 17.4 `trigger_rule.json`
Required support:
- `id`
- `trigger_type`
- `conditions` (shared condition nodes from Section `17.0A`)
- `actions` (shared action nodes from Section `17.0B`)
- `cooldown`
- `one_shot`

### 17.5 `invasion_profile.json`
Required support:
- `id`
- `display_name`
- trigger mode
- conditions
- stage filters
- dimensions/biome filters
- warning/duration/cooldown
- pressure modifier
- tags
- rewards
- cooldowns

### 17.6 `loot_profile.json`
Required support:
- `id`
- target tables
- entries
- replace mode
- conditions
- stage filters
- Apotheosis tier filters

### 17.7 `ascension_reward.json`
Required support:
- `id`
- `display_name`
- `description`
- `icon`
- `components[]`
- `components[].power_contribution` (non-negative integer; enabled component contributions are summed for rarity power)
- `requires_conditions` (shared condition nodes from Section `17.0A`)
- `forbidden_conditions` (shared condition nodes from Section `17.0A`)
- `unique_group`

### 17.8 `ascension_offer.json`

An optional `theme` ID overrides the global presentation. See [Ascension themes](ASCENSION_THEMES.md).
Required support:
- `id`
- `display_name`
- `trigger_conditions` (shared condition nodes from Section `17.0A`)
- `stage_filters`
- `choice_count`
- `selection_count`
- candidate reward refs or tags
- `offer_mode`
- `offer_repeat_policy`
- `reward_repeat_policy`

---

## 18. Debug and Command Surface

Normative output and trace/provenance payload details are defined in [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md).

Required commands (v1):
- `/wa stage list`
- `/wa stage list player <player>`
- `/wa stage list global`
- `/wa stage unlock <id>`
- `/wa stage unlock <id> player <player>`
- `/wa stage unlock <id> global`
- `/wa stage lock <id>`
- `/wa stage lock <id> player <player>`
- `/wa stage lock <id> global`
- `/wa trigger fire <id>`
- `/wa trigger fire <id> player <player> [dimension <dimension_id>]`
- `/wa trigger fire <id> global [dimension <dimension_id>]`
- `/wa invasion start <profile_id>`
- `/wa invasion stop`
- `/wa mob inspect`
- `/wa mob inspect <entity>`
- `/wa loot evaluate <target_type> <target_id> [player] [dimension]`
- `/wa loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
- `/wa compat list`
- `/wa apotheosis tier inspect`
- `/wa ascension list <player>`
- `/wa ascension pending <player>`
- `/wa ascension open <player>`
- `/wa ascension grant_offer <player> <offer_id>`
- `/wa ascension choose <player> <instance_id> <reward_id>`
- `/wa ascension active <player> <reward_id>`
- `/wa ascension revoke <player> <reward_id>`
- `/wa ascension reopen <player> <instance_id>`
- `/wa ascension clear <player> <instance_id>`
- `/wa ascension inspect <player>`
- `/wa debug reset global stages`
- `/wa debug reset global triggers`
- `/wa debug reset global rules`
- `/wa debug reset global all`
- `/wa debug reset player <player> stages`
- `/wa debug reset player <player> triggers`
- `/wa debug reset player <player> rules`
- `/wa debug reset player <player> ascension`
- `/wa debug reset player <player> all`
- `/wa debug clear global stage <id>`
- `/wa debug clear global trigger <id>`
- `/wa debug clear global rule <id>`
- `/wa debug clear player <player> stage <id>`
- `/wa debug clear player <player> trigger <id>`
- `/wa debug clear player <player> rule <id>`
- `/wa debug clear player <player> ascension_instance <instance_id>`
- `/wa dump active_rules`
- `/wa dump active_rules player <player> [dimension <dimension_id>]`
- `/wa dump active_rules global [dimension <dimension_id>]`
- `/wa reload validate`

Command targeting notes:
- `global` means the shared save-wide progression bucket, not a second Minecraft world
- `dimension <dimension_id>` overrides world-context evaluation for the command pass without changing the targeted `player` or `global` persistence bucket
- ascension runtime `instance_id` values are short opaque command-safe IDs such as `wao_ab12cd34`; inspect/debug output must surface `offer_id` and `source_key` separately for provenance
- operator-facing ascension output should expose clickable copy and suggest-command actions for runtime IDs and common next actions where the client supports chat click events
- operator command arguments that target loaded authored objects or pending runtime instances should provide Brigadier suggestions from the live runtime state
- the `/wa debug` tree is only available when `general.enable_debug_commands = true`

Optional difficulty commands (when difficulty/challenge subsystems are enabled):
- `/wa difficulty global get`
- `/wa difficulty global set <value>`
- `/wa difficulty global reset`
- `/wa difficulty personal get`
- `/wa difficulty personal set <value>`
- `/wa difficulty world get`
- `/wa difficulty world set <value>`
- `/wa difficulty vote yes`
- `/wa difficulty vote no`

Required future performance-debug surfaces:
- `/wa debug perf [reset]` reports or clears bounded server counters for spawn attribution, mutation processing, rules, loot, pressure scheduling and particle emission. See [performance budgets](PERFORMANCE_BUDGETS.md).
- `/wa debug rules`
- `/wa debug mutators`

These commands are expected to expose bucket sizes, evaluation counts, spawn mutation counts, and timing summaries once implemented.

### 18.1 Command Permission Model

Command permissions must be explicit.

Player-safe self-service commands:
- `/wa ascension open` for the executing player
- `/wa ascension pending` for the executing player
- `/wa ascension list` for the executing player
- `/wa ascension inspect` for the executing player when server policy allows self-inspection
- optional `/wa difficulty personal *` commands when player adjustment is enabled by server policy
- optional `/wa difficulty vote yes|no` when a world-scope vote is active and voting is enabled

Operator or admin commands:
- all stage mutation commands
- all manual trigger and invasion commands
- `/wa dump active_rules`
- `/wa reload validate`
- `/wa mob inspect`
- `/wa mob inspect <entity>`
- `/wa compat list`
- `/wa apotheosis tier inspect`
- any ascension command targeting another player
- `/wa ascension grant_offer`
- `/wa ascension choose`
- `/wa ascension revoke`
- `/wa ascension reopen`
- `/wa ascension clear`
- all `/wa debug reset *` commands
- all `/wa debug clear *` commands
- all `/wa difficulty global *` commands
- all `/wa difficulty world *` commands unless vote-based policy explicitly allows non-operator initiation
- operator override paths for difficulty vote flows

Console behavior:
- dedicated-server console has operator-equivalent authority
- console execution must bypass player-only targeting restrictions when a valid target is supplied
- console may bypass difficulty vote gates only when `admin_override` policy allows it
- player-executed `/wa mob inspect` with no explicit target should inspect the mob under the player's crosshair
- non-player sources must use `/wa mob inspect <entity>`

`mob inspect` output must include:
- entity type
- active mutators
- applied mutator components
- active visual presentation state when a mutator owns persistent presentation behavior (for example `glow_style`, `effect_particles`, or `ambient_particles`)
- source mutation pool
- source rules
- stage context
- mutation trace ID
- mutation depth or origin marker
- Apotheosis tier context (when active)
- final attribute deltas
- persisted mutation provenance keys
- currently resolvable vs missing mutator definition state
- failed-closed mutator component reasons when runtime surfaces/hooks/capabilities are unavailable
- explicit marker when foreign entity state was intentionally preserved instead of mutated

`ascension inspect` output must include:
- pending offers
- resolved offers
- chosen rewards
- forfeited rewards
- active permanent effects
- suppression state (`active`, `suppressed`, `partially_suppressed`, `suppressed_group`)
- suppression rejection state (`suppression_rejected_invalid_group_state`, `suppression_rejected_not_independently_supported`)
- source stages or tiers for each reward
- runtime offer instance IDs suitable for `reopen` and debug-clear targeting

Command semantics:
- operator-level commands mutate or invoke gameplay-facing state intentionally (`stage unlock|lock`, `trigger fire`, `ascension grant_offer|choose|revoke|reopen|clear`)
- debug-level commands are explicit persistence-bucket tools and may clear whole sections or exact entries without guessing hidden cascade rollback
- operator stage/trigger/rule inspection and mutation commands must expose explicit `player` and `global` targeting variants so console and remote operators can address one player or the shared progression bucket without relying on fallback
- manual trigger fire and rule-dump inspection must support optional `dimension <dimension_id>` overrides for world-context testing
- all future `/wa` commands must declare and follow one of three output layers: player-facing notification, operator command feedback, or inspect/debug output
- player-facing notifications must stay minimal, display-name-first, and free of raw authored/runtime IDs unless the surface is explicitly inspect/debug oriented
- concise non-debug operator outputs should prefer display names, short recovery guidance, and action affordances over raw internals
- dense raw IDs, source keys, reason codes, and provenance belong in inspect/debug surfaces first; concise operator commands may append extra raw detail only when `general.debug_logging = true`
- `general.debug_logging = true` must enrich concise operator output, not replace it with dense-only output
- new command surfaces must not leak copy/debug affordances into normal gameplay notifications when the same action is already available through the intended player-facing path
- command implementation should route operator/debug output through shared helper formatting paths to keep the three-layer model consistent across subsystems
- player/operator failure lines should use human-readable rejection mapping language; raw diagnostic codes/details remain inspect/debug-oriented payloads
- `ascension revoke <reward_id>` must reverse the chosen reward and reopen matching resolved offer instances when such instances exist
- `ascension reopen <instance_id>` must move a resolved offer instance back to pending and restore access to that instance's candidate choices
- `ascension clear <instance_id>` must remove pending or resolved offer history for that exact runtime instance without reopening it
- `ascension choose` must target runtime `instance_id`, not only templated `offer_id`
- `ascension active <reward_id>` may resolve the currently visible pending instance directly for operator convenience in one-pending-offer mode
- `debug reset` commands must target whole persisted buckets (`stages`, `triggers`, `rules`, `ascension`, `all`)
- `debug clear` commands must target explicit authored/runtime identities (for example stage ID, trigger ID, rule ID, or ascension runtime instance ID)
- when `general.enable_debug_commands = false`, the debug tree must not be registered

### 18.2 Phase 5+ Runtime Testability and Command-Driven Verification Contract

World Awakened phases that operate on hot paths, external conditions, random selection, or deferred runtime state must be testable through explicit command-driven verification surfaces.

Required verification surface types:
- `inspect`: show current state or resolved runtime state
- `evaluate`: dry-run the real pipeline against a target context
- `force`: bypass selection randomness or scheduling uncertainty where safe for operator testing
- `controlled_live_test`: execute an end-to-end bounded runtime path using the real compiled pipeline

Hard rules:
- debug/test commands must use the real compiled runtime evaluation path wherever possible
- dry-run paths must report the same eligibility and rejection logic as live runtime
- forced paths may bypass randomness or scheduling but must still enforce safety, composition, ownership, and policy rules unless a future explicit override mode is documented
- command-driven test paths must remain bounded and deterministic
- operator test commands must not become uncontrolled world-modification tools
- dry-run is the default mode unless live application is explicitly requested by command design

#### 18.2A Phase 5 - Mutators / Spawn

Required commands:
- `/wa debug mutators evaluate <entity_id> [dimension] [x] [y] [z]`
- `/wa debug mutators force_pool <entity_id> <pool_id> [dimension] [x] [y] [z]`
- `/wa debug mutators force_mutator <entity_id> <mutator_id> [dimension] [x] [y] [z]`
- `/wa debug spawn test <entity_id> [dimension] [x] [y] [z]`

Required behavior:
- `evaluate` builds a normal `spawn_event` context and dry-runs selector/pool/chance/mutator evaluation
- `force_pool` bypasses pool mutation chance and pool randomness but still enforces selector, composition, exclusion, and budget rules
- `force_mutator` bypasses selected-pool mutation chance and mutator weighting but still enforces composition, exclusion, and budget rules
- `spawn test` performs end-to-end controlled spawn-path verification using the real compiled pipeline and respects authored pool mutation chance
- mutator debug output must expose `selected_pool`, `chance_result` (`mutation_chance`, rolled/bypassed/skipped, pass/fail), and `final_outcome` including explicit `chance_failed`
- mutator/spawn debug output must expose the spawn origin and the resolved progression attribution used for stage gating

#### 18.2B Phase 6 - Spawn Pressure / Difficulty / Challenge

Required commands:
- `/wa debug pressure last`
- `/wa debug pressure replay <id>`
- `/wa debug pressure evaluate [dimension] [x] [y] [z] [player]`
- `/wa debug difficulty scalar [player]`
- `/wa difficulty global get`
- `/wa difficulty global set <value>`
- `/wa difficulty global reset`
- `/wa difficulty personal get`
- `/wa difficulty personal set <value>`
- `/wa difficulty world get`
- `/wa difficulty world set <value>`
- `/wa difficulty vote yes`
- `/wa difficulty vote no`

Required behavior:
- `pressure last` reports the most recent captured live spawn-pressure snapshot from the runtime mutator path and replays scalar resolution against current policy/state
- `pressure replay <id>` reports a captured snapshot by ID and replays scalar resolution against current policy/state
- `pressure evaluate` dry-runs spawn-pressure composition for a target context
- `difficulty scalar` reports resolved effective scalar inputs and final output for the target context
- difficulty commands must expose rejection reasons for bounds, permissions, cooldowns, vote requirements, and unsupported scope combinations
- `pressure evaluate` output must include: base values, dimension baseline, global modifier, challenge modifier, integration scalar inputs, final effective scalar, policy rejection reasons, resolved target context, peaceful/category gate outcomes, and category-data fail-closed status
- `pressure last` / `pressure replay` must expose captured runtime context (`dimension`, `position`, `entity`, `category`, `spawn origin`, attributed player context, stage snapshot, selected pool, chance roll mode/result) plus replay scalar output
- `difficulty scalar` output must include: resolved scope, global modifier, challenge modifier, integration inputs, final effective scalar, policy gates consulted, and active cooldown/usage/vote state when applicable
- debug/evaluate outputs must use the same compiled runtime structures and scalar service used by live execution; parity mismatch is a regression bug

#### 18.2C Phase 7 - Loot

Required commands:
- `/wa loot evaluate <target_type> <target_id> [player] [dimension]`
- `/wa loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
- `/wa debug loot evaluate <target_type> <target_id> [player] [dimension]`
- `/wa debug loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`

Supported target types include:
- `loot_table`
- `entity`
- `chest`
- `structure`
- `invasion_reward`

Required behavior:
- `loot evaluate` dry-runs the real loot-profile pipeline for the given target context
- `force_profile` evaluates one specific loot profile against the target context
- operator loot commands (`/wa loot evaluate|force_profile`) must emit concise operator summaries by default and append raw detail only when `general.debug_logging = true`
- debug loot commands (`/wa debug loot evaluate|force_profile`) must report evaluated canonical context (`loot_context_type`, `target_type`, `target_id`, `loot_table_id` when relevant, entity/mutation/invasion context, dimension/stage context, compat/scalar policy context), source reward event, gathered contributors, candidate/matched/rejected profile decisions, additive/replace/remove decisions, compatibility safety restrictions, and final outcome summary
- when Apotheosis compat is active, these commands must surface why a profile branch was blocked, downgraded, or allowed
- rejection output must include explicit reason categories for profile misses (for example scope/context mismatch, condition fail, policy block, unsupported reward event)
- output must make clear when duplicate-prevention blocked a non-repeatable contributor/profile in the same event pass

#### 18.2D Phase 8 - Invasions

Required commands:
- `/wa debug invasion evaluate <profile_id> [dimension] [x] [y] [z]`
- `/wa invasion start <profile_id>`
- `/wa invasion stop`
- `/wa invasion inspect active`
- `/wa invasion inspect profile <profile_id>`

Required behavior:
- `invasion evaluate` dry-runs scheduler/profile eligibility and reports why the invasion would or would not activate
- live `start`/`stop` commands remain the operational verification path for end-to-end invasion behavior
- evaluate and inspect output must expose scheduler decisions, cooldown gates, selected active profile, warning state, active tags, pressure modifier, duration/cooldown state, and invasion-gated mutation pool eligibility/rejections (including newly eligible or "unlocked due to invasion context" pools)

#### 18.2E Phase 9 - Compat / Integrations

Required commands:
- `/wa compat list`
- `/wa apotheosis tier inspect`
- `/wa debug compat evaluate <integration_id> [player] [entity] [dimension]`
- `/wa debug scalar provider <provider_key> [player] [entity] [dimension]`

Required behavior:
- `compat evaluate` shows integration activation gates, config state, loaded-mod state, profile state, and why compat-owned branches are active or inactive
- `scalar provider` shows raw provider output, fallback behavior, and resolved scalar contribution for the target context
- these commands must explain fail-closed outcomes when compat providers are absent or unavailable

---

## 19. Validation, Performance, and Observability

### 19.1 Validation Rules

On datapack reload, validate:
- duplicate IDs
- duplicate ascension reward IDs
- duplicate ascension offer IDs
- missing stage refs
- missing mutator refs
- missing ascension reward refs in offers
- invalid condition/action types
- invalid shared condition/action node shapes (missing `type` or missing/non-object `parameters`)
- condition/action scope violations against Section `3B` allowed scopes
- invalid logical wrapper payloads (`all_of`, `any_of`, `not`)
- invalid config gates
- impossible pool selections
- `choice_count < 1`
- `selection_count != 1` in v1
- no valid candidate rewards after filtering
- empty mutation `components[]`
- empty ascension reward `components[]`
- unknown mutation component types
- unknown ascension component types
- incompatible component combinations
- invalid component parameters
- impossible component compositions
- component compositions with no valid runtime result
- over-budget mutation compositions when budget rules apply
- performance budget threshold exceedance for scope rule buckets (`maximum_rules_per_bucket`)
- performance budget threshold exceedance for per-event evaluated rule count (`maximum_rules_evaluated_per_event`)
- performance budget threshold exceedance for actions per rule (`maximum_actions_per_rule`)
- performance budget threshold exceedance for mutators per spawn (`max_mutators_per_spawn`)
- performance budget threshold exceedance for components per mutator (`max_components_per_mutator`)
- action-chain complexity violations against single-pass depth rules (`max_action_chain_depth`)
- unsupported duplicate component combinations when duplicates are disallowed
- forbidden duplicate policy violations (`duplicate_policy=forbid`)
- component `max_instances` exceeded
- missing required companion component types (`requires_component_types`)
- forbidden companion component types present (`forbidden_component_types`)
- explicit component conflict hits (`conflicts_with`, `exclusive_with`)
- stacking-group overflow and composition-order ambiguity
- invalid icon references for ascension rewards or offers
- conflicting exclusive-stage definitions
- Apotheosis-only conditions while integration disabled
- unsafe replacement/removal behavior against Apotheosis-sensitive loot targets when Apotheosis compat is active
- incompatible loot profile modes for Apotheosis-sensitive targets
- attempted destructive overrides of Apotheosis-owned tier-gated loot paths
- unsupported entity IDs/tags
- invasion profiles with no valid spawn entries
- unsupported or incompatible schema versions
- invalid global difficulty config bounds/defaults
- invalid challenge scope mode or unsupported scope-mode combination
- invalid challenge bounds/defaults/step/cooldown
- invalid challenge vote configuration when vote requirement is enabled
- activation-path settings that conflict with disabled difficulty/challenge subsystems
- invalid status taxonomy usage (missing status where required)
- `planned` status usage violations in strict validation mode
- `reserved` status usage in authored runtime content
- `deprecated` status usage without migration warning text when migration target is known

Validation policy:
- log clear object-scoped errors
- disable the broken object and any directly dependent objects, not unrelated World Awakened systems
- avoid whole-mod crash unless startup integrity is impossible
- performance threshold violations should emit warnings by default and may optionally disable offending objects/branches by policy
- apply Section `3F` status-mode policy consistently across all object types and catalogs
- never silently substitute a different ascension reward or offer without logging
- never silently destroy Apotheosis tier-gated loot behavior; enforce explicit fallback behavior when unsafe overrides are encountered
- for unsafe Apotheosis-sensitive loot operations, the policy outcome must be explicit: block operation, downgrade to safe additive behavior, or disable the offending profile branch
- surface summary through debug command

### 19.1A Canonical Error Code Naming Guidance

Structured diagnostics should use stable uppercase snake-case error codes in this form:
- `WA_<DOMAIN>_<DETAIL>`

Guidelines:
- `DOMAIN` should identify the subsystem, such as `STAGE`, `SCHEMA`, `ASCENSION`, `RULE`, `PRESSURE_TIER`, `NETWORK`, or `INTEGRATION`
- `DETAIL` should describe the failure condition precisely
- published error codes should remain stable once used in logs, tests, or tools

Examples:
- `WA_STAGE_REF_MISSING`
- `WA_SCHEMA_UNSUPPORTED`
- `WA_ASCENSION_REWARD_INVALID`
- `WA_RULE_RECURSION_BLOCKED`
- `WA_PRESSURE_TIER_PROVIDER_INVALID`
- `WA_DIFFICULTY_GLOBAL_INVALID`
- `WA_CHALLENGE_SCOPE_INVALID`
- `WA_CHALLENGE_BOUNDS_INVALID`
- `WA_CHALLENGE_STEP_INVALID`
- `WA_CHALLENGE_VOTE_CONFIG_INVALID`
- `WA_CHALLENGE_MODE_UNSUPPORTED`
- `WA_PERF_RULE_EVENT_LIMIT_EXCEEDED`
- `WA_PERF_RULE_ACTION_COUNT_EXCEEDED`
- `WA_APOTHEOSIS_LOOT_OVERRIDE_BLOCKED`
- `WA_APOTHEOSIS_LOOT_MODE_UNSAFE`
- `WA_APOTHEOSIS_LOOT_TARGET_SENSITIVE`
- `WA_COMPONENT_TYPE_UNKNOWN`
- `WA_COMPONENT_COMPOSITION_INVALID`
- `WA_SCOPE_VIOLATION`
- `WA_CONDITION_SHAPE_INVALID`
- `WA_ACTION_SHAPE_INVALID`
- `WA_STATUS_MODE_VIOLATION`

### 19.2 Performance Constraints

Canonical limits, buckets, and guardrails are defined in [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md).

- datapack objects must compile into cached runtime structures during reload
- no raw JSON parsing may occur during spawn-time or event-time evaluation
- rule evaluation must operate on compiled condition trees or equivalent cached evaluators
- rule evaluation must inspect active scope buckets only; avoid full rule-set scans
- selector matching must use precompiled matchers
- spawn-time evaluation must run in bounded passes

### 19.3 Safety Guards

- global reroll limits must exist for mutator selection
- invasion duration/cooldown/pressure modifier policy bounds must enforce hard limits
- spawn pressure scalars must obey config hard limits
- rule recursion must be prevented
- repeated evaluation within the same tick should not reroll the same context outcome

### 19.4 Observability Guarantees

Debug mode must provide structured insight into evaluation.

The system must be able to answer:
- which rules matched
- which rules failed and why
- which ascension offer triggered and why
- why a reward was eligible or ineligible
- which mutator pool was selected
- why a mutator was rejected
- which stage conditions were active
- which integration gates were applied
- which effective difficulty scalar was applied
- which scalar layers composed that result (base, dimension baseline, global, challenge, integration, clamp reason)
- why difficulty/challenge adjustment requests were rejected (bounds, cooldown, permissions, scope, vote)

Minimum command support for observability:
- `/wa mob inspect`
- `/wa dump active_rules`
- `/wa reload validate`

Example spawn debug output:
```text
Entity: minecraft:zombie
Stage Context: worldawakened:nether_opened
Eligible Pools: undead_tier_1, overworld_night_stage_2
Selected Pool: undead_tier_1
Applied Mutation: my_pack:summoner_juggernaut
Components: reinforcement_summon, summon_cooldown, max_health_multiplier, armor_bonus
Rejected Mutation: my_pack:glass_cannon (component conflict)
```

### 19.5 Data Migration and Save Compatibility

World saves must remain stable when datapacks change.

Migration rules:
- removed stages remain recorded but marked inactive
- renamed stages should support alias mapping through stage aliases
- removed mutators on existing mobs remain until the entity despawns or is otherwise rebuilt
- removed invasion profiles must not invalidate already active invasions
- removed chosen ascension rewards remain recorded in save data, are not automatically substituted, and stop applying live effects once reconciliation detects the missing definition
- persisted difficulty/challenge modifier values that fall outside new config bounds should be clamped on load with structured warnings

Authoring-model migration rule:
- old assumptions that preset names (for example Juggernaut or Summoner) are privileged engine mutation types are invalid
- old assumptions that ascension `effect_type` names are final authored identities are invalid
- canonical authored identities are mutation/reward definition IDs backed by component compositions

Migration behavior must prefer graceful degradation over crashes.

### 19.6 Randomness and Determinism

Random behavior includes:
- mutator selection
- invasion profile selection
- loot bonus rolls

Requirements:
- randomness must use server-side seeded RNG or event-scoped derived seeds for authoritative outcomes
- repeated evaluation within the same tick should not reroll
- spawn-time results must be deterministic for a given spawn event
- multiplayer evaluation must not diverge between equally scoped observers because of client-side randomness

---

## 20. Networking and Client Sync

v1 client sync is intentionally minimal.

Must sync:
- stage unlock announcements
- invasion warning notifications
- ascension offer notifications and GUI-open data
- ascension selection request and resolved-state sync
- optional mutator nameplate/tooltip markers
- optional operator debug overlay data

Do not sync:
- full rule graph
- complete server evaluation internals

### 20.1 Packet Trust and Networking Authority Rules

Networking trust boundaries must remain explicit.

Clients may:
- request opening the ascension GUI
- request selecting an ascension reward from a pending offer
- request optional client-visible debug or inspect views only when permitted
- request challenge-modifier adjustments only through allowed server policy paths

The server is the sole authority for:
- pending offer existence
- runtime offer instance identity
- reward eligibility
- forfeiture and lockout state
- final reward application
- stage state
- invasion state
- any persistent progression or ascension mutations
- global difficulty and challenge modifier mutations

Rules:
- invalid, stale, or forged client packets must be ignored
- invalid or stale packets should emit debug-mode diagnostics without crashing the server
- no client packet may directly grant an offer, unlock a stage, or apply a permanent reward without server-side validation
- no client packet may bypass challenge/difficulty permissions, bounds, cooldowns, scope, or vote requirements

---

## 20A. Testing Strategy

Implementation should be backed by a small set of stable test categories.

Minimum categories:
- codec and datapack loading validation tests
- stage persistence save and load tests
- parallel stage-group independence and cross-group condition-reference tests
- deterministic reroll-prevention tests
- networking packet validation and stale-packet rejection tests
- stage alias and migration compatibility tests
- pressure-tier provider and condition-evaluation tests
- single-pass stage propagation guarantee tests (no same-event re-evaluation after unlock)
- global difficulty modifier bound, clamp-on-load, and reset tests
- challenge modifier scope-resolution and policy-validation tests
- challenge modifier cooldown/usage-limit and vote-flow tests
- challenge step-grid enforcement tests using stable numeric handling (no raw-double equality assumptions)
- dimension pressure baseline composition and default-fallback tests
- deterministic scalar composition tests across repeated identical snapshots
- rule budget truncation determinism tests (`maximum_rules_evaluated_per_event`, `maximum_actions_per_rule`)
- debug parity tests for pressure and scalar output versus live runtime composition
- optional world-context condition tests, including false-on-unavailable-context behavior
- mutator spawn-time limit validation tests (`max_mutators_per_spawn`, `max_components_per_mutator`)
- Apotheosis loot compatibility tests for additive composition and unsafe-mode fallback behavior
- debug trace ID stability tests per evaluation pass

Recommended rule:
- each implemented phase should add or update automated coverage in at least one relevant test category
- runtime-determinism and migration regressions should be treated as high-priority failures

### 20A.1 Phase 5-9 Manual Verification Sets

Phase 5 manual verification set:
- evaluate valid and invalid spawn contexts
- force valid and invalid pools
- force valid and invalid mutators
- run controlled spawn test
- verify `/wa mob inspect` provenance

Phase 6 manual verification set:
- evaluate spawn pressure in multiple dimensions
- inspect effective scalar composition
- test difficulty/challenge bounds, cooldowns, and permissions
- verify policy rejection diagnostics
- verify vote required/inactive paths and admin override policy behavior
- verify debug pressure/scalar output parity with live command-driven state changes

Phase 7 manual verification set:
- evaluate loot on valid and invalid targets
- force a profile on a target
- verify compat-safe downgrade/block behavior
- inspect final loot outcome summary

Phase 8 manual verification set:
- evaluate invasion eligibility
- run controlled invasion `start`/`stop`
- inspect scheduler, warning, duration, cooldown, and pressure-modifier behavior

Phase 9 manual verification set:
- inspect compat activation
- evaluate integration-gated behavior
- inspect scalar provider outputs
- confirm invasion-adjacent integration influence is limited to mutation pressure, mutation pool eligibility/scalar gates, and reward scaling
- verify fail-closed behavior when compat is missing or disabled

### 20A.2 Recommended Automated Coverage Additions

- dry-run command paths use compiled runtime graphs
- forced commands still enforce safety/composition/policy rules
- debug output contains candidate and rejection summaries
- pipeline mismatch between debug path and live path is treated as a regression
- Phase 6 scalar tests:
  - dimension baseline missing resolves to `1.0`
  - dimension baseline order is before global/challenge/integration layers
  - disabled global resolves to `1.0`
  - disabled challenge resolves to `1.0`
  - final scalar clamps correctly
  - identical snapshots resolve identical scalar output
- Phase 6 challenge tests:
  - auto-scope resolves correctly for `GLOBAL` and `PER_PLAYER`
  - invalid scope combinations reject cleanly
  - raise/lower policy gates are enforced
  - cooldown/usage are consumed only after committed writes
  - step enforcement is stable and float-safe
  - vote-required paths apply/reject correctly
  - invalid vote config rejects/disables cleanly
  - admin override obeys policy
- Phase 6 command tests:
  - unauthorized and out-of-bounds updates reject with explicit reason category
  - `get` reflects persisted state and `reset` restores configured target
  - vote commands reject when vote is inactive
- Phase 6 rule-budget tests:
  - deterministic truncation at `maximum_rules_evaluated_per_event`
  - oversized action list handling emits `WA_PERF_RULE_ACTION_COUNT_EXCEEDED`
  - budget overflow path never crashes server

### Command-Driven Verification Reuse Rule

All debug/evaluate/force commands for Phases 5 through 9 must reuse the same compiled runtime structures used by live gameplay:
- compiled selector indexes
- compiled rule buckets
- compiled mutator pools
- compiled loot profile matchers
- compiled invasion profile matchers
- compiled compat activation state
- compiled scalar provider views

Hard rule:
- no major subsystem may rely only on passive observation of natural runtime events for verification if a controlled evaluation path can be provided safely

---

## 20B. Native In-Game Configuration Direction

World Awakened will provide a native NeoForge configuration interface incrementally after the built-in Standard profile has been play-tested.

Hard design boundary:
- the server owns permissions, registry truth, validation, revisions, persistence, compilation, and apply authority
- the client owns presentation and an uncommitted draft only
- editor changes compile into the existing World Awakened definitions/override layer; the editor must not become a second gameplay engine
- raw datapacks remain available for advanced features that cannot be represented clearly

Implemented native editor scope:
- `/wa config` opens a native dashboard for authorised operators; integrated-server owners are authorised even when cheats are disabled
- the dashboard reports real loaded-definition counts and routes to World Phases, Mob Mutations, Ascension, profile management, and Global Settings; full Mutator, advanced multi-component Reward, and World Events editors remain visibly unavailable
- active profile choices are bundled Standard, Start Empty, and an independent Copy Standard; Start Empty excludes bundled gameplay definitions while retaining external datapacks and available mutator templates, and Copy Standard disables the bundled source after materializing its definitions in world storage
- overall intensity, bundled-gameplay enablement, mutation enablement/frequency/multiple-mutation cap, pressure-event enablement/frequency, and Ascension enablement are editable
- progression mode is editable before progression history exists; the server blocks a mode switch once saved progression history would make migration unsafe. Stages and supported unlock milestones are authorable, and definition edits do not erase existing unlocked-stage history
- Cancel sends nothing; Reset restores the built-in Standard values in the local draft and still requires Apply
- every apply packet repeats the server permission check, validates bounded values, and carries a base revision so stale clients cannot overwrite newer state
- accepted settings persist in world `SavedData`; disabling active pressure events ends the active event, while existing mutated mobs, stage history, and Ascension ownership are preserved
- the first world initialization seeds native settings from existing common-config values and the saved global intensity; after that, world-persistent native settings are authoritative for the exposed controls, while TOML kill switches and safety bounds remain authoritative guardrails
- changing the bundled-gameplay gate candidate-compiles through the normal datapack loader before atomic publication
- mutation/event frequency overrides and mutation caps are bounded runtime layers over compiled definitions, including external datapacks; they do not rewrite authored JSON or create a second engine
- Mob Mutations keeps one master/detail editor: its left browser presents collapsible World Phases and Pressure Events sections, while selecting either kind opens its real definition in the same right-hand editor. A phase detail selects Dimension and then a named Mob Config; event pools remain independent and preserve their event-only conditions. Its Mutators container provides equal-width Curated and Generated navigation tabs. Curated contains the existing Selected Mutators and Rare Combinations controls. Generated edits the referenced mob-mutation effect-generation pool: its minimum/maximum combination size and its selected configured effects, including relative effect weights. Its selector also creates, edits, and removes world-authored reusable configured effects through the shared component picker and configuration form. That form persists the canonical effect `parameters`, `power`, `selection_weight`, and optional `name_descriptor`; list weight edits update that same `selection_weight`. An empty configured-effect list is valid and produces no generated result; it never receives implicit or fallback effects. Selecting Curated or Generated explicitly changes the local source mode; switching back to the unchanged original mode clears that temporary source-mode draft edit. An existing Mixed pool is retained untouched until an operator makes an explicit replacement choice. Apply persists the pool and generation-definition overrides atomically. The existing stored `curated` combination mode is displayed as Defined; Any Compatible and Defined retain their existing runtime behavior. Standard's fifteen canonical pools are presentation-grouped without changing IDs or runtime selection passes
- custom track JSON may omit an empty `tiers` collection; both snapshot clients and the server codec treat that as an empty list. A present non-array `tiers` value is invalid and must be rejected rather than silently repaired
- World Phases is also a master/detail editor: a searchable, collapsible phase browser uses consistently aligned rows whether or not a scrollbar is present. Rows show authored On/Off state, amber Unsaved state for the selected draft, and compact up/down controls on the selected row. Display, movement eligibility, draft changes, and persisted runtime order all use the same `sort_index` sequence. Starting/default-unlocked state is independent of ordering: a starting phase remains movable, cumulative progression may contain several, and exclusive/replace-group conflicts remain server-validated. Selecting a phase opens a bold phase/source header and exactly three bordered sections in order: General, Mob Mutation Dimensions, and Unlock Conditions. Unlock Conditions supports one to three simple milestones joined by one flat AND/OR operator; centred separators mirror the selected operator, its explanation sits directly below Add Condition, and the section wraps its actual content. AND completion is durable and order-independent, while Starting Phase and Manual remain exclusive single modes. Generated group tokens include the complete condition set so changed groups cannot consume stale completion. The compact name and description fields identify themselves through tooltips; descriptions accept normal authored prose beyond the vanilla short-text default and expose their complete value in the hover tooltip. Hidden progression-group IDs remain preserved, new phases use the profile's main group, and ordering controls only reorder that group. Unsupported advanced datapack trigger logic is preserved rather than simplified. Apply, restore/delete, discard, and reset continue through existing revisioned operations. Destructive confirmation controls name the actual action, and wrapped confirmation help is centred. Runtime unlocked/locked state remains an inspection concern.
- Ascension uses the same searchable master/detail, outlined-section, transient-feedback, confirmation, scrollbar, tooltip, revision, Apply, Restore Source, Discard Changes, and Reset All Defaults conventions. Its detail order is General, Ascension Choices, then When to Offer. The reward selector owns selection, creation, editing, and confirmed deletion/restoration. Compact world-authored choices may combine one to twelve live reward effects, including repeated attribute modifiers; the effect picker groups the complete registered catalogue into Stats, Survival, Mobility, Combat, Exploration, and Progression. It disables entries without a real player reconciliation handler, renders both lines muted without a hover highlight, and explains why on hover. The editor applies reward changes atomically with the offer. Availability defaults to following an existing World Phase. Custom availability reuses the one-to-three-condition AND/OR editor, always displays its operator, uses matching gold separators between condition rows, and may copy a phase's current conditions into an independent draft. Enabled offers without a phase or explicit generated grant trigger fail server validation. `once_per_player` is the normal mode; `once_per_source` is visibly advanced.
- pool edits persist as full canonical `MutationPoolDefinition` objects in world `SavedData`, with explicit source-backed override and world-owned creation/deletion semantics and a profile revision independent from runtime settings
- Progression creates stable-ID `StageDefinition` plus supported `TriggerRuleDefinition` pairs atomically; names can change without changing references, and dependency summaries/rejections protect shared stages
- The normal native-editor presentation is one World Phases timeline. Mob Mutations selects a phase once, then a dimension, then a named Mob Config; the same browser also exposes pressure-event mutation pools without routing through another screen. Pool `enabled` controls gameplay participation and never configuration membership: disabled configurations remain selectable/editable and display Off in a bordered read-only status cell, while removal is separate phase metadata. Create starts a clean disabled specialised draft with no eligible mobs or mutators; it never clones the selected configuration. Such an incomplete draft may be persisted while disabled but must pass ordinary mob/mutator validation before it can be enabled. Create, Rename, Enable/Disable, Remove, and source-backed Restore are explicit actions in the Mob Config picker; the main header is limited to aligned selection controls and read-only status. Component settings use searchable registry selectors for supported IDs; `effect_particles` produces status-effect-coloured visuals without applying that effect, while `ambient_particles` uses a supported raw particle ID for atmospheric visuals. `equip_item` includes an equipment-slot picker: hand slots permit held items and armour/body slots filter to items whose vanilla `Equipable` data declares that slot. Local Discard does not publish, and Restore Source removes only an applicable source-backed world override or reactivates removed source-backed metadata; when no restore is available the disabled control describes the current source instead of implying an error. Reset All Defaults is a separate destructive, operator-only, revision-checked action with explicit confirmation: it clears world-authored profile definitions and overrides, selects bundled Standard, and restores built-in global editor settings. It does not modify external datapack files or earned progression history. Client-authored submissions prune only already-unresolvable tier mappings whose pool is absent from both the active source graph and the submitted authored graph, allowing earlier inconsistent saves to recover without hiding new server validation failures. Hidden authored conditions survive edits. Internal difficulty-track/tier records remain a migration-safe authoring representation, not progression state; external datapacks and old saved metadata remain valid.
- Native-editor apply/failure feedback is transient rather than part of the saved screen state. It shares the breadcrumb row, reserves separate left and right regions so the breadcrumb and feedback do not overlap, and expires after a bounded display period. The visible message is concise; long authoritative server validation text remains available from the feedback tooltip until it expires.
- Each named mob configuration references a shared stage, one dimension, and an ordinary pool. At most one Default Mobs configuration exists per phase/dimension. Enabled specialised configurations require non-empty, non-overlapping eligible-mob sets; publication subtracts only enabled specialised configurations' mobs from Default Mobs before the existing ordinary-pool selection pass. For an unrestricted Default Mobs pool, publication materializes the current server's eligible living-entity registry minus the enabled specialised selections into the compiled runtime definition; the authored wildcard remains unchanged. A disabled specialised configuration therefore returns its mobs to Default Mobs coverage on the next publication. If subtraction leaves no remaining eligible mobs, that compiled default is disabled rather than interpreted as a wildcard.
- Publication orders phase mappings by stage order and compiles them into existing stage conditions: the configuration stage must be unlocked and every higher mapped phase must be locked. No second progression state machine or mutation roll is introduced.
- track compilation occurs off the gameplay hot path; pressure-event and ungrouped datapack pools remain independent and are never guessed into tracks from dimension similarity
- apply decodes through existing codecs, validates numeric bounds, trigger/event context, stage/pool dependencies, mutator references/weights, running-server dimensions, and server-derived living entity types, then republishes the existing snapshot atomically
- reload overlays each saved authored graph once; Revert removes a source-backed override, while Delete removes a world-owned definition only after dependency validation
- unsaved pool drafts remain client-only; navigation warns before discard, entity/mutator selector Cancel preserves the parent draft, and stale concurrent editors are rejected rather than merged
- stage unlock summaries must derive from the trigger whose matching `stage_locked` guard identifies that stage's direct milestone. Extra `unlock_stage` catch-up actions are indirect effects and must not replace an earlier stage's ordinary summary
- registry selectors show server-derived readable names plus IDs/namespaces, retain selection while filtering, and require explicit confirmation for single-choice unlock targets

Registry-aware authoring contract:
- selector data comes from the actual running server and is cached outside gameplay hot paths
- initial selector work starts with living entity types, then reuses the pattern for effects, items, blocks, biomes, dimensions, and tags
- entries show a readable name, raw ID, namespace/mod, and safe classification where reliable
- removed or missing registry IDs remain visible as validation errors and are never silently substituted
- the implemented living-entity selector enumerates the running server registry only when the editor opens, filters by actual `LivingEntity` construction, and shows readable name, raw registry ID, and namespace

Simplified rule authoring contract:
- user-facing rules use `WHEN -> IF -> THEN`
- `source_scope`, `execution_scope`, persistence buckets, and spawn contexts remain internal
- the editor infers internal scope from the event, conditions, outcome, and friendly target choice where unambiguous
- impossible or ambiguous combinations are unavailable or rejected with a plain-language explanation

The concise architecture, migration risks, and delivery order are defined in `docs/SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md`. The former hosted web plan is retired.

---

## 21. Historical Implementation Timeline (Non-Normative)

This retained timeline records completed delivery milestones and earlier exit criteria. It is not a current implementation plan and must not be used to infer missing scope; current behavior is defined in the preceding contract sections and the subsystem references.

### Phase 0 (Complete) - Contracts and Loading Foundation
- finalize JSON schema contracts and codecs for all World Awakened object sets
- establish datapack load/reload pipeline for World Awakened content
- implement baseline validator framework and structured validation summary
- create config categories and runtime feature gates
- establish debug logging categories and diagnostics format
- establish the initial automated test harness for codec, validation, persistence, and deterministic-runtime coverage
- define shared entity selector and boss-classification contracts for generic modded mob support
- define conflict-resolution, recursion-prevention, and schema-version semantics before downstream systems are built
- define and validate payload contracts for optional world-context rule conditions (`world_day_gte`, `player_distance_from_spawn`)
- define immutable evaluation snapshot model, runtime layer boundaries, and canonical event pipeline

Exit criteria:
- `/wa reload validate` returns a structured summary
- malformed objects are disabled without crashing the mod
- all required object folders can be discovered and parsed
- hot-path evaluators operate on compiled runtime structures, not raw JSON
- optional world-context condition payloads validate with actionable diagnostics
- runtime traces can identify the active evaluation layer and rejection reason category

### Phase 1 (Complete) - Stage Core and Persistence
- implement stage registry/cache and ID resolution
- implement world `SavedData` progression state store
- scaffold per-player progression state store (even if partial behavior in v1)
- implement stage API contract (`unlock`, `lock`, queries, group resolution)
- implement command baseline for stage operations
- support inactive legacy stages and alias-based resolution for renamed stages

Exit criteria:
- stage unlock/lock persists across world restart
- stage IDs are authoritative in logic path
- `/wa stage list`, `/wa stage unlock`, `/wa stage lock` function end-to-end
- progression mode transitions do not corrupt existing save data

### Phase 2 (Complete) - Trigger Engine
- implement trigger adapters for v1 event inputs
- load and evaluate `trigger_rules` with scope, cooldown, and one-shot semantics
- wire trigger actions to stage unlocks/event emissions/counters
- implement manual trigger test path
- implement boss-kill detection against entity IDs, tags, and boss-flag data maps
- enforce snapshot immutability during trigger evaluation

Exit criteria:
- dimension entry, advancement, and boss-kill triggers operate correctly
- trigger cooldown and one-shot behavior is enforced
- `/wa trigger fire <id>` can exercise trigger flow for debugging

### Phase 3 (Complete) - Rule Engine Core
- implement generic condition/action evaluation framework
- support execution scopes: `world`, `player`, `entity`, `spawn_event`
- implement optional world-context condition evaluators (`world_day_gte`, `player_distance_from_spawn`) for rules
- implement deterministic priority + chance + cooldown handling
- enforce single-pass stage propagation guarantee for v1 event passes
- add active-rule introspection support
- emit stable per-pass debug trace IDs when debug tracing is enabled
- enforce conflict-resolution and recursion-prevention contracts

Exit criteria:
- rules can be evaluated independently of mutators/loot/invasions
- invalid condition/action types are rejected with clear diagnostics
- world-context rule conditions evaluate deterministically and fail closed when context is unavailable
- stage unlocks triggered during an event pass do not re-evaluate that same event pass
- `/wa dump active_rules` reports usable rule state
- same-context re-evaluation within a tick does not reroll outcomes

### Phase 4 (Complete) - Ascension Choice System
- implement player-scoped ascension offer state and persistence
- implement ascension component-type registry plus reward/offer definition loading
- implement clickable chat notification flow and server-authoritative selection
- implement the themed reward cards, explicit confirmation and acknowledged selection flow
- implement one-pending-offer queue semantics for v1
- implement passive permanent reward reconciliation on login and respawn
- implement ascension command and inspect surface

Exit criteria:
- eligible stage or rule events can grant pending offers
- players can choose exactly one reward from an offer
- forfeited rewards remain locked out for that offer
- client selection requests are validated server-side and cannot bypass lockout or eligibility rules
- repeated login or respawn does not duplicate-stack rewards

### Shared Contract Lock-In Impact (Current Update)

These shared-contract additions are framework-level and do not reset completed phase status.

Phase impact expectations:
- Phase 0: spec/docs/validation contract alignment only
- Phase 1: no major runtime behavior change expected
- Phase 2: trigger docs/validation wording aligned to shared action + scope contracts
- Phase 3: rule docs/validation wording aligned to shared condition + action + scope contracts
- Phase 4: ascension component docs/validation wording aligned to shared composition + status contracts
- Phase 4/ongoing: add suppression-aware ascension reconciliation so chosen rewards remain permanent while live effects can be safely disabled where allowed
- Phase 5: mutator runtime must satisfy composition + performance budget contracts (`COMPOSITION_AND_STACKING.md`, `PERFORMANCE_BUDGETS.md`)
- Phase 5: preserve strict ownership boundaries so mutator and reward application reconcile only World Awakened-owned state, use WA-owned carriers where needed, and fail closed when external capabilities, hooks, or carrier classes are unavailable
- Phase 6: rule-event and spawn guardrails must satisfy performance budget and debug-observability contracts
- Phase 7-9: downstream systems (loot/invasion/compat) must preserve bounded evaluation and traceable rejection diagnostics
- Phase 10: native editing must use server-derived registry selectors and runtime-validated revision/apply safeguards while still surfacing composition/performance diagnostics
- Phase 11: hardening must confirm telemetry/debug surfaces, large-pack stability, linked-session safety (auth/token/revision/apply), and regression coverage for earlier-phase guardrails

Outcome rule:
- all future systems must extend these shared contracts instead of defining subsystem-specific condition/action/scope/composition/status variants

Cross-phase quality gate:
- no phase may remove, wipe, normalize, or broadly rebuild third-party player/entity modifiers, effects, visuals, or runtime state outside explicitly documented World Awakened-owned identities

### Phase 5 - Mutators and Pools
- implement mutation component-type registry and v1 behavior set
- implement mutation pool matching and weighted selection
- apply mutators at spawn-time with stacking/exclusivity enforcement
- implement command-driven verification surfaces for mutators/spawn:
  - inspect: `/wa mob inspect` or `/wa mob inspect <entity>`
  - evaluate: `/wa debug mutators evaluate <entity_id> [dimension] [x] [y] [z]`
  - force: `/wa debug mutators force_pool <entity_id> <pool_id> [dimension] [x] [y] [z]`, `/wa debug mutators force_mutator <entity_id> <mutator_id> [dimension] [x] [y] [z]`
  - controlled live test: `/wa debug spawn test <entity_id> [dimension] [x] [y] [z]`
- implement spawn-time performance budgets from [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md):
  - `max_mutators_per_spawn`
  - `max_components_per_mutator`
  - deterministic overflow handling (truncate or reject by policy)
- persist entity metadata for provenance and debugging
- compile selector definitions into cached matchers
- enforce candidate-pool-first mutator evaluation (no full pool scans per spawn)
- implement safe spawn-hook coexistence rules so World Awakened mutates only surviving eligible spawn events and never reintroduces denied upstream spawns
- implement bounded recursion controls for mutator-driven entity spawning paths
- respect optional runtime-surface dependencies for mutator components and fail closed branch-only when compat-sensitive surfaces such as extra slot systems, custom combat hooks, boss-runtime metadata, or custom attributes are unavailable

Exit criteria:
- eligible spawns can receive mutators from matching pools
- configured caps and exclusions are respected
- spawn-time mutator/component count budgets are enforced deterministically
- budget overflow paths emit structured diagnostics and do not trigger unbounded rerolls
- `/wa mob inspect` shows source pool, active mutators, and stat deltas
- `/wa mob inspect` also shows resolved-vs-missing mutator definitions, applied component lists, mutation trace IDs, mutation depth/origin markers, active visual state (`glow_style` plus particle emitters) when present, and failed-closed mutator component reasons
- mutator rerolls remain bounded and rejected candidates are inspectable
- command-driven evaluate/force/spawn-test outputs expose candidate narrowing, rejection reasons, selected mutators, component composition, and budget outcomes
- spawn-time selector indexing ensures evaluation scales with candidate pools instead of total defined pools
- World Awakened coexists safely with upstream spawn denial/transformation hooks and does not retry or recreate denied spawns
- mutator-driven entity spawns are recursion-bounded and do not re-enter full mutation evaluation unless policy explicitly allows it
- missing entity capabilities/hooks/runtime surfaces fail closed with branch-level diagnostics and do not rewrite foreign entity state
- compat-sensitive mutator branches fail closed with structured diagnostics when optional runtime surfaces are unavailable, without mutating unrelated foreign state

### Phase 6 - Spawn Pressure Controls
- implement conservative spawn pressure scalars and category modifiers
- implement optional per-dimension pressure baselines for spawn pressure
- implement shared effective-difficulty scalar provider for global and optional challenge modifiers
- implement global difficulty modifier config and command surface
- implement optional challenge modifier scope/policy/bounds/cooldown handling (including optional vote flow)
- implement rule-engine runtime guardrails from [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md):
  - `maximum_rules_evaluated_per_event`
  - `maximum_actions_per_rule`
  - diagnostics-first enforcement policy
- implement command-driven verification surfaces for pressure/difficulty/challenge:
  - inspect: `/wa debug difficulty scalar [player]`
  - evaluate: `/wa debug pressure evaluate [dimension] [x] [y] [z] [player]`
  - replay: `/wa debug pressure last`, `/wa debug pressure replay <id>`
  - force/override: `/wa difficulty global set <value>`, `/wa difficulty global reset`, `/wa difficulty personal set <value>`, `/wa difficulty world set <value>`, `/wa difficulty vote yes|no`
  - controlled live test: policy-gated difficulty updates followed by real spawn/rule-path verification
- implement hard safety caps and loop guards
- support dimension and stage-conditioned pressure adjustments

Do not add in Phase 6:
- new progression systems or hidden pressure-tier progression
- stage unlock/progression changes driven by difficulty/challenge
- trigger eligibility changes driven by difficulty/challenge
- full spawn-engine replacement
- retroactive mutation or retroactive pressure application to already-loaded entities
- duplicate scalar-composition logic outside the shared scalar service

Recommended implementation order:
1. config parsing and validation for difficulty global/challenge sections
2. persistence model for global/challenge state
3. central shared scalar provider
4. debug scalar resolution output
5. spawn-pressure evaluator wired to shared scalar provider
6. command handlers for global/personal/world difficulty paths
7. vote flow
8. rule-budget enforcement
9. parity tests and controlled live-path verification

Exit criteria:
- pressure adjustments remain bounded by server config caps
- missing dimension baseline entries default to `1.0`
- dimension baseline composition order is deterministic and precedes global/challenge/integration scalar layers
- effective scalar composition is deterministic and consistently applied across World Awakened-owned numeric difficulty outputs
- out-of-bounds or unauthorized difficulty/challenge changes are rejected with diagnostics
- pressure and scalar debug commands expose base values, challenge/global layers, integration inputs, final resolved outputs, and policy gate/rejection details
- per-event rule and per-rule action budgets are enforced with deterministic outcomes and diagnostics
- no uncontrolled spawn loops under malformed data
- peaceful mode is respected and category restrictions are obeyed when exposed by the hook; otherwise modifiers fail closed

### Phase 7 - Loot Evolution
- implement `loot_profiles` loading and condition matching
- integrate profile actions into loot table modification hooks
- implement mutated mob bonus drop path and WA-owned reward payload application
- apply replace, remove, and inject semantics in the documented assembly order
- enforce additive composition rules for Apotheosis-sensitive targets when compat is active
- implement canonical loot-context builder with required Phase 7 fields (`loot_context_type`, `target_type`, `target_id`, `loot_table_id`, `entity_type`, `entity_is_mutated`, `mutation_tags`, `player`, `dimension`, stage context, invasion context, compat state, scalar input policy context)
- evaluate rewards only from explicit WA-owned reward-capable events (`entity_killed`, `invasion_completed`, and future explicitly documented WA reward events)
- require reward-capable systems to contribute reward intent markers only (no direct reward application bypass)
- implement one canonical reward resolver pipeline (`context -> gather contributors -> resolve -> apply once -> trace`)
- keep loot-profile activation condition-driven only (no direct per-entity/per-mutator/per-structure/per-invasion attachment model)
- keep reward resolution downstream-only (no stage unlock/trigger-eligibility/rule-identity mutation side effects)
- keep default behavior inject/additive unless explicit destructive policy is enabled
- keep Phase 7 reward outputs scalar-isolated from global/challenge difficulty modifiers
- enforce non-repeatable-by-default contributor/profile behavior unless explicitly marked repeatable
- implement command-driven verification surfaces for loot:
  - inspect: loot debug inspect output
  - evaluate (operator): `/wa loot evaluate <target_type> <target_id> [player] [dimension]`
  - force (operator): `/wa loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
  - evaluate (debug): `/wa debug loot evaluate <target_type> <target_id> [player] [dimension]`
  - force (debug): `/wa debug loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
  - controlled live test: profile-enabled real loot hook path on a bounded target context

Exit criteria:
- targeted chest tables receive profile-driven changes as configured
- replace/inject modes obey config restrictions
- operator loot evaluate/force commands provide concise human-readable summaries by default and keep raw detail behind `general.debug_logging`
- debug loot evaluate/force commands expose evaluated canonical context, source event, candidate/matched/rejected profiles with reasons, operation decisions, compat-safety decisions, and final applied reward outcomes
- unsafe loot modes against Apotheosis-sensitive targets are blocked, downgraded, or disabled with structured diagnostics
- broken loot profiles are isolated and logged without global failure
- repeated identical snapshots resolve identical reward decisions and assembled outcomes
- duplicate reward outcomes from same-event multi-contributor overlap are blocked unless the contributor/profile is explicitly repeatable

### Phase 8 - Invasion System (One Mode MVP)
- implement invasion scheduler and active invasion state tracking
- ship at least one robust trigger mode (`random_periodic` + `command_forced`)
- implement warning window, temporary pressure modifier, invasion context surfaces, and reward profile output
- keep invasions as pressure events only; no WA-owned wave spawning, spawn orchestration, spawn composition control, or WA-owned invasion entity spawning in Phase 8 v1
- implement command-driven verification surfaces for invasions:
  - inspect: invasion inspect output
  - evaluate: `/wa debug invasion evaluate <profile_id> [dimension] [x] [y] [z]`
  - controlled live test: `/wa invasion start <profile_id>` and `/wa invasion stop`

Exit criteria:
- `/wa invasion start <profile_id>` and `/wa invasion stop` operate reliably
- warning windows work when configured
- Pressure HUD snapshots carry the full duration of the current phase alongside remaining times. Warning progress uses the original warning duration even on refresh or late arrival. The active timer starts full when the warning ends. Theme corner cuts apply to both backing and artwork.
- pressure modifier applies and removes cleanly
- invasion-gated mutation pools activate only during invasion context
- `invasion_active` profile-specific matching and `invasion_tag` matching work in v1
- invasion context is available to reward and debug systems
- no WA-owned wave spawning, spawn orchestration, spawn composition control, or WA-owned invasion entity spawning is implemented in Phase 8 v1

### Phase 9 - Compatibility Framework and Apotheosis
- implement generic integration activation pipeline (`mod loaded` + config + profile)
- implement integration profiles and compatibility registry reporting
- implement Apotheosis world tier provider (conditions, triggers, scalar inputs)
- implement Apotheosis loot compatibility detection for sensitive targets and enforce compose-not-override behavior
- integration tier influence domains for invasion-adjacent behavior are limited to:
  - mutation pressure
  - mutation pool eligibility/scalar gates
  - reward scaling
- compatibility logic must not assume WA-owned invasion waves, invasion spawn composition engines, or invasion unit orchestration
- support ascension offer triggers from compatible external tier providers where configured
- support mapping modes (`independent`, `derived_stage`, `scalar`, `hybrid`)
- keep dedicated boss/mob mod compat additive; do not move generic entity-based support behind compat modules
- implement command-driven verification surfaces for compat and external scalar providers:
  - inspect: `/wa compat list`, `/wa apotheosis tier inspect`
  - evaluate: `/wa debug compat evaluate <integration_id> [player] [entity] [dimension]`
  - force/override: provider selection through `/wa debug scalar provider <provider_key> [player] [entity] [dimension]` with policy-bounded context overrides only
  - controlled live test: run compat-gated rule/loot/invasion paths with inspect/debug provenance

Exit criteria:
- no hard dependency crash when Apotheosis is missing
- Apotheosis-specific objects are safely skipped or evaluate false when inactive
- Apotheosis-managed tier-gated loot behavior is preserved on sensitive targets while World Awakened additive rewards still apply
- external tier integrations can feed rule and ascension eligibility safely when enabled
- external tier integrations influence invasion-adjacent behavior only through mutation pressure, mutation pool eligibility/scalar gates, and reward scaling outputs
- compat/scalar debug commands expose loaded-mod/config/profile/provider gates and explain fail-closed results
- `/wa compat list` and `/wa apotheosis tier inspect` are functional

### Phase 10 - Playable Defaults and Native Editor Foundation
- play-test and tune the bundled Standard profile in real singleplayer and multiplayer worlds
- add Relaxed and Challenging presets through the same datapack/runtime engine
- implement `/wa config` with permission-gated, revisioned server snapshots and apply results **(implemented for the initial settings slice)**
- persist world-specific operator overrides and compile bundled-profile changes through the normal validation pipeline **(implemented)**
- expose Standard profile status, intensity, switchable pre-history progression mode, mutation, invasion, and ascension controls first **(implemented)**
- add a cached server-derived registry catalogue, beginning with living entity types
- grow into visual mutation editing and `WHEN -> IF -> THEN` rule editing only after the basic flow is proven

Exit criteria:
- a new installation provides a balanced difficulty experience without an external datapack
- custom datapack additive and exact-path override behavior is documented and tested
- invalid or stale editor changes cannot affect runtime state
- ordinary users never need raw registry IDs or internal scope terminology for supported editor workflows
- server authority, compiled hot paths, deterministic conflict resolution, and existing budgets remain intact

### Phase 11 - Hardening, Examples, and Release Prep
- complete validation rule coverage and improve error quality
- add reference example datapack set for all major object types
- complete docs pass across spec/readme/authoring/agents
- perform performance sanity checks for reload and spawn-path logic
- validate large-pack hot-path behavior against performance contracts (thousands of authored objects)
- harden native-editor revision conflicts, permission failures, apply safety, and diagnostics
- run regression verification that Phase 7 reward boundaries still hold after editor apply/reload (downstream event-only reward triggers, canonical single resolver, no progression mutation side effects)
- run regression verification that Phase 8 invasion behavior remains pressure-event-only after editor apply/reload (no WA-owned wave spawning assumptions)
- run regression verification that Phase 9 compat influence boundaries remain intact after editor apply/reload (invasion-adjacent influence limited to mutation pressure, mutation pool eligibility/scalar gates, and reward scaling)
- implement minimum performance-debug command surfaces:
  - `/wa debug perf`
  - `/wa debug rules`
  - `/wa debug mutators`
- verify save compatibility behavior across datapack changes and schema-version handling

Exit criteria:
- validation output is actionable for pack authors
- example datapack loads cleanly and demonstrates end-to-end flow
- docs are synchronized and reflect implemented behavior
- performance-debug outputs expose bucket sizes, evaluation counts, and mutation budget telemetry
- migration and downgrade behavior degrade safely without corrupting saves
- native-editor permission/revision/apply failure modes are explicit, safe, and operator-inspectable
- hardening verification confirms no regressions of Phase 7-9 gameplay guardrails when content is edited in game

### Cross-Phase Quality Gates
- each phase ends with successful compile/build and server startup smoke test
- each runtime-heavy phase (especially Phases 5 through 9) includes inspect and evaluate command paths and, where safe, force and controlled live-test paths
- each phase adds or updates automated coverage in at least one relevant test category when behavior changes
- each phase updates docs for any schema/behavior change
- debug-enabled evaluation paths should expose a stable per-pass trace ID for correlation across logs and command output
- later phases may add supporting scaffolding early, but a phase is not complete unless all earlier phase exit criteria still pass
- no phase may introduce unbounded loops or unsafe fallback behavior
- no hot-path phase may rely on raw JSON parsing at runtime

---

## 22. MVP Boundaries

Must-have:
- configurable stages with configurable names
- trigger-based stage unlocks
- ascension choice system with player-scoped permanent exclusive rewards
- mutator system
- loot evolution
- one invasion type
- generic modded boss/mob targeting through entity IDs, tags, and boss classification maps
- deterministic rule/conflict resolution and bounded spawn-time evaluation
- global difficulty modifier baseline control for World Awakened-owned numeric difficulty outputs
- optional challenge modifier system with bounded scope/policy controls
- datapack schema version handling with graceful validation failure
- compatibility toggles
- Apotheosis tier as conditions and scalar input
- Apotheosis loot compatibility that preserves Apotheosis-owned tier-gated behavior while allowing additive World Awakened loot extensions
- optional world-context conditions as datapack rule inputs (non-core progression drivers)
- debug commands
- datapack-driven rules
- playable bundled defaults using the same canonical datapack/data contract as custom content
- a focused native, server-authoritative configuration interface

Deferred work is non-normative and tracked in [FUTURE_IDEAS.md](FUTURE_IDEAS.md):
- full hybrid conflict resolver
- exhaustive GUI coverage for every advanced datapack-only option
- large integration catalog
- custom boss bar visuals
- retroactive mutation of pre-existing entities
- advanced custom AI pathing editor

---

## 23. Recommended Package Layout

Use base package `net.sprocketgames.worldawakened`:

- `WorldAwakenedMod` (entrypoint)
- `api`
- `ascension`
- `config`
- `progression`
- `rules`
- `mutator`
- `spawning`
- `loot`
- `invasion`
- `compat`
- `compat.apotheosis`
- `data`
- `network`
- `command`
- `debug`
- `util`

---

## 24. Final Design Rule

Hard line:
- Datapacks choose **what applies**.
- Java code defines **how it behaves**.

Therefore:
- stage names configurable: yes
- stage IDs configurable: yes
- rule content configurable: yes
- mutation and ascension definition content configurable: yes
- external example/default presets distributed as datapack compositions: yes
- ascension player choice permanent and exclusive: yes
- arbitrary new behavior type implementation purely in datapack: no

This boundary keeps the framework extensible without becoming unstable.

---

## 25. Historical Completion Notes (Non-Normative)

Current status:
- Phase 0 is complete.
- Phase 1 is complete.
- Phase 2 is complete.
- Phase 3 is complete.

Phase 0 completion confirmation:
- docs in this file are treated as implementation contract
- README links this spec (done)
- AGENTS guidance points contributors to this spec (done)
- configuration and package targets align with `gradle.properties` (done)

Phase 1 completion confirmation:
- stage registry/cache and alias-based ID resolution are implemented
- world `SavedData` progression state persistence is implemented
- per-player progression scaffold `SavedData` is implemented
- stage API unlock/lock/query/group-resolution and effective-context methods are implemented
- `/wa stage list`, `/wa stage unlock`, and `/wa stage lock` are functional end-to-end

Phase 2 completion confirmation:
- trigger adapters are implemented for dimension entry, advancement completion, entity kills, boss kills, and manual debug fire paths
- trigger evaluation runs from immutable stage/cooldown/one-shot snapshots within a pass
- trigger scope-aware cooldown and one-shot state persistence is implemented for world and player contexts
- trigger actions for stage unlock/lock, named trigger event emission, and counter updates are wired
- `/wa trigger fire <id>` executes manual debug triggers end-to-end

Phase 3 completion confirmation:
- generic rule compilation and evaluation are implemented with execution scopes `world`, `player`, `entity`, and `spawn_event`
- deterministic evaluation ordering is implemented (`enabled/scope+conditions -> priority -> cooldown -> consumed -> chance`)
- optional world-context condition evaluation is implemented for `world_day_gte` and `player_distance_from_spawn`, with fail-closed behavior when context is unavailable
- runtime rule cooldown and consumed markers persist in world/player progression `SavedData`
- single-pass stage propagation is enforced by evaluating rules from pre-action stage snapshots captured at event-pass start
- `/wa dump active_rules` reports current eligibility, rejection reason, cooldown remaining, and consumed state
- debug-enabled rule passes emit stable per-pass trace identifiers
- completed Phase 1-3 contracts were audited to ensure mutation/reward references remain authored-ID driven and are not coupled to hardcoded preset behavior identities

- Native Ascension editor capacity: an offer may present up to five choices; each compact world-authored choice may contain one to twelve live effects.

## Mutation stage overrides

Resolve the last matching authored stage override against the attributed player or server's unlocked stage snapshot at application. Compile numeric alternatives during reload. Persist resolved parameters and permanent modifiers or combat state with the original mutation identity. Existing spawn eligibility, rarity, power, Field Notes and previously applied mobs remain unchanged. See [component details](COMPONENT_REFERENCE.md#mutation-scaling-and-penetration) and [stacking](COMPOSITION_AND_STACKING.md#mob-attribute-stacking).

## 0.3.6 encounter runtime

The optional invasion profile `encounter` object compiles a bounded plan at reload. Scheduler selection uses existing eligibility and cooldown checks. Encounter instances own participating players, tagged enemies, wave state and a shared spawn budget. A terminal result grants rewards only to present participants and closes the instance once. Persistent profile cooldowns and one-time audience keys prevent a restart reroll. Unfinished encounters end at restart and orphaned tagged enemies are rejected on load. Pressure-only definitions still use the earlier pressure scheduler when no encounter object is present.

## Reactive move runtime

Reactive moves use server deadlines and bounded local geometry checks. Flaring ground traversal advances in quarter-block steps and rejects support outside one block of the fixed origin's height. The expanding edge uses the same trace for particles and player damage and keeps a per-pulse hit set. Clients receive the valid edge positions and render short-lived flames there. The server plays a lower-pitched Blaze shoot cue when the warning appears, then plays the vanilla Blaze shoot sound at the edge on release and at five-tick intervals while it advances. Nearby same-kind sources within 32 blocks share a start pause. Barbed uses barbed_volley with a server-owned orbit phase, fixed aim-lock phase and three straight swept-collision spike paths. All spikes share one per-victim hit ledger. A bone block break cue starts the warning. Tracking clients receive up to three absolute positions and directions per tick and render short-lived pointed dripstone displays. Teleport, unload and death cancel the attack. The old guard component, guard deadline and retaliation suppression are removed. Replicas are fresh mobs and carry a persisted replica marker before finalization. They enter the normal spawn mutation pipeline once, and replication-containing authored mutations are excluded before candidate selection. Replica loot and XP are suppressed independently of loot feature switches. A split plays the Evoker prepare-summon cue once when it successfully creates at least one copy.

Pending attacks are ephemeral and are abandoned when their source disappears or loses its valid combat target. The saved effect settings remain on the entity. Geometry uses world collider coordinates. Compatibility with moving ship coordinate transforms has not been established.

## Mutation outline cycle

Glow state stores owned source entries keyed by authored mutation ID and component index. Generated rarity appearance uses a separate appearance source. Source sorting is stable, distinct colours cycle, and individual sources can be removed or suppressed without clearing unrelated styles. Client rendering filters wall permissions before deduplication, applies brightness and pulse per endpoint, and smoothly blends using dimension world time. Tracking sends the complete source list and server timing settings. Entity leave and world disconnect clear client entries. The retired scalar save field has no rendering authority. Current resolved component snapshots may restore a missing owned collection.

## Successful on-hit visual feedback

On-hit components persist a compiled optional success-burst emitter with their effect state. The combat path rolls chance, resolves the registered effect and calls the normal effect application API. Only a true result may emit the burst. A weak per-victim server map holds a shared cosmetic cooldown, with no per-tick work or saved player mutation. Emit at the victim body centre through normal server particle tracking. Explicit on-hit Slowness takes precedence over frost_package's separate Slowness application. Other elemental package behaviour stays independent.

## Charged strike visual

At the end of its warning, Charged sends a short lightning visual to players within 64 blocks. The client renders Minecraft's bolt geometry for six ticks without invoking vanilla lightning tick behaviour. The server keeps the existing configured damage and collider checks. The warning starts with a quiet, higher-pitched lightning impact sound at the marked site. The client plays vanilla thunder and impact sounds at release. Both cues use the Weather volume setting. Server damage remains separate from the visual and audio effects.
