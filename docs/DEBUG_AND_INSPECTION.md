# World Awakened Debug and Inspection Contract

Canonical contract for runtime inspection surfaces, debug command minimums, trace payloads, and provenance visibility.

- Document status: Active shared-contract reference
- Last updated: 2026-12-15
- Scope: Runtime debug, inspect output, and trace observability contracts

---

## 0. Governance and Maintenance

This file is part of the shared framework reference set.

Related contracts:
- [SPECIFICATION.md](SPECIFICATION.md)
- [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- [SCOPE_MATRIX.md](SCOPE_MATRIX.md)
- [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)
- [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md)
- [README.md](../README.md)
- [AGENTS.md](../AGENTS.md)

Update rule:
- Update this file in the same change whenever debug commands, trace payload fields, provenance exposure, or inspection surfaces change.
- Keep this file aligned with runtime command implementation and validation/error-code taxonomy.
- Treat command output layering as part of the inspection contract. If a command's default, operator, or debug presentation changes, update this file in the same change.

---

## 1. Purpose

This document locks minimum runtime observability requirements so subsystem behavior remains inspectable and deterministic.

Hard goals:
- operators can answer why something matched, failed, or executed
- pack makers can map behavior to authored IDs
- debug output can be correlated across subsystems using stable trace IDs

Hard rule:
- no major mechanic may ship without at least one command or debug surface that exposes match/rejection state.

---

## 2. Required Inspection Surfaces by Subsystem

| Subsystem | Required surface | Minimum identity fields | Minimum outcome fields | Status |
| --- | --- | --- | --- | --- |
| Stages/progression | `/wa stage list`, `/wa stage inspect` | stage ID, scope key | unlocked/locked, source, aliases resolution | `implemented`/`planned` |
| Trigger engine | `/wa trigger fire`, trigger inspect output | trigger ID, trigger type, scope | matched/rejected, cooldown, one-shot, rejection reason | `implemented` |
| Rule engine | `/wa dump active_rules` | rule ID, scope, priority | eligible/rejected, cooldown, consumed, reason category | `implemented` |
| Ascension | `/wa ascension inspect` | player UUID, offer ID, reward IDs, source key, active owned carriers | pending/resolved state, forfeits, suppression state, grant/reconcile outcome | `implemented` |
| Mutators | `/wa mob inspect` | entity UUID, current/maximum/absorption health, mutator ID, pool ID, stage context, trace ID, mutation depth/origin marker, resolved total power and rarity | applied/rejected components, budget/conflict outcomes | `implemented` |
| Mutation pools | pool inspect output | pool ID, candidate IDs | candidate eligibility, selection path, reroll count | `planned` |
| Loot profiles | `/wa loot evaluate`, `/wa loot force_profile`, `/wa debug loot evaluate`, `/wa debug loot force_profile` | profile ID, loot target, trace ID | matched/rejected, compat safety outcome, applied operations, final outcome | `implemented` |
| Invasions | `/wa invasion inspect`, `/wa debug invasion evaluate` | profile ID, invasion instance ID | scheduler state, active-event state, pressure modifier, duration/cooldown outcomes | `implemented` |
| Compat/integrations | `/wa compat list`, `/wa apotheosis tier inspect`, `/wa debug compat evaluate`, `/wa debug scalar provider` | integration ID/mod ID/provider key | active/inactive reason, gate path, fallback path, scalar contribution/fail-closed detail | `implemented` |
| Native configuration | `/wa config` | server revision, operator identity, active Standard/custom-only state, progression summary | permission, validation, stale-revision, candidate compile, apply outcome | `implemented` |

Note:
- command naming may evolve, but equivalent functionality and payload fields are required.

---

## 3. Minimum Debug Command Contract

The command tree must provide at least:
- reload and validation summary
- stage state inspection
- trigger test path
- rule eligibility/rejection inspection
- ascension offer/reward inspection
- mutator provenance inspection (when mutators are active)
- invasion profile/runtime inspection (when invasions are active)
- integration activation inspection
- linked web-session state inspection (when Phase 10 live mode is active)

Current baseline command surface:
- `/wa reload validate`
- `/wa stage list`
- `/wa stage list player <player>`
- `/wa stage list global`
- `/wa trigger fire <id>`
- `/wa trigger fire <id> player <player> [dimension <dimension_id>]`
- `/wa trigger fire <id> global [dimension <dimension_id>]`
- `/wa dump active_rules`
- `/wa dump active_rules player <player> [dimension <dimension_id>]`
- `/wa dump active_rules global [dimension <dimension_id>]`
- `/wa ascension inspect <player>`
- `/wa ascension choose <player> <instance_id> <reward_id>`
- `/wa ascension active <player> <reward_id>`
- `/wa ascension suppress reward <player> <reward_id>`
- `/wa ascension unsuppress reward <player> <reward_id>`
- `/wa ascension suppress component <player> <reward_id> <component_key>`
- `/wa ascension unsuppress component <player> <reward_id> <component_key>`
- `/wa ascension reconcile <player>`
- `/wa ascension reopen <player> <instance_id>`
- `/wa ascension clear <player> <instance_id>`
- `/wa debug reset global <stages|triggers|rules|all>`
- `/wa debug reset player <player> <stages|triggers|rules|ascension|all>`
- `/wa debug clear global <stage|trigger|rule> <id>`
- `/wa debug clear player <player> <stage|trigger|rule> <id>`
- `/wa debug clear player <player> ascension_instance <instance_id>`
- `/wa mob inspect`
- `/wa mob inspect <entity>`
- `/wa debug mutators summary`
- `/wa debug mutators evaluate <entity_id> [dimension] [x] [y] [z]`
- `/wa debug mutators force_pool <entity_id> <pool_id> [dimension] [x] [y] [z]`
- `/wa debug mutators force_mutator <entity_id> <mutator_id> [dimension] [x] [y] [z]`
- `/wa debug spawn test <entity_id> [dimension] [x] [y] [z]`
- `/wa loot evaluate <target_type> <target_id> [player] [dimension]`
- `/wa loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
- `/wa debug loot evaluate <target_type> <target_id> [player] [dimension]`
- `/wa debug loot force_profile <profile_id> <target_type> <target_id> [player] [dimension]`
- `/wa invasion start <profile_id>`
- `/wa invasion stop`
- `/wa invasion inspect active`
- `/wa invasion inspect profile <profile_id>`
- `/wa debug invasion evaluate <profile_id> [dimension] [x] [y] [z]`
- `/wa debug pressure last`
- `/wa debug pressure replay <id>`
- `/wa debug pressure evaluate [dimension] [x] [y] [z] [player]`
- `/wa debug difficulty scalar [player]`
- `/wa difficulty global get|set|reset`
- `/wa difficulty personal get|set`
- `/wa difficulty world get|set`
- `/wa difficulty vote yes|no`
- `/wa compat list`
- `/wa apotheosis tier inspect`
- `/wa debug compat evaluate <integration_id> [player] [entity] [dimension]`
- `/wa debug scalar provider <provider_key> [player] [entity] [dimension]`

Notes:
- `global` means the shared save-wide progression bucket, not a second Minecraft world.
- `dimension <dimension_id>` overrides only the world-context evaluation dimension for the command pass; it does not change the targeted player/global persistence bucket.
- mutator/spawn debug output must surface the spawn origin plus the resolved progression attribution used for stage gating
- mutator/spawn debug output must surface chance gates explicitly:
  - `selected_pool`
  - `chance_result` (`mutation_chance`, rolled value or `<skipped>/<bypassed>`, `passed=<bool>`)
  - `final_outcome=chance_failed` when pool selection succeeded but mutation chance failed
- pressure replay contract:
  - `pressure last` reads the newest captured spawn-pressure snapshot from the runtime ring buffer
  - `pressure replay <id>` resolves one captured snapshot by ID from that same buffer
  - both commands must show captured runtime inputs plus replay scalar output from the same live scalar-service path
  - replay paths fail closed with diagnostics when required runtime context is missing
- command chance behavior contract:
  - `evaluate` respects authored `mutation_chance`
  - `force_pool` bypasses pool chance
  - `force_mutator` bypasses pool chance
  - `spawn test` respects authored `mutation_chance` by default
  - `spawn test` performs normal vanilla command-spawn finalization before applying World Awakened mutation components, so ordinary equipment and initialization (for example skeleton and stray bows) remain present unless an authored component replaces them
- player-executed `/wa mob inspect` with no explicit target should inspect the mob under the player's crosshair; non-player sources must use `/wa mob inspect <entity>`
- `/wa mob inspect` classifies persisted generated selections separately from authored mutators: generated-effect IDs and their resolved component snapshots appear under `generated_effects` / `generated_resolved_components`; only unresolved curated mutator IDs appear under `missing_mutators`. Generated results also report their persisted total power and resolved rarity, so an operator can identify the exact completed combination without re-resolving current datapack definitions.
- ascension runtime `instance_id` values are generated as short opaque command-safe IDs such as `wao_ab12cd34`; `offer_id` and `source_key` remain the inspect/debug provenance fields
- ascension suppression `component_key` values use canonical `index|namespace:component_type` form (for example `0|worldawakened:movement_speed_bonus`); index-only shorthand (for example `0`) is accepted
- inspect output must surface active owned carriers separately from chosen rewards so operators can see both the stable owned key and the carrier type ID
- client-visual carriers such as `worldawakened:night_vision_passive` belong in inspect/debug output the same way as server-owned carriers; only the execution layer differs, including whether the carrier is feeding a lightmap-backed client render path
- operator-facing ascension command output should expose clickable copy and suggest-command actions for runtime IDs and common next actions where the client supports chat click events
- operator-facing difficulty vote and pressure replay outputs may expose clickable suggest/copy actions for common next steps (for example vote yes/no or replay ID copy/prefill)
- operator command arguments that target loaded authored objects or pending runtime instances should provide Brigadier suggestions from the current loaded runtime state
- the `/wa debug` tree is registered only when `general.enable_debug_commands = true`
- Apotheosis inspect/debug surfaces should expose compiled `derived_stage` hook details when present so operators can see the effective threshold-to-stage mapping without opening the datapack by hand

Operators can use `/wa debug perf` for timing summaries, rule candidate bucket sizes, evaluation totals, applied mutations and components, and budget limits hit. Use `/wa debug perf reset` to begin a new sample. The debug command gate and operator permissions apply to both. See [performance budgets](PERFORMANCE_BUDGETS.md#7-debug-performance-tools).

The invasion start command bypasses the periodic chance roll and cooldown for testing. It still checks progression, time, dimension, minimum players, active state and feature gates. Inspect can show a running warning while gameplay evaluation correctly sees no pressure.

Related commands
- `/wa debug rules`
- `/wa loot inspect <target>`
- `/wa config`

`/wa config` is player-only and opens the native profile dashboard for an authorised operator or integrated-server owner. The server snapshot includes independent settings/profile revisions, real runtime values, profile definition counts, configured bounds, active profile/progression summaries, actual mutation pools and mutators, compatibility metadata, running dimensions, and server-derived living entity types. The pool editor exposes initial probability, conditional additional probability, maximum mutations, ordinary weights, and either any-compatible or weighted curated combinations. Its preview is theoretical and does not inspect or mutate the world. Global Settings Apply repeats permission and revision checks; pool Apply additionally decodes the canonical codec shape, validates registry/references/bounds/combination compatibility, stores one world override, and republishes the snapshot atomically. Cancel sends no draft, and Revert removes only the selected pool override. Obsolete saved pool shapes are discarded with an actionable warning while datapack definitions remain active.

Editor text is width-bounded. Overflowing button, slider, breadcrumb, summary, provenance, and result labels use a clipped pause-scroll-pause loop rather than escaping their control or panel; text that already fits does not animate.

The pool editor reserves a separate apply-result line above its panels. Pool/mutator viewports are derived from screen dimensions, expose scrollbars only when their entries overflow, and preserve offsets across local draft rebuilds. Probability fields use percentages; scalar runtime settings retain multiplier notation.
- `/wa debug trace <trace_id>`

Performance-debug payload minimums:
- scope bucket sizes
- per-event rule evaluation counts
- spawn mutator/component counts
- rule timing summaries

Operator/debug split:
- operator-level commands are gameplay-facing control and recovery paths (`stage unlock|lock`, `trigger fire`, `ascension grant_offer|choose|revoke|reopen|clear`, `invasion start|stop|inspect`)
- debug-level commands are explicit persistence-bucket tools and must not imply hidden rollback of unrelated state
- debug reset/clear commands must report exactly what bucket or identity was removed
- operator inspection/mutation commands must allow explicit `player` and `global` targeting rather than relying on ambiguous fallback
- manual trigger fire and rule-dump inspection must expose optional dimension override control when world-context conditions are relevant
- all future `/wa` commands must fit one of these presentation layers: player-facing notification, operator command feedback, or inspect/debug output
- player-facing notifications should be short, readable, and display-name-first; they should not expose raw authored/runtime IDs, copy buttons, or provenance fields unless the surface is explicitly inspect/debug oriented
- non-debug operator outputs should stay concise and human-readable by default
- inspect/debug outputs are the dense layer and should carry raw IDs, source keys, reason codes, provenance, and other diagnostics needed for recovery or diagnosis
- `/wa loot evaluate|force_profile` is an operator-layer concise summary surface; `/wa debug loot evaluate|force_profile` remains the dense inspect/debug payload surface
- concise operator commands may append extra raw detail only when `general.debug_logging = true`
- when `general.debug_logging = true`, keep the concise operator line and add the raw-detail line or suffix after it; do not replace the operator layer with dense-only output
- new command surfaces must not duplicate player-facing action prompts inside normal gameplay notifications when the same action is already present in the intended player-facing UX
- when `general.enable_debug_commands = false`, the debug tree must not be available

Readability and autocomplete guardrails for future stages:
- operator (`/wa` non-debug) outputs must default to one concise human-readable summary line; dense key/value details belong behind `general.debug_logging`
- debug outputs may be dense, but should group context/result lines clearly and avoid dumping long ungrouped payloads in a single line
- debug commands that consume dynamic runtime IDs (for example replay, instance, trace, snapshot IDs) should provide Brigadier suggestions from current runtime state wherever practical
- rejection messages should present a human-readable reason first and keep raw code/detail as optional debug detail
- command implementations should reuse shared output helper methods for operator/debug layering instead of ad-hoc per-command formatting
- shared formatting uses aqua operator summaries, gold bold inspect/debug headers, aqua field or section labels, and muted detail values so dense output remains scannable without hiding copyable raw IDs
- player/operator-facing failures should be emitted through human-readable rejection mapping helpers; raw code/detail belongs to verbose/debug lines
- clickable copy/suggest/run affordances should be added where they improve operator/debug flow, while normal player-facing notifications remain plain and minimal

---

## 3A. Phase 5+ Evaluate/Force Output Contract

All Phase 5+ debug verification commands must emit a shared minimum payload contract.

Applies to command modes:
- `inspect`
- `evaluate`
- `force`
- `live_test`

Required common output fields:
- trace ID
- command mode (`inspect`, `evaluate`, `force`, `live_test`)
- target context summary
- active stage context
- relevant external scalars
- config gates
- integration gates
- candidate objects
- rejected objects and rejection reasons
- selected/final objects
- whether randomness or scheduling was bypassed
- whether the run was dry-run or live
- final outcome summary

Required subsystem-specific output:

Mutators/spawn:
- spawn origin and progression attribution summary
- selector narrowing summary
- candidate pools
- rejected pools
- candidate mutators
- rejected mutators
- selected components
- composition results
- budget results

Pressure/difficulty:
- base values
- dimension baseline
- global difficulty modifier
- challenge modifier
- integration scalar inputs
- final effective scalar
- policy rejection reasons
- resolved challenge scope
- policy gates consulted
- unclamped and clamped values when clamping applies
- clamp reason when clamping applies
- target dimension/position/player context used
- peaceful/category gate outcomes
- whether category-restriction data was available or fail-closed
- cooldown/usage/vote state when applicable

Loot:
- source reward-capable event ID/type
- evaluated canonical loot context (`loot_context_type`, `target_type`, `target_id`, `loot_table_id`, `entity_type`, `entity_is_mutated`, `mutation_tags`, `player`, `dimension`, stage context, invasion context, compat state, scalar input policy context)
- gathered reward contributors (subsystem source + contributor/profile identity)
- candidate profiles
- matched profile(s)
- rejected profile(s) with first terminal rejection reason
- duplicate-prevention/repeatability decisions (including blocked non-repeatable contributors)
- `replace`/`inject`/`remove`/`add_bonus_pool` decisions
- compat safety restrictions
- fallback action taken
- applied WA-owned reward outcomes (bonus drops/xp/reward tables/payload summaries)
- explicit `applied_once=true/false` result marker for the canonical resolver pass
- final assembled loot outcome summary

Invasions:
- scheduler eligibility
- cooldown checks
- selected profile
- warning state and remaining duration
- active invasion tags
- active pressure modifier
- invasion-gated mutation pool eligibility and rejection reasons
- mutation pools newly eligible ("unlocked due to invasion context") in the evaluated snapshot

Compat/integrations:
- mod loaded state
- config enabled state
- profile enabled state
- provider available/unavailable
- compat branch active/inactive reason
- fail-closed reason when applicable

Command-path behavior rules:
- `evaluate` is dry-run by default and does not mutate gameplay state
- `force` may bypass randomness or scheduling uncertainty but must still enforce composition, ownership, compatibility safety, and policy gates
- `live_test` must stay bounded and explicit; it must not become an uncontrolled world-modification path
- when command-path and live-path outcomes diverge, both outputs should include enough candidate/rejection detail to isolate pipeline mismatch regressions
- debug/evaluate/inspect paths must use the same compiled runtime structures and scalar resolver used by live execution
- debug/evaluate/inspect paths must not use alternate math or debug-only fallback resolvers for pressure/difficulty/challenge
- loot/reward evaluate/force surfaces must preserve deterministic profile ordering and deterministic decision outcomes for identical snapshots

---

## 4. Canonical Evaluation-Trace Payload Shape

Every evaluation pass must produce a structured trace payload (log or command surface).

Canonical top-level shape:

```json
{
  "trace_id": "WA-20260312-7f8a",
  "event_type": "entity_spawn",
  "scope": "spawn_event",
  "subsystem": "rules",
  "phase": "rule_evaluation",
  "object_type": "rules",
  "object_id": "my_pack:night_pressure_stage2",
  "outcome": "rejected",
  "reason_code": "WA_RULE_COOLDOWN_ACTIVE",
  "reason_category": "cooldown_active",
  "snapshot": {
    "stage_ids": ["my_pack:baseline", "my_pack:nether_opened"],
    "dimension": "minecraft:overworld"
  }
}
```

Required fields:
- `trace_id`
- `event_type`
- `scope`
- `subsystem`
- `phase`
- `object_type`
- `object_id`
- `outcome`
- `reason_code` (or explicit `null` when not applicable)
- `reason_category` (or explicit `none`)

Optional but recommended:
- `conditions_evaluated[]`
- `actions_evaluated[]`
- `resolved_components[]`
- `dropped_components[]`
- `state_changes[]`

---

## 5. Match/Fail Explanation Contract

For each evaluated object, debug output must expose:
- whether the object was considered
- whether it matched or failed
- the first terminal rejection reason
- any non-terminal warnings
- final action/result summary

Required rejection categories:
- feature disabled
- config gate failed
- integration inactive
- scope mismatch
- selector mismatch
- condition failed
- cooldown active
- one-shot consumed
- chance failed
- conflict-set rejected
- policy block
- duplicate policy rejected
- budget exceeded
- no-op result
- invalid reference
- unsupported reward event
- duplicate contributor blocked
- safe-zone/cap restriction
- upstream spawn cancelled
- upstream spawn transformed
- spawn context invalidated
- spawn re-entry blocked by coexistence policy

Reason categories must map to canonical code families in [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md).

## 5A. Ownership-Safe Reconcile and Degraded-State Reasons

Player / reward reconciliation surfaces should be able to explain these outcomes where relevant:
- foreign modifier preserved
- WA-owned modifier refreshed
- WA-owned modifier missing and reapplied
- third-party modifier untouched
- WA-owned carrier refreshed
- WA-owned carrier missing and rebuilt
- reward component failed closed due to missing carrier type
- gameplay carrier unavailable
- visual carrier unavailable
- external attribute missing
- external effect channel missing
- reward component skipped due to unavailable runtime surface
- foreign visual/effect surface preserved

Mutator / entity application surfaces should be able to explain these outcomes where relevant:
- applied live combat component IDs (`on_hit_effect`, `life_steal`, `death_explosion`) remain visible in mutation provenance; event execution uses the exact bounded state resolved at spawn
- the visible generated mob name is composed from resolved mutator display names, while an authored/vanilla pre-existing custom name is preserved; inspect provenance remains the authoritative source for raw mutator IDs
- `/wa mob inspect` reports a readable core-stat summary, current/max/absorption health, non-empty equipment slots, active effects, and resolved persistent combat state: each on-hit effect's duration/amplifier/chance, the combined lifesteal ratio, and death-explosion power/triggered state; the detailed attribute base/current/delta block remains available below the summary
- required entity capability missing
- required hook unavailable
- component skipped due to incompatible entity runtime surface
- branch disabled due to removed definition
- runtime instance references missing definition

Mutator / reward compatibility surfaces should be able to explain these outcomes where relevant:
- optional runtime surface unavailable
- extra equipment slot surface unavailable
- custom combat hook unavailable
- custom attribute surface unavailable
- boss-runtime surface unavailable
- client visual channel unavailable
- compat-sensitive branch skipped
- foreign state preserved by ownership policy

--- 

## 6. Trace ID Propagation Rules

Trace ID lifecycle:
1. generated at pass entry
2. attached to trigger evaluation
3. attached to rule evaluation
4. attached to action execution records
5. attached to downstream subsystem hooks (mutator/loot/invasion/ascension)
6. emitted in command/log output until pass completion

Hard rules:
- one pass has one stable root trace ID
- sub-steps may append deterministic suffixes (`.t1`, `.r3`, `.a2`) but must keep the root ID
- trace IDs must not be reused across independent passes

---

## 7. Provenance Visibility Requirements

### 7.1 Mutator Provenance

When an entity is mutated, inspect output must show:
- entity ID and UUID
- selected pool ID
- selected mutator ID
- resolved component list in final order
- failed-closed component entries with component-local reasons when some selected components could not apply safely
- resolved stage context used for mutation selection
- mutation trace ID that produced the current mutation state
- mutation depth or explicit WA-origin marker
- rejected candidates with reason
- budget/conflict/duplicate outcomes

When an eligible spawn is not mutated due to coexistence policy or chance gating, inspect/debug output should still show:
- upstream-cancel skip reason when present
- external-transform detection marker when present
- spawn-context invalidation reason when present
- re-entry-blocked reason when present
- chance-failed reason when selected pool mutation chance does not pass

### 7.2 Rule Provenance

For rule execution:
- rule ID
- scope key
- condition outcomes per node
- action outcomes per node
- state writes (cooldown, consumed, stage, scalar)

### 7.3 Ascension Provenance

Owned modifier inspection includes registered Ascension attributes. Check the exact modifier ID, raw amount and operation when comparing against external scripts. A registered attribute missing from a player reports a missing surface.

A player screen revision is temporary and scoped to its connection. The server acknowledges the matching attempt after selection validation. When data changes during a choice, reopen with `/wa ascension open`. Inspect persistent state by runtime instance as usual. Theme and missing texture warnings appear in the client log. [Preview](ASCENSION_THEMES.md) never creates a runtime instance.

For ascension events:
- offer template ID
- runtime offer instance key
- candidate rewards
- selected reward
- forfeited rewards
- reconciliation status on login/respawn
- personal advancement catch-up provenance: authored one-shot trigger ID, completed advancement ID, and whether the trigger was already consumed
- active WA-owned runtime carrier IDs and stable keys when those carriers are part of the reconciled reward set
- saved reward ownership state
- live-applied WA-owned modifier/effect state
- suppression state (`active`, `suppressed`, `partially_suppressed`, `suppressed_group`)
- suppression rejection state (`suppression_rejected_invalid_group_state`, `suppression_rejected_not_independently_supported`)
- failed-closed reward component state
- foreign state intentionally preserved
- debug/runtime diagnostics should include component-level reconcile skip codes and details when a reward effect fails closed for safety
- operator/debug reset outcome when an offer is reopened or cleared

### 7.4 Loot/Invasion Provenance

For loot and invasions:
- profile IDs
- compatibility safety decisions
- applied operations and blocked operations
- active cooldown/pressure guards
- scheduler evaluation dimension and whether that dimension currently contained an eligible player
- player-facing warning/end notifications remain concise; raw profile IDs, cooldowns, and reason paths belong in inspect/debug output

---

## 8. Raw Node and Resolved View Requirements

Default mode:
- show concise summaries and rejection categories

Operator/debug mode:
- may show raw condition/action nodes
- must show resolved component lists for component-based definitions
- must show explicit resolution path for dropped/rejected branches

Hard rule:
- summaries must preserve authored IDs; never replace with opaque internal-only identifiers.

---

## 9. Performance and Safety Rules

- debug mode must not mutate gameplay authority decisions
- debug payload generation must remain bounded
- trace emission failures must not crash gameplay systems
- sensitive or huge payload branches may be truncated with explicit marker fields

---

## 10. Example End-to-End Trace

```json
{
  "trace_id": "WA-20260312-1ab2",
  "event_type": "entity_spawn",
  "scope": "spawn_event",
  "subsystem": "mutator",
  "phase": "apply_mutator_pool",
  "object_type": "mutation_pools",
  "object_id": "my_pack:overworld_night_t2",
  "outcome": "executed",
  "reason_code": null,
  "reason_category": "none",
  "resolved_components": [
    "worldawakened:max_health_multiplier",
    "worldawakened:reinforcement_summon"
  ],
  "dropped_components": [
    {
      "type": "worldawakened:projectile_split",
      "reason_code": "WA_MUTATOR_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE"
    }
  ],
  "state_changes": [
    "entity_tag:worldawakened:mutated",
    "metadata.pool=my_pack:overworld_night_t2"
  ]
}
```

---

## 11. Phase Alignment (MVP Roadmap)

This contract aligns to future implementation phases as follows:
- Phase 5: `mob inspect` provenance, mutation-guardrail visibility, and ownership-safe mutator fail-closed diagnostics
- Phase 6: rule-event guardrail diagnostics, pressure/difficulty/challenge inspect coverage, and strict debug/live runtime-parity guarantees
- Phase 7-9: loot/invasion/compat inspection surfaces and rejection-path visibility
- Phase 10: tooling-facing validation/debug payload alignment for authoring workflows
- Phase 11: required `/wa debug perf`, `/wa debug rules`, `/wa debug mutators` surfaces and telemetry hardening, plus linked-session failure diagnostics (`expired token`, `revision mismatch`, `apply rejected`) that remain inspectable without losing Phase 7-9 rejection-path visibility

Roadmap sync rule:
- if a phase adds or changes inspect/debug surfaces, update this file and `SPECIFICATION.md` together.

Inspect/debug expectation notes:
- `/wa ascension inspect` should distinguish saved reward ownership, WA-owned carrier state, live WA-owned modifier/effect state, failed-closed component state, and foreign state intentionally preserved
- `/wa ascension inspect` should also surface suppression diagnostics such as:
  - `WA_ASC_SUPPRESSION_APPLIED`
  - `WA_ASC_SUPPRESSION_REMOVED`
  - `WA_ASC_SUPPRESSION_INVALID_PARTIAL`
  - `WA_ASC_SUPPRESSION_GROUP_REQUIRED`
  - `WA_ASC_COMPONENT_NOT_SUPPRESSIBLE`
  - `WA_ASC_SUPPRESSED_DEFINITION_MISSING`
- `/wa mob inspect` should distinguish persisted mutation provenance, currently resolvable definition state, live visual runtime state (for example active `glow_style` outline state plus `effect_particles` / `ambient_particles` emitters), and failed-closed mutator component state where relevant
- `/wa mob inspect` should also surface mutator ownership-safe branch diagnostics where relevant:
  - `WA_ENTITY_RUNTIME_SURFACE_MISSING`
  - `WA_MUTATOR_COMPONENT_SKIPPED_UNAVAILABLE_SURFACE`
  - `equip_item` failures should include the authored item and resolved slot or slot-rejection reason when available
  - `glow_style` state should include color, brightness, through-wall flag, and pulse fields
  - `particle_visual_emitters` state should include whether each emitter is using a direct particle ID or a vanilla mob-effect visual ID, plus the resolved count/interval values and optional color/size overrides when authored
  - `WA_RUNTIME_SURFACE_OPTIONAL_UNAVAILABLE`
  - `WA_COMPAT_BRANCH_SKIPPED_SURFACE_UNAVAILABLE`
  - `WA_EXTRA_SLOT_SURFACE_UNAVAILABLE`
  - `WA_COMBAT_HOOK_UNAVAILABLE`
  - `WA_CUSTOM_ATTRIBUTE_SURFACE_UNAVAILABLE`
  - `WA_BOSS_RUNTIME_SURFACE_UNAVAILABLE`
  - `WA_CLIENT_VISUAL_CHANNEL_UNAVAILABLE`
  - `WA_RUNTIME_INSTANCE_MISSING_DEFINITION`
  - `WA_FOREIGN_STATE_PRESERVATION_REQUIRED`
- `/wa mob inspect` should clearly indicate when World Awakened intentionally preserved foreign entity state instead of mutating it
- `/wa mob inspect` should be able to show when a mutator branch was skipped because a required optional runtime surface was unavailable
- `/wa ascension inspect` should be able to show when a reward component failed closed because a required runtime surface or carrier class was unavailable
- trace output should distinguish selector/config/condition rejection, composition rejection, optional runtime-surface unavailability, and ownership-policy preservation of foreign state
- debug traces should clearly indicate when World Awakened intentionally preserved foreign state instead of mutating it

---

## 12. Contributor Update Rules

Native-editor flat phase-condition groups reuse persistent trigger counters with opaque `worldawakened:phase_condition/...` keys. These keys are implementation metadata rather than normal operator output. Trigger/state inspection may expose them in raw debug detail when diagnosing an AND/OR group, but concise output should identify the phase, `all`/`any` mode, and completed-count summary without requiring operators to interpret tokens.

- If a new subsystem is added, define its required inspection surface before declaring the feature complete.
- If a new rejection reason category appears, update this file and [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md) together.
- Keep command examples aligned with actual command tree behavior.
- Keep provenance requirements synchronized with `DATAPACK_AUTHORING.md` debug workflow guidance.

## Checking passive effects

Use `/wa reload validate` before testing new references. Check active reward ownership and suppression separately from live attribute totals. The journal lists active attribute bonuses. Conditional passives such as critical damage, resistance, XP and detection require their own triggering event. When testing mutations, use a mob whose active pool actually contains the named mutation. A successful selection does not guarantee a nearby valid summon site.

## Journal inspection

Use `/wa narrative preview <id>` for a read-only test and `/wa narrative grant <players> <id>` for a real delivery. `/wa knowledge <player> inspect` lists discoveries, reads and flags. Replace `inspect` with `flag <id>`, `reset_flags` or `reset_bestiary` to change personal state. See [troubleshooting](NARRATIVES_AND_JOURNAL.md#editing-and-troubleshooting).

## Mutation outline sources

Mob inspection lists each active glow source, colour, brightness, pulse and wall permission. Sources use mutation IDs and component indices so duplicate role colours can still be traced to their contributing mutations. Colour cycling deduplicates only for presentation.
