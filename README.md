# Veriqen

`Veriqen` is a language project built around a simple premise:

> A language should be designed to be maintained by AI, not merely assisted by AI.

The project treats "self-maintained" as a systems property, not as a marketing label.
That means the language, compiler, standard library, verifier, migration tools, and
governance model are designed so that automated agents can evolve the system without
silently breaking its meaning or ecosystem.

That does **not** relax ordinary engineering constraints. Long-term `Veriqen` still needs
fast compilation and practical execution speed. A GC is acceptable; losing the feedback
loop to slow compilation is not.

## Status

This repository currently contains an early design draft.

Source files are expected to use the `.veri` extension.

The canonical bootstrap surface now prefers `fn`-based brace-bodied function declarations:

```veri
fn main(): Int {
  42
}
```

Legacy surface `def` forms are no longer accepted by the parser; `fn` is the surface
keyword for function declarations.

The bootstrap implementation now includes an sbt-based Scala 3 checker/interpreter,
example `.veri` programs, a JSON-first `inspect` CLI, seeded migration/query metadata,
and a `/spec` formal skeleton.

The bootstrap release pair metadata is now also stored as a machine-readable resource
artifact rather than only as hardcoded Scala values.

The minimal module system is now live for sibling-file workspaces through explicit
`use <module>` declarations rather than Scala-style `import`.

The ecosystem substrate now has a first package-level slice too: optional
`veriqen-package.json` manifests can declare a package name, version, and direct local
dependencies, and the maintainer/query surface can report whether that dependency graph
is fully upgraded, explicitly staged through mixed-version policy, or still blocking a
release transition.

## Documents

- [`docs/veriqen-design-draft.md`](./docs/veriqen-design-draft.md): initial design goals,
  architecture, semantic constraints, and open questions.
- [`docs/ai-maintainer-interface-draft.md`](./docs/ai-maintainer-interface-draft.md):
  maintainer-facing documentation and API requirements for AI contributors.
- [`docs/migration-subsystem-draft.md`](./docs/migration-subsystem-draft.md): first-class
  migration model, compatibility classes, and toolchain implications.
- [`docs/migration-cli-contract-draft.md`](./docs/migration-cli-contract-draft.md):
  JSON-first migration command contracts, exit codes, and stable command families.
- [`docs/maintainer-query-contract-draft.md`](./docs/maintainer-query-contract-draft.md):
  maintainer-facing query contracts for release pairs, release gates, entities,
  validations, invariants, unsafe boundaries, and impact summaries.
- [`docs/roadmap-v0.md`](./docs/roadmap-v0.md): phased roadmap centered on maintenance
  substrate milestones rather than syntax growth.
- [`docs/performance-envelope-draft.md`](./docs/performance-envelope-draft.md): long-term
  performance stance, separating the current interpreter-first bootstrap envelope from
  future native-backend aspirations.
- [`docs/syntax-distinctiveness-draft.md`](./docs/syntax-distinctiveness-draft.md):
  policy for keeping Veriqen familiar to humans without becoming easy for models to
  confuse with Scala or Kotlin.
- [`docs/llm-confusion-eval-draft.md`](./docs/llm-confusion-eval-draft.md):
  bootstrap evaluation plan for measuring language confusion, foreign-syntax bleed, and
  canonical-surface adherence in model outputs.
- [`docs/incubation-strategy.md`](./docs/incubation-strategy.md): private-first incubation
  and delayed manifesto publication strategy.

## Layout

- `compiler/`: Scala 3 implementation of the parser, checker, interpreter, and CLI
- `examples/`: sample `.veri` programs
- `schemas/`: draft machine-readable contracts for migration, package manifests, and
  maintainer tooling
- `tests/`: executable fixtures for success and failure cases
- `spec/`: formal-spec skeleton aligned with the implementation

## CLI

Run commands through the repository-local launcher:

```bash
./veriqen check examples/pure_identity.veri
./veriqen run examples/io_main.veri
./veriqen run examples/string_io.veri
./veriqen run examples/closure_capture.veri
./veriqen run examples/if_main.veri
./veriqen run examples/int_comparison_main.veri
./veriqen run examples/use_main.veri
./veriqen run examples/use_option_main.veri
./veriqen inspect examples/use_option_main.veri --stage modules --format json
./veriqen inspect examples/option_match.veri --stage entities --format json
./veriqen benchmark envelope --format json
./veriqen benchmark compare --baseline baseline-performance.json --format json
./veriqen benchmark gate --baseline baseline-performance.json --profile default --format json
./veriqen inspect workspace examples --format json
./veriqen query release-index --format json
./veriqen query release-pair --from 0.1.0-dev --to 0.2.0-dev --format json
./veriqen query release-gate examples --from 0.1.0-dev --to 0.2.0-dev --format json
./veriqen query package examples --format json
./veriqen query entity workspace::migration-policy --format json
./veriqen query pass-contract migration.apply --format json
./veriqen query validation package-graph-check --format json
./veriqen query test test.workspace-typecheck-smoke --format json
./veriqen query benchmark benchmark.performance-envelope --format json
./veriqen query behavior-regression behavior.example-string-io --format json
./veriqen query invariant migration.plan-assumptions-replay-safe --format json
./veriqen query unsafe-boundary boundary::workspace-manifest-filesystem --format json
./veriqen query impact workspace::migration-policy --from 0.1.0-dev --to 0.2.0-dev --format json --target examples
./veriqen compat diff --from 0.1.0-dev --to 0.2.0-dev --format json
./veriqen migrate status examples --from 0.1.0-dev --to 0.2.0-dev --format json
./veriqen migrate plan examples --from 0.1.0-dev --to 0.2.0-dev --format json
./veriqen migrate explain workspace::migration-policy --from 0.1.0-dev --to 0.2.0-dev --format json --target examples
./veriqen migrate apply examples --plan migration-plan.json --format json
./veriqen migrate validate examples --plan migration-plan.json --format json
./veriqen eval confusion corpus --format json
./veriqen eval confusion score confusion-predictions.json --format json
./veriqen eval confusion gate confusion-predictions.json --profile small --format json
./veriqen release validate-workspace examples --from 0.1.0-dev --to 0.1.0-dev --format json
./veriqen release validate-artifact compiler/src/main/resources/veriqen/releases/0.1.0-dev--0.2.0-dev.json --format json
./veriqen release validate-index compiler/src/main/resources/veriqen/releases/index.json --format json
```

Standard Scala build commands:

```bash
sbt test
sbt "runMain veriqen.Main inspect workspace examples --format json"
```

The repository-local launcher serializes `sbt runMain` with a project-local lock so that
multiple AI workers can issue JSON CLI queries without racing the build tool.

Bootstrap note: migration commands currently support seeded release pairs from the
bootstrap registry, including `0.0.9-dev -> 0.1.0-dev`, `0.1.0-dev -> 0.2.0-dev`, and
`0.2.0-dev -> 0.2.0-dev`.

`migrate apply` now writes or updates a workspace-level `veriqen-workspace.json` file.
Review-required and blocked migration obligations can then be completed by editing that
manifest before rerunning `migrate validate`.

Workspaces can also opt into a package-level surface through `veriqen-package.json`.
That manifest currently models the minimal direct dependency graph needed for staged
rollouts: package name, package version, and local dependency paths with optional version
requirements. `query package`, `inspect workspace`, `migrate status`, and
`query release-gate` now all expose that same package-graph state so release readiness
does not silently ignore dependency drift.

The bootstrap migration loop now also includes real deterministic source rewrites:
legacy `effect [` clauses can be migrated to canonical `effects [` clauses, and legacy
`def` declarations can be migrated to canonical `fn` declarations before validation.

Language-core note: maintenance substrate work is not the whole project. The bootstrap
implementation now also ratchets the actual language core forward through canonical
`fn`-based declarations, `String` literals plus `String` concatenation / `printString`,
brace-first `if / else` expressions,
`Int` ordering operators `<`, `<=`, `>`, and `>=`,
first-class `fn` literals with lexical closure capture, static match exhaustiveness
checks for `Bool`, `Unit`, and enum constructor coverage, basic unreachable match-case
rejection for catch-all, duplicate `Int` literals, and irrefutably covered branches,
rejection of local binder conflicts for parameters / block locals / pattern bindings,
open-domain `match` rejection unless a top-level catch-all is present, finite enum-field
match exhaustiveness / reachability over closed domains such as `Option[Bool]`, and minimal
multi-file module loading through explicit sibling `use` declarations.

Bootstrap module note: `use helper` resolves to a sibling `helper.veri` file. The current
slice intentionally keeps module loading direct and explicit: no wildcard imports, no
aliasing, and no package search yet. Missing imports, import cycles, and conflicting
imported term names now fail with machine-readable diagnostics, and `inspect --stage
modules` exposes the loaded module graph as machine-readable JSON.

Migration plans now capture both workspace manifest assumptions and source-state
fingerprints, so replay safety extends to source rewrites as well as metadata updates.

Release metadata is no longer loaded from a single seeded resource alone. The bootstrap
registry now reads an indexed release-artifact manifest, which widens the canonical path
for adding more release pairs without hardcoding each transition in Scala.
Automatic and review-tracked migration runtime behavior is also now bound through a
registered handler registry rather than ad hoc loader-side binding maps, so adding a new
release pair does not require editing hardcoded runtime lookup tables.
The CLI can now also query a concrete release pair directly and validate local release
artifacts / release indexes as machine-readable maintenance inputs.
`query release-index` exposes the canonical registry resource plus the currently loaded
release-pair artifact references, so an AI maintainer can see what the registry contains
before choosing a pair-specific path.
It now also carries per-pair `compatibility_summary` and `action_mode_summary`, so the
index itself already shows which transitions are review-heavy, fully automatic, or
blocked before the maintainer drills into a specific release pair.
That summary surface now also includes `entity_kind_summary`, `action_layer_summary`,
`preservation_claim_summary`, and `validation_requirement_summary`, so maintainers can
see whether a transition is mostly syntax churn, workspace policy work, source rewrites,
or contract-oriented review before reading the full arrays.
`release validate-artifact` and `release validate-index` now emit that same summary
vocabulary too, so validation output and query output can be compared without translating
between different JSON shapes.
Release artifact validation now also rejects duplicate semantic-change / action /
review-site ids plus dangling action or review-site entity references, so broken
registry metadata fails early instead of leaking ambiguous state into maintainer queries.

`migrate explain` / `entity-compatibility` responses now also surface the release
artifact's `entity_kind`, `preservation_claim`, `preserved_invariants`,
`new_obligations`, and validation details, so maintainers do not have to jump to the full
impact summary just to recover the basic compatibility contract for one entity.
Conversely, `query impact` now also carries those same release-contract fields, so the
maintainer-facing impact path no longer drops basic migration semantics while adding pass,
invariant, and unsafe-boundary context.

The bootstrap toolchain now also exposes a first `eval confusion` harness that emits a
built-in task corpus and scores model predictions for language identification,
canonical-surface adherence, and foreign-syntax bleed.
`eval confusion gate` turns those metrics into a machine-readable pass/fail decision for
CI-style usage. The launcher exits with status `2` when a gate fails, so agent workflows
can distinguish "the eval ran and failed policy" from ordinary CLI/runtime errors.

The bootstrap performance loop now also exposes `benchmark envelope --format json`, which
reports a machine-readable compile/run baseline for a small built-in suite. This is not a
native-backend benchmark yet; it is the first structured measurement surface for the
current interpreter-first performance policy. Reports now carry explicit `backend_kind`
and `backend_policy` fields so release gates and saved baselines do not overclaim native
capabilities that do not exist yet. `benchmark compare` and `benchmark gate` can now
compare a fresh run against a saved baseline report and emit machine-readable regression /
gate results.

Release gating now consumes that same performance machinery through release-pair baseline
artifacts. `query release-pair` exposes the saved `performance_baseline` and
`performance_profile`, and `query release-gate` embeds the corresponding
`performance_gate` result in the readiness decision.
`query release-gate` now also carries the pair's `transition_summary`, so a maintainer
evaluating one workspace can still see the release shape and migration burden without
making a second `query release-pair` call first.

Release artifacts now also carry explicit `validation.required_validations` lists. That
means the release pair itself states which validation ids belong to its acceptance
surface, and `release validate-artifact` / `release validate-index` reject unknown
validation references.

The artifact loader also hardens the internal contract surface of each transition.
`release validate-artifact` now rejects semantic changes that declare unknown
`validation_requirements`, actions whose `rule_id` is not listed by the referenced
semantic change, and actions whose `validation_tags` exceed that change's declared
validation requirements. It also rejects drift between
`validation.requires_typecheck` and whether `typecheck` appears in
`validation.required_validations`, so migration plans and release-gate cannot disagree
about whether workspace typechecking is mandatory.

`package_graph_checks` are now treated as part of that same contract surface too.
Artifacts must reference known validation ids there, those ids must stay listed in
`validation.required_validations`, and they must be concrete `workspace-check`
validations rather than broader policy markers that the manifest layer cannot execute
directly.

Bootstrap release artifacts also cannot claim unsupported automatic migration steps.
If an action is marked `automatic`, `release validate-artifact` now rejects it unless
the bootstrap runtime already has a concrete handler for that action id.

The same validator now also keeps `compatibility` and `migration_available` aligned for
release changes. In bootstrap metadata, `auto-migratable` and `review-migratable`
changes must actually claim migration availability, while `blocked` changes must not.

It also checks that those compatibility labels are backed by the right migration surface:
`auto-migratable` changes must expose at least one automatic action,
`review-migratable` changes must expose a proposed action or review site,
and `blocked` changes cannot still carry automatic or proposed actions.

The bootstrap validator now applies the same rule to review-tracked runtime surfaces.
Non-automatic actions and review sites must use ids that the bootstrap manifest/runtime
can actually track; otherwise they would remain permanently unresolved and are rejected
at artifact-validation time.

Those known runtime surface ids are now also bound to specific entities. The validator
rejects artifacts that reuse a bootstrap action or review-site id for a different change
entity, because that would make progress tracking and resolution hints disagree about
what the id actually means.

It also binds those known runtime surfaces to the metadata that bootstrap execution
actually expects: action ids must keep their expected migration layer, and review sites
must keep candidate sets aligned with the accepted values returned by the workspace
resolution hints they point to.

Known bootstrap action ids are now also bound to their expected migration rules. An
artifact cannot silently retarget a familiar runtime action id to a different `rule_id`,
even if the surrounding change metadata is rewritten to make that new rule look locally
consistent.

Performance gating now respects that same acceptance surface: the embedded
`performance_gate` report exposes `active_validation_ids`, so a release pair can choose
whether compile latency, runtime envelope, or both actually participate in readiness.

`query release-gate` now also emits `validation_statuses`, including executable
workspace-wide `typecheck` status when that validation is part of the release pair's
required validation set. That lets the gate report distinguish unresolved review work
from an actual `validation-failed` decision.

Bootstrap release artifacts can now also declare `required_tests` and
`required_benchmarks`. `query release-gate` executes those and emits `test_statuses` and
`benchmark_statuses`, while migration validation now uses the same declared checks instead
of treating them as always pending. Those acceptance ids are also queryable directly
through `query test` and `query benchmark`, and release-gate now exposes
`required_test_details` / `required_benchmark_details` so maintainers can inspect the
declared acceptance surface without leaving the gate response.

Bootstrap release artifacts can now also declare `behavior_regressions`. Those run as
stable golden-output checks over canonical example programs, appear as
`behavior_regression_statuses` in `query release-gate`, contribute to `migrate validate`,
and can be inspected directly through `query behavior-regression`.

For command-oriented release gating, `release validate-workspace` wraps the same
artifact-driven release gate in a pass/fail envelope. The launcher exits with status `4`
when that workspace validation fails, so CI or AI maintainer workflows can treat release
readiness as an executable gate instead of a read-only query.

That gate is now dependency-aware at the package level too. If a declared dependency is
still on an older toolchain version, `query release-gate` reports a concrete
`package::dependency-graph` blocker unless the workspace has explicitly chosen staged
mixed-version rollout via `mixed_version_policy = "allow"`.

## Working thesis

Modern languages are still mostly built around human maintenance loops: humans read the
specification, humans interpret compatibility constraints, humans review refactors, and
humans manually migrate ecosystems.

`Veriqen` assumes a different default:

- AI systems will propose and implement most routine maintenance work.
- Humans will remain responsible for constitutional choices: semantics, trust boundaries,
  compatibility policy, and optimization priorities.
- The implementation must therefore be introspectable, mechanically checkable, and
  resistant to accidental semantic drift.
- The project must expose AI-readable maintainer documentation and machine-queryable
  maintenance APIs; the language alone is not enough.

## Design direction

The long-term goal is not "a compiler that uses an LLM internally".
The goal is a language platform where:

- semantics are formalized and machine-checkable,
- implementation structure is explicit enough for automated repair,
- AI contributors can query canonical explanations, invariants, and change surfaces through
  dedicated documentation and APIs,
- evolution happens through verified migrations rather than ecosystem breakage,
- and deterministic artifacts remain possible even when maintenance proposals come from
  nondeterministic models.

## Rollout strategy

`Veriqen` should start as a private research project.

The public manifesto should come later, after the project has enough concrete artifacts to
make the thesis legible through implementation rather than rhetoric.
