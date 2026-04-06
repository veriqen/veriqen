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
4. deterministic acceptance paths,
5. and a credible path to fast compilation plus practical execution speed.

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

Language-core note:

That priority does **not** mean delaying the language implementation indefinitely.
The project should keep ratcheting the real language core forward while the maintenance
substrate matures.

Bootstrap ratchets already in place now include:

- canonical `fn`-based function declarations,
- `String` literals plus string concatenation / `printString`,
- explicit sibling-module loading through `use <module>`,
- and static match exhaustiveness / reachability checks for `Bool`, `Unit`, enum
  constructor coverage, and finite enum-field domains.

## 4. Decision rule

Until the maintenance substrate is materially stronger, new work should be prioritized only
if it improves at least one of the following:

- AI queryability,
- migration safety,
- compatibility carry-forward,
- deterministic validation,
- or maintainer task decomposition.

Changes that do not improve one of those axes should be treated as lower priority.

Cross-cutting performance constraint:

`Veriqen` does not need to out-Rust Rust by banning GC, but it also cannot accept a slow
compiler as the cost of AI maintainability. Long-term adoption depends on preserving a
fast enough feedback loop to stay credible against Go-like compilation speed while still
leaving room for practical runtime performance. The future steady-state goal is default
native compilation with fast-first, minimally optimizing builds, while heavier
optimization remains opt-in. The current bootstrap implementation remains
interpreter-first until a native backend actually exists.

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

The first deterministic source rewrites now exist for both legacy `effect [` clauses and
legacy `def` declarations, which are rewritten to canonical `effects [` and `fn`
surfaces during migration apply.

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
artifact instead of a hardcoded transition definition alone, and the bootstrap registry
now reads release pairs through a resource index rather than a single embedded path.
Automatic actions, review sites, and package-graph checks are also now resolved through a
runtime handler registry rather than ad hoc loader binding maps.
The maintainer/query surface can also return a concrete release-pair artifact directly,
and the CLI can validate local artifact/index files as structured maintenance inputs.

### Phase 5. Ecosystem Substrate v1

Status: in progress

Objective:

- extend the maintenance substrate from a single workspace to a small dependency graph.

Target capabilities:

- package-level metadata,
- compatibility declarations between packages,
- migration planning across multiple workspaces,
- staged-rollout readiness.

Exit criteria:

- migration status and validation can span more than one package/workspace boundary.

Bootstrap note:

The first dependency-graph slice is now live. Optional `veriqen-package.json` manifests
can declare package name, package version, and direct local dependencies; `query package`
returns a machine-readable package-graph report; and `inspect workspace`,
`migrate status`, `migrate validate`, and `query release-gate` now all account for
package dependency readiness and staged mixed-version rollout policy.

What remains for full Phase 5 is broader than that bootstrap slice:

- multi-workspace planning rather than single-root dependency inspection,
- compatibility declarations between packages beyond toolchain/version drift,
- and dependency-aware apply/explain flows that can coordinate a larger package graph.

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

## 7. Language-Core Ratchet and Self-Hosting Wedge

Maintenance economics remains the primary proof target, but Veriqen also needs a clear
path toward becoming implemented in Veriqen itself.

That path should begin **before** the full ecosystem substrate is complete.

Guiding rules:

- every major maintenance milestone should carry at least one real language-core ratchet,
- self-hosting should start with bounded, non-critical tooling rather than a big-bang
  compiler rewrite,
- and syntax churn should still be constrained by migration discipline.

Near-term language-core ratchets:

1. stabilize canonical surface forms such as `fn ... { ... }`,
2. deepen static checking with exhaustiveness and other semantic checks,
3. add the minimum module/import and diagnostic structure needed for larger codebases,
4. and measure syntax confusion explicitly so Veriqen does not drift into "Scala in costume".

Self-hosting wedge:

After Phase 4 has a credible release-artifact model, the project should begin rewriting a
bounded subset of tooling in Veriqen itself, for example:

- source-formatting or lint-style tooling,
- release-artifact validators,
- migration-rule helpers,
- or maintainer-query renderers.

Only after those pieces are stable should the project start pulling larger compiler
subsystems across the bootstrap boundary.

This keeps the project from drifting into "ecosystem-only" work while still respecting the
need for a stable constitutional and migration substrate first.

## 8. Immediate milestone

The next concrete milestone should be **Phase 4 hardening plus the next language-core
ratchet**.

That milestone should focus on four narrow deliverables:

1. extend release artifacts beyond the single bootstrap pair,
2. stabilize the release-artifact loader and registry contract as canonical metadata,
3. keep `fn` as the canonical function keyword in examples and docs,
4. and deepen static checking with the next small semantic ratchet after basic
   exhaustiveness.

Bootstrap note:

The project already has:

- maintainer queries for release gates, entities, validations, invariants, unsafe
  boundaries, and impact,
- replay-safe migration plans with workspace-state and source-state assumptions,
- registered deterministic source migrations (`effect [` -> `effects [` and
  `def` -> `fn`),
- release-pair metadata loaded from a resource artifact,
- multiple bootstrap release pairs loaded through a release-artifact index,
- canonical `fn`-based declarations,
- `String` literals with `String` concatenation and `printString`,
- and basic static exhaustiveness / reachability checks.

The next step is to widen the release-artifact model while continuing to pull one bounded
piece of real language implementation forward at a time.

## 9. Sequencing constraints

Before Phase 2 and Phase 3 have credible implementations, the project should avoid
significant investment in:

- syntax design churn,
- optimizer work,
- backend work,
- or ecosystem branding work.

Those may become important later, but they are not the current proof target.

## 10. Success criteria for the roadmap itself

This roadmap is useful only if it keeps the project honest about what is being proven.

The roadmap is succeeding if:

- maintenance interfaces become easier to automate,
- migration artifacts become more replay-safe and more informative,
- AI-relevant metadata becomes richer than prose alone,
- and feature work stays subordinate to maintenance economics.
