# World Awakened Composition and Stacking Contract

Canonical contract for duplicate handling, conflict resolution, ordering, guardrail rules, and no-op detection in component-based authored definitions.

- Document status: Active shared-contract reference
- Last updated: 2026-10-19
- Scope: Mutation and ascension component composition semantics

---

## 0. Governance and Maintenance

This file is part of the shared framework reference set.

Related contracts:
- [SPECIFICATION.md](SPECIFICATION.md)
- [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
- [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md)
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- [SCOPE_MATRIX.md](SCOPE_MATRIX.md)
- [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- [WEB_AUTHORING_TOOL_SPEC.md](WEB_AUTHORING_TOOL_SPEC.md)
- [README.md](../README.md)
- [AGENTS.md](../AGENTS.md)

Update rule:
- Update this file in the same change whenever composition fields, duplicate/conflict policies, ordering semantics, or guardrail/no-op behavior changes.
- Keep this file aligned with runtime resolver implementation, validation diagnostics, and debug inspection output.

---

## 1. Purpose

This document defines one canonical composition algorithm for component-based authored definitions.

Covered authored objects:
- `mob_mutators`
- `ascension_rewards`
- any future object type that declares `components[]` and opts into shared composition semantics

Hard rule:
- no subsystem may define a separate duplicate/conflict/ordering/guardrail algorithm without promoting that change into this file and `SPECIFICATION.md`.

---

### Runtime stacking of combat and exploration effects

- Active player passive amounts add across reward sources. Fractions cap at 1, healing and XP at 10, and revival health at 20. Detection flags combine by presence. Incoming typed reductions add by matching damage type and tag. Fall and mutation reductions then multiply the remaining damage. Up to eight player on-hit effects can be active.
- Loot quality and the eligible pressure bonus increase additive item chance together by at most 100% of its base, capped at certainty. For example, a 20% chance and two 25% bonuses produce a 30% chance. Removal and replacement chances are unchanged.
- On mobs, projectile and matching typed reductions add up to 100%. Extra projectile damage caps at 200%. Thorns and aura each cap at 20 damage. Different elemental packages are exclusive. A single summon source controls its own lifetime cap and interval. Death spawn has a separate one-use allowance.

## 2. Composition Applicability and Domain Boundaries

Primary domains:
- mutation domain: components used in `mob_mutators`
- ascension domain: components used in `ascension_rewards`

Boundary rules:
- mutation components are invalid in ascension rewards unless explicitly dual-domain in component metadata
- ascension components are invalid in mutators unless explicitly dual-domain in component metadata
- cross-domain fallback conversion is not allowed
- unknown component type is a validation error

Optional future domains must declare:
- domain ID
- allowed object types
- legal side effects
- persistence ownership

---

## 3. Canonical Resolution Pipeline

All component compositions must be resolved through this exact sequence:

1. Parse and normalize entries
2. Drop entries with `enabled=false`
3. Resolve component type metadata from registry
4. Validate domain legality
5. Validate parameter schema
6. Validate status policy (`implemented`, `planned`, `reserved`, `deprecated`)
7. Evaluate component-local `conditions` / `exclusions`
8. Build candidate set for this authored definition
9. Apply duplicate policy per type/stacking group
10. Apply conflict-set policy
11. Apply companion/dependency constraints
12. Apply deterministic ordering
13. Apply configured component-count guardrails
14. Detect no-op effective results
15. Emit resolved component list + diagnostics metadata

Hard rule:
- each phase may only consume output from previous phases; later phases must not retroactively skip required earlier checks.

---

## 4. Duplicate Policy

Duplicate policy is evaluated after condition filtering and before conflict filtering.

Canonical policy values:
- `reject`: more than one matching entry is a validation error
- `allow_identical`: duplicates allowed only when normalized parameters are identical; otherwise validation error
- `stack`: duplicates allowed up to `max_instances`; overflow is rejected
- `last_wins`: highest-precedence entry survives, all lower-precedence duplicates are dropped with diagnostics
- `merge`: entries are merged with component-type merge semantics; unsupported merge is a validation error

Default:
- unless explicitly declared by component metadata, policy is `reject`

Precedence for duplicate resolution:
1. higher `priority`
2. higher `composition_priority` (if present)
3. later authored order
4. stable tiebreaker by normalized entry hash

Component-local target note:
- `worldawakened:equip_item` explicitly allows duplicate entries so one mutator can author multiple gear pieces
- if multiple resolved `equip_item` entries target the same final vanilla slot, later resolved execution order overwrites earlier slot contents
- this is a component-local last-wins rule inside the already accepted duplicate set, not a second global duplicate algorithm
- `worldawakened:effect_particles` and `worldawakened:ambient_particles` explicitly allow duplicate entries so multiple visual emitters can stack on the same mob
- visual emitter duplicates do not merge; each accepted entry persists as its own per-entity emitter state
- `worldawakened:glow_style` uses the default duplicate policy (`reject`); only one resolved outline style may own an entity at a time

---

## 5. Conflict-Set Policy

Conflicts are evaluated after duplicate resolution.

Conflict sources:
- explicit `conflicts_with` declarations
- registry-declared conflict sets
- shared stacking-group exclusivity

Canonical outcomes:
- `hard_error`: composition is invalid and owning object/branch is disabled
- `last_wins`: lower-precedence conflicting entries are dropped
- `first_wins`: highest-precedence accepted entry remains, later conflicts dropped
- `merge_if_compatible`: both entries remain only if component-type compatibility predicate passes

Default:
- explicit conflict declarations use `hard_error` unless component metadata declares another policy

Hard rules:
- silent conflict auto-resolution is forbidden
- every dropped/rejected component must emit a reason code

---

## 6. Deterministic Ordering

Resolved component execution order uses this canonical precedence:
1. component domain phase bucket (core stats -> defensive -> offensive -> mobility -> utility -> presentation; domain-specific)
2. explicit `composition_priority` descending
3. action `priority` descending when component supports action-like side effects
4. authored order
5. stable type ID + entry hash tiebreak

Order guarantees:
- same input yields same output order across reloads
- order must not depend on map iteration order
- sorted order must be visible in debug inspect output

---

## Registered Ascension attributes

`worldawakened:attribute_modifier` permits repeated entries, including the same target. Each authored index is an intentional contribution. Reapplying a reward replaces its owned IDs. Flat contributions add first. Base multipliers sum against the resulting subtotal. Total multipliers compound, so 10% and 20% yield 32%. The journal groups compatible contributions by attribute, operation, display format and label. It reports contributions before attribute caps and other mods’ effects. Ordinary reward, independent and grouped suppression rules apply.

## 6A. Suppression Interaction Rules (Ascension)

Ascension suppression requests must compose with the same shared component contracts.

Rules:
- suppression must honor `requires_component_types`/companion semantics where those metadata paths are active
- suppression must honor grouped package semantics (`suppression_policy=grouped` + `suppression_group`)
- suppression must not create invalid partial compositions
- grouped suppression expansion and resolution must be deterministic and inspectable
- invalid suppression requests must be rejected before live reconcile

Runtime safety rule:
- if persisted suppression state becomes invalid after datapack changes, the affected suppression branch is rejected with diagnostics and reward ownership remains intact

---

## 7. Guardrail Rules

Guardrail evaluation uses resolved components after duplicates/conflicts are applied.

Live mutation combat merge rules are deterministic across selected mutators:
- `life_steal` ratios add, then clamp to `1.0`
- `death_explosion` uses the strongest power and triggers once; powers do not add
- `on_hit_effect` preserves resolved component order and is limited to eight stored effects per mob
- component-level conditions are resolved before combat state is written, so inactive branches cannot begin firing later merely because another selected mutator uses the same component type

Unified mutation-pool selection composes with these rules:
- `any_compatible` applies ordinary weights repeatedly but removes already selected IDs and stops when exclusivity or stacking leaves no valid candidate
- `curated` validates every authored combination against the same `exclusive_with` and `stacking_group` limits before publication, then resolves the selected combination as one ordered unit
- curated combination weights choose between eligible combinations; they do not replace or alter the ordinary mutator weights
- per-combination mob eligibility may only narrow the parent pool, never broaden it
- no selection path may bypass component-count, mutator-count, boss, spawner, or trial-spawner guardrails

Rules:
- v1 runtime guardrails are enforced by configured count limits (for example `max_components_per_mutator`)
- guardrail failures disable only the affected candidate/object branch
- guardrail failure must not crash unrelated systems

---

## 8. No-Op Detection

No-op detection runs after final resolution.

No-op cases:
- all components removed by conditions/conflicts
- remaining components produce zero effective side effects
- only presentation components remain where a behaviorful result is required by object policy

Outcome policy:
- `error` when object requires at least one behaviorful component
- `warning` when no-op is allowed but likely unintended

No-op detection must emit:
- owning object ID
- resolved component list
- no-op reason code
- resolution path

---

## 9. Resolved Composition Examples

### 9.1 Duplicate Rejection

Input:

```json
{
  "id": "my_pack:elite_tank",
  "components": [
    { "type": "worldawakened:max_health_bonus", "parameters": { "amount": 8.0 } },
    { "type": "worldawakened:max_health_bonus", "parameters": { "amount": 6.0 } }
  ]
}
```

Result:
- fails duplicate policy `reject`
- object disabled
- emit `WA_COMPONENT_DUPLICATE_DISALLOWED`

### 9.2 Conflict Last-Wins

Input:

```json
{
  "id": "my_pack:predator_variant",
  "components": [
    { "type": "worldawakened:fire_package", "priority": 10 },
    { "type": "worldawakened:frost_package", "priority": 20 }
  ]
}
```

Assumption:
- registry conflict policy for these types is `last_wins`

Result:
- keep `frost_package`
- drop `fire_package`
- emit drop diagnostic with precedence reason

## 10. Inspection and Trace Requirements

### 10.1 Generated-result freezing

Generated combinations are resolved once. The resulting component IDs, exact
parameter objects, resolved power, resolved rarity, generated descriptor selection, and final generated name are saved with their runtime
owner. Mob runtime handlers execute persistent spawn-time state; Ascension selection
and reconciliation execute the saved reward snapshot. Reloading or editing an
authoring definition changes only future rolls and must never rewrite an existing mob
or a pending/chosen Ascension reward.

Composition resolution must be inspectable through debug surfaces defined in [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md).

For authored mob mutators, total rarity power is the sum of the final enabled
components' `power_contribution` values. It has no definition-level fallback;
an explicit contribution of `0` is valid.

Minimum exposed fields:
- owning object ID
- input component list
- resolved component list in execution order
- dropped/rejected components
- reason codes and categories
- guardrail outcomes

---

## 11. Phase Alignment (MVP Roadmap)

This contract aligns to future implementation phases as follows:
- Phase 5: mutation composition enforcement (duplicates/conflicts/order/no-op) for spawn-time mutators
- Phase 6: integration of composition outcomes with bounded rule/action and spawn guardrails
- Native editor: composition previews and warnings aligned with this resolver contract
- Phase 11: hardening and validation quality for composition diagnostics and deterministic resolution

Roadmap sync rule:
- if phase scope changes alter composition requirements, update this file and `SPECIFICATION.md` in the same change.

---

## 12. Contributor Update Rules

- Keep this file synchronized with component metadata behavior in Java registries.
- Keep example outcomes aligned with validator and runtime behavior.
- If a new policy keyword is introduced, update:
  - [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
  - [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md)
  - [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
  - [WEB_AUTHORING_TOOL_SPEC.md](WEB_AUTHORING_TOOL_SPEC.md)
  - [SPECIFICATION.md](SPECIFICATION.md)
- Do not merge composition behavior changes without explicit diagnostics mapping.

## Mob attribute stacking

Numeric attribute bonuses, multipliers and the generic mob attribute modifier accept `parameters.stacking`. The default `add` preserves individual modifiers and Minecraft operation rules. With `highest`, the largest signed modifier wins among participating entries on the same mob, attribute and operation. Two participating +20 bonuses give +20. An ordinary +5 still adds separately. Built-in multiplier 1.2 competes as a total modifier of 0.2. Each mutation retains its identity and resolved component history even if its contribution loses.

## Reactive move composition

The new active behaviours use ordinary mutation component identities and preserve authored mutation IDs. Barbed volley shares one hit ledger across three spikes, limiting each victim to one damage attempt per volley. It does not suppress independent retaliation_thorns components. The retired guard has no execution or suppression path. Charged and Flaring do not silently remove other authored effects. Authors should remove superseded effects from their definitions. The existing attribute stacking and mutation selection budgets still apply. Replica selection rejects any authored mutation containing replication or death_spawn. Generated replicas also reject those components at support evaluation.

## Glow source composition

Multiple glow_style contributions from different mutations retain their source identities. Identical colours occupy one presentation step after visibility filtering. The first permitted source in stable order supplies brightness and pulse for a shared colour. Suppression affects only that source and is saved. Removing a source updates tracking clients through the mob-aware API.

## On-hit Slowness precedence

When a mob has frost_package and an explicit on_hit_effect targeting minecraft:slowness, the on-hit entry owns Slowness duration, amplifier and chance. The package skips its own Slowness application. Authored multiple on-hit entries keep their normal independent rolls. All success bursts share the victim's visual cooldown, while effect applications remain independent of the visual budget.
