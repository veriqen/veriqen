# Veriqen Roadmap v0

## 1. Purpose

`Veriqen` should be developed as a maintenance substrate project, not merely as a language
feature project.

The near-term question is therefore not:

> Which language features should be added next?

It is:

> Which capabilities are required for an AI maintainer to safely inspect, plan, apply,
> validate, and repeat change?

This roadmap exists to keep the project aligned with that question.

## 2. North star

The long-term goal is a language platform where AI systems can maintain and evolve the
implementation and ecosystem better than a human-only maintenance loop can.

That requires four properties:

1. machine-readable semantics,
2. machine-readable maintenance contracts,
3. replay-safe migration protocols,
4. and deterministic acceptance paths.

## 3. Current state

The repository already contains a bootstrap substrate:

- a Scala 3 checker/interpreter for `.veri` programs,
- JSON-first `inspect` commands,
- seeded compatibility and migration metadata,
- `compat diff`, `migrate status`, `migrate plan`, `migrate explain`,
  `migrate apply`, and `migrate validate`,
- a workspace manifest (`veriqen-workspace.json`),
- replay-safe migration plans with workspace-state and source-state assumptions,
- and schema drafts for migration and workspace metadata.

This is enough to justify a roadmap centered on maintenance operations rather than syntax
growth.

## 4. Decision rule

Until the maintenance substrate is materially stronger, new work should be prioritized only
if it improves at least one of the following:

- AI queryability,
- migration safety,
- compatibility carry-forward,
- deterministic validation,
- or maintainer task decomposition.

Changes that do not improve one of those axes should be treated as lower priority.

## 5. Freeze list

The following items are intentionally deprioritized for now:

- major surface-syntax expansion,
- traits / typeclasses,
- ownership / borrowing,
- native code generation,
- package manager implementation,
- public-manifesto rollout,
- broad standard-library growth.

These are not rejected permanently.
They are deferred so the project can first prove that its maintenance loop is real.

## 6. Phases

### Phase 0. Bootstrap Substrate

Status: substantially complete

Objective:

- establish a runnable core language plus the first maintainer-facing JSON surfaces.

Exit criteria:

- `.veri` programs parse, typecheck, effect-check, and run,
- `inspect` exposes machine-readable structure,
- the repository contains a formal-spec skeleton and draft maintainer documents.

### Phase 1. Migration Protocol v1

Status: in progress

Objective:

- make workspace-level migration a replay-safe protocol rather than a loose set of
  commands.

Target capabilities:

- compatibility deltas for release pairs,
- project-specific migration plans,
- explicit review sites,
- apply/validate/status loop,
- workspace manifest support,
- plan assumptions,
- source-state fingerprints for replay-safe source migration,
- no-op reapply behavior,
- precise `plan-mismatch` diagnostics,
- clean JSON output suitable for automation.

Exit criteria:

- a workspace can be migrated through `status -> plan -> apply -> validate`,
- reapplying an already satisfied plan yields a structured no-op,
- drift between plan assumptions and current state is rejected precisely,
- and the command outputs are stable enough to drive CI or an AI maintainer loop.

### Phase 2. Maintainer API v1

Status: in progress

Objective:

- expose the minimum query surface needed for an AI contributor or reviewer to operate
  safely without relying on folklore.

Target capabilities:

- entity lookup,
- invariant lookup,
- pass contract lookup,
- validation lookup,
- release-gate lookup,
- unsafe-boundary lookup,
- and change-impact queries.

Exit criteria:

- the toolchain can answer which invariants, validations, and migrations are implicated by
  a proposed change,
- and these answers are available through stable machine-readable records.

### Phase 3. Source Migration v1

Status: in progress

Objective:

- move migration beyond manifest-only changes by shipping at least one real deterministic
  source rewrite.

Target capabilities:

- rewrite rules over `.veri` source,
- rewrite explanations,
- post-rewrite validation,
- and idempotent replay behavior.

Exit criteria:

- at least one concrete language evolution is handled end-to-end through automatic source
  migration and validation.

Bootstrap note:

The first deterministic source rewrite now exists for legacy `effect [` clauses, which are
rewritten to canonical `effects [` clauses during migration apply.

### Phase 4. Release Registry v1

Status: in progress

Objective:

- replace the current seeded release metadata with a durable release artifact model.

Target capabilities:

- explicit release-pair metadata,
- semantic delta declarations,
- migration rule inventories,
- validation obligations,
- and review obligations.

Exit criteria:

- new release pairs can be added through structured metadata rather than ad hoc code edits,
- and every migration command operates from those artifacts.

Bootstrap note:

The seeded `0.0.9-dev -> 0.1.0-dev` release pair now loads from a machine-readable resource
artifact instead of a hardcoded transition definition alone.

### Phase 5. Ecosystem Substrate v1

Status: planned

Objective:

- extend the maintenance substrate from a single workspace to a small dependency graph.

Target capabilities:

- package-level metadata,
- compatibility declarations between packages,
- migration planning across multiple workspaces,
- staged-rollout readiness.

Exit criteria:

- migration status and validation can span more than one package/workspace boundary.

### Phase 6. AI Maintainer Closed Loop

Status: planned

Objective:

- demonstrate that an AI worker can execute a bounded maintenance loop with humans acting
  mainly as policy setters.

Target capabilities:

- status query,
- impact query,
- migration planning,
- apply/validate iteration,
- structured review handoff,
- and release readiness reporting.

Exit criteria:

- a bounded class of maintenance tasks can be delegated end-to-end to an AI maintainer
  using the canonical Veriqen interfaces.

## 7. Immediate milestone

The next concrete milestone should be **Phase 2: Maintainer API v1**.

That milestone should start with three narrow deliverables:

1. a release-gate query surface,
2. explicit invariant/pass metadata for core subsystems,
3. a small change-impact API that returns affected entities, required validations, and
   required migrations.

Bootstrap note:

The first version of those three deliverables now exists through:

- `query release-gate`,
- `query entity`,
- `query pass-contract`,
- `query validation`,
- `query invariant`,
- `query unsafe-boundary`,
- and `query impact`.

The next step is to deepen these surfaces by attaching richer validation and boundary
detail, then stabilizing them as the canonical maintainer protocol.

## 8. Sequencing constraints

Before Phase 2 and Phase 3 have credible implementations, the project should avoid
significant investment in:

- syntax design churn,
- optimizer work,
- backend work,
- or ecosystem branding work.

Those may become important later, but they are not the current proof target.

## 9. Success criteria for the roadmap itself

This roadmap is useful only if it keeps the project honest about what is being proven.

The roadmap is succeeding if:

- maintenance interfaces become easier to automate,
- migration artifacts become more replay-safe and more informative,
- AI-relevant metadata becomes richer than prose alone,
- and feature work stays subordinate to maintenance economics.
