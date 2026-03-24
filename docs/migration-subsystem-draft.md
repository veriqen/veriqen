# Veriqen Migration Subsystem Draft

## 1. Why migration is first-class

`Veriqen` should not treat compatibility as a binary choice between "never break anything"
and "ship a breaking change and let users suffer".

That model is a major source of ecosystem stagnation and pain in existing languages.

`Veriqen` instead treats migration as a native subsystem of the language platform.

The core promise is:

> Compatibility is not only a promise to avoid change.
> It is a promise to carry code forward.

This means:

- releases must describe semantic change explicitly,
- migration rules are release artifacts, not blog-post prose,
- ecosystem upgrades are planned and validated mechanically,
- and AI maintainers can reason about change surfaces without guessing.

## 2. Goals

The migration subsystem should make the following possible.

1. Evolve language features without forcing mass manual rewrites.
2. Classify compatibility with more precision than a simple compatible/incompatible flag.
3. Generate or validate migrations as part of the standard toolchain.
4. Expose migration obligations through machine-readable APIs and metadata.
5. Let AI maintainers upgrade packages and codebases in bounded, reviewable steps.
6. Preserve semantic intent whenever automatic migration is claimed.

## 3. Non-goals

The migration subsystem is not meant to do the following.

1. Guarantee that every future change can be migrated automatically.
2. Preserve formatting or stylistic choices unless explicitly requested.
3. Hide all breaking changes behind silent rewrites.
4. Replace human constitutional judgment about which changes are acceptable.
5. Treat prose release notes as sufficient migration infrastructure.

## 4. Core model

The subsystem revolves around five first-class artifacts.

### 4.1 Semantic delta

A structured description of what changed between release A and release B.

It should include:

- affected entities,
- compatibility classification,
- preserved invariants,
- new obligations,
- and migration availability.

### 4.2 Compatibility contract

A machine-readable statement of what is still guaranteed across a version transition.

Examples:

- source compatibility,
- ABI compatibility,
- effect-signature compatibility,
- behavior compatibility under specific preconditions.

### 4.3 Migration rule set

A collection of typed transformation rules, diagnostics, and validation obligations.

Rules may operate over:

- source text,
- surface AST,
- typed core IR,
- package manifests,
- or release metadata.

### 4.4 Migration plan

A project-specific plan produced for a concrete codebase.

It records:

- which rules apply,
- which changes can be applied automatically,
- which sites require review,
- which source and workspace assumptions the plan was built against,
- which tests or benchmarks must be rerun,
- and which risks remain open.

### 4.5 Migration report

An auditable output describing what was changed, what was left unchanged, and whether the
post-migration validation succeeded.

## 5. Compatibility classes

`Veriqen` should avoid a yes/no compatibility model.

Each entity-level or release-level change should be classified into one of these buckets.

### 5.1 Transparent

No migration action is required for supported clients.

Examples:

- internal optimizer changes,
- documentation changes,
- semantics-preserving implementation refactors.

### 5.2 Source-compatible

Existing source continues to typecheck and run under the declared compatibility policy, but
behavioral or tooling notes may still exist.

### 5.3 Auto-migratable

Existing source is not directly compatible, but the toolchain can rewrite it
deterministically and validate the result.

### 5.4 Review-migratable

The toolchain can narrow the change surface and propose edits, but a human or higher-trust
agent must choose among multiple plausible transformations.

### 5.5 Blocked

No safe automatic migration is currently available.

A blocked change must explain why, and the release should carry explicit guidance or a
declared incompatibility waiver.

## 6. Migration targets

`Veriqen` should support migration at multiple representation layers.

### 6.1 Source migration

Rewrites human-facing `.veri` code so the project remains editable and reviewable.

Bootstrap note:

- the current implementation already exercises this layer with a deterministic rewrite
  from legacy `effect [` clauses to canonical `effects [` clauses.

### 6.2 Structural migration

Transforms AST or typed-core forms when source rewriting is inconvenient or lossy.

This is especially useful for:

- bulk refactors,
- machine-generated code,
- and intermediate upgrade pipelines.

### 6.3 Ecosystem metadata migration

Updates manifests, version constraints, capability declarations, and release metadata so
package graphs can move coherently.

## 7. Release obligations

Every release that changes compatibility-relevant behavior should ship:

1. a semantic delta record,
2. compatibility classifications,
3. migration rules or an explicit statement that no automatic migration exists,
4. validation obligations,
5. rollback notes where relevant,
6. and maintainer-facing explanations of unusual risk.

This makes migration a release gate, not an optional cleanup task.

## 8. Proposed toolchain surface

The migration subsystem should eventually be exposed through first-class commands.

```text
veriqen compat diff --from 0.7.0 --to 0.8.0 --format json
veriqen migrate plan path/to/project --from 0.7.0 --to 0.8.0 --format json
veriqen migrate apply path/to/project --plan migration-plan.json
veriqen migrate validate path/to/project --plan migration-plan.json
veriqen migrate explain entity::foo::bar --from 0.7.0 --to 0.8.0
```

These commands are not just convenience wrappers.

They define the standard protocol by which humans, CI systems, and AI maintainers
negotiate upgrades.

The first draft of this protocol should be read alongside:

- [`docs/migration-cli-contract-draft.md`](./migration-cli-contract-draft.md)
- [`schemas/migration/semantic-delta.schema.json`](../schemas/migration/semantic-delta.schema.json)
- [`schemas/migration/migration-plan.schema.json`](../schemas/migration/migration-plan.schema.json)
- [`schemas/migration/migration-report.schema.json`](../schemas/migration/migration-report.schema.json)
- [`schemas/migration/entity-compatibility.schema.json`](../schemas/migration/entity-compatibility.schema.json)

## 9. Maintainer API implications

The maintainer interface should expose migration data directly.

Minimum query families:

1. release delta lookup,
2. entity compatibility lookup,
3. migration rule lookup,
4. migration-plan generation,
5. unresolved review-site lookup,
6. migration validation status,
7. package-graph impact analysis.

Example record:

```json
{
  "entity_id": "def::collections::mapValues",
  "from_version": "0.7.0",
  "to_version": "0.8.0",
  "compatibility": "auto-migratable",
  "replacement": "def::collections::mapEntries",
  "rules": [
    "rename-symbol",
    "insert-lambda-wrapper"
  ],
  "validation": {
    "requires_typecheck": true,
    "requires_behavior_regression": true,
    "requires_manual_review": false
  }
}
```

## 10. Correctness expectations

A migration rule that claims semantic preservation should satisfy stronger standards than a
rule that merely claims syntactic adaptation.

Possible levels:

### 10.1 Syntactic adaptation

The output parses and typechecks under the new version.

### 10.2 Contract preservation

The migrated program still satisfies declared compatibility contracts.

### 10.3 Behavioral preservation

The migrated program preserves behavior for the relevant semantic slice or under explicit
preconditions.

### 10.4 Proof-backed preservation

For important transformations, formal lemmas or proof obligations can be attached to the
migration artifact.

Not every migration needs proof-backed preservation, but the system should be able to say
which level is being claimed.

## 11. Design constraints

The migration subsystem should obey these constraints.

### 11.1 Deterministic outputs

Given the same input project, toolchain version, migration plan, and validation settings,
the system should produce the same result.

### 11.2 Stable identities

Migration should operate on stable entity identifiers, not fragile string matching alone.

### 11.3 Idempotence where possible

Applying the same migration twice should either be a no-op or produce a clear diagnostic.

### 11.4 Explainability

Each proposed rewrite should be explainable in structured form.

### 11.5 Partial adoption support

Large ecosystems may migrate in stages.

The system should support mixed-version boundaries when explicitly declared and safely
supported.

## 12. Relationship to deprecation

Deprecation should be modeled as structured preparation for migration, not as a warning
string with vague future intent.

A deprecation record should include:

- the deprecated entity,
- replacement candidates,
- earliest removal release,
- compatibility classification,
- migration rule references,
- and validation requirements.

## 13. Relationship to AI maintainers

The migration subsystem is one of the main reasons `Veriqen` can plausibly become
AI-maintained at ecosystem scale.

It gives AI maintainers a bounded upgrade loop:

1. query semantic deltas,
2. generate or retrieve migration plans,
3. apply deterministic rewrites,
4. run required validation,
5. escalate only unresolved review sites.

Without this loop, AI can edit code, but it cannot safely carry an ecosystem forward.

## 14. Phased delivery

### 14.1 Bootstrap phase

Define schemas, compatibility classes, and release obligations.

### 14.2 Early implementation phase

Support basic source migrations such as:

- symbol renames,
- module renames,
- signature shims,
- effect-annotation updates.

### 14.3 Ecosystem phase

Add package-graph planning, staged rollout support, and compatibility dashboards for
maintainers.

## 15. Open questions

1. Should canonical migrations target source, typed core, or both by default?
2. How should mixed-version package graphs be represented and validated?
3. Which migration claims must be proof-backed, and which are adequately covered by tests?
4. How do we encode behavioral preconditions without turning migration metadata into prose?
5. What rollback guarantees should be required for auto-applied ecosystem migrations?
