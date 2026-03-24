# Veriqen AI Maintainer Interface Draft

## 1. Why this exists

An "AI-maintained language" such as `Veriqen` cannot be achieved by language semantics
alone.

If AI systems are expected to act as contributors or maintainers, they need:

- canonical explanations of how the system is structured,
- stable terminology,
- queryable metadata,
- explicit change procedures,
- and APIs for impact analysis and validation planning.

Without this layer, the system is merely "AI-editable", not meaningfully
"AI-maintainable".

## 2. Maintainer personas

This document assumes at least three maintainer roles.

### 2.1 AI Contributor

Makes bounded changes to implementation, tests, or migrations.

Needs:

- local subsystem explanations,
- relevant invariants,
- examples,
- change checklists,
- queryable impact analysis.

### 2.2 AI Reviewer

Assesses whether a proposed change is plausible and what it might break.

Needs:

- semantic deltas,
- pass contracts,
- unsafe boundary inventory,
- benchmark and compatibility expectations,
- access to prior failure patterns.

### 2.3 AI Release Agent

Prepares or validates releases.

Needs:

- release obligations,
- migration tasks,
- compatibility policy,
- provenance and signing requirements,
- staged rollout instructions.

## 3. Documentation requirements

Each major subsystem should have a canonical explainer with the following sections.

1. Purpose
2. Inputs and outputs
3. Invariants
4. Failure modes
5. Related proof obligations
6. Safe change procedure
7. Required regression suites
8. Machine-readable metadata links

These sections should have stable headings or identifiers so retrieval systems and tools can
reference them reliably.

## 4. Maintainer API requirements

The API is not primarily for end-user programs. It is for maintenance intelligence.

### 4.1 Core query types

1. Entity lookup
2. Invariant lookup
3. Pass contract lookup
4. Change impact analysis
5. Migration obligation lookup
6. Release gate lookup
7. Unsafe boundary inventory
8. Source-to-IR trace lookup

### 4.2 Example API shapes

```json
{
  "entity_id": "core.effect.io",
  "kind": "effect",
  "definition": "...",
  "invariants": [
    "must not be erased before capability checking",
    "must remain visible in exported function signatures"
  ],
  "related_passes": [
    "elaborate-effects",
    "capability-check",
    "ir-lower-effects"
  ]
}
```

```json
{
  "pass_id": "borrow-check",
  "inputs": [
    "typed-core-ir"
  ],
  "guarantees": [
    "no use-after-move on safe paths",
    "loan scopes are well-formed"
  ],
  "must_run_before": [
    "ownership-erasure"
  ],
  "required_regressions": [
    "ownership/safe_move",
    "ownership/loop_borrow"
  ]
}
```

### 4.3 Bootstrap query surface

The current bootstrap implementation exposes the first maintainer-facing query commands
through the CLI:

- `veriqen query release-gate ...`
- `veriqen query entity ...`
- `veriqen query pass-contract ...`
- `veriqen query validation ...`
- `veriqen query test ...`
- `veriqen query benchmark ...`
- `veriqen query behavior-regression ...`
- `veriqen query invariant ...`
- `veriqen query unsafe-boundary ...`
- `veriqen query impact ...`

These are still draft-level interfaces, but they are already useful as the seed of the
future maintainer API.

For executable release decisions, the bootstrap toolchain now also exposes:

- `veriqen release validate-workspace ...`

That command turns the read-only release-gate query into a pass/fail release-acceptance
surface for automation.

## 5. Design principles

### 5.1 Stable identities

Language constructs, compiler passes, invariants, and release obligations should have
stable identifiers that survive refactoring.

### 5.2 Small schemas over giant prose blobs

When possible, expose structured records instead of requiring free-text interpretation.

### 5.3 Explanation linked to evidence

Every explanation should link to:

- relevant code,
- tests,
- proof artifacts or obligations,
- historical changes,
- benchmark baselines.

### 5.4 Retrieval safety

Documents should be written so partial retrieval remains useful and does not invert meaning.

That implies:

- concise sections,
- controlled vocabulary,
- explicit negations,
- local repetition of critical constraints.

## 6. Repository implications

The repository should eventually contain:

- `/docs/constitution/`
- `/docs/subsystems/`
- `/docs/playbooks/`
- `/docs/failures/`
- `/schemas/`
- `/api/maintainer/`

During bootstrap, the repository-local CLI may act as the first maintainer API surface
until a more explicit embedded or MCP-facing interface is introduced.

This structure makes the documentation system itself maintainable by both humans and AI.

## 7. Open questions

1. Should the maintainer API be embedded in the compiler binary, exposed over MCP, or both?
2. Which facts belong in generated metadata versus curated documents?
3. How do we keep maintainer docs synchronized with the implementation?
4. How much explanation quality can be checked automatically?
