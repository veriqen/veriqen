# Veriqen Migration CLI Contract Draft

## 1. Purpose

This document defines the first public contract for Veriqen's migration-oriented CLI.

The goal is not only to provide commands for human operators, but to establish a stable
upgrade protocol for:

- CI systems,
- AI maintainers,
- release automation,
- and human reviewers.

The migration CLI is therefore part of the compatibility model, not merely a convenience
tool.

## 2. Design principles

### 2.1 JSON-first

Every migration command must support a stable machine-readable JSON mode.

Human-readable text output may exist, but it is secondary.

### 2.2 Deterministic behavior

Given the same:

- toolchain version,
- schema version,
- source inputs,
- target version pair,
- and plan file,

the command must produce the same result or the same failure category.

### 2.3 Stable command families

The migration interface should expose a small number of durable verbs.

Initial command families:

- `compat diff`
- `migrate status`
- `migrate plan`
- `migrate apply`
- `migrate validate`
- `migrate explain`

### 2.4 Exit codes carry meaning

The CLI must distinguish execution failure, validation failure, and contract misuse.

### 2.5 Schema-backed output

Each JSON-producing command should declare which schema its output conforms to.

## 3. Command overview

### 3.1 `veriqen compat diff`

Computes the structured semantic delta between two releases.

Primary use:

- release preparation,
- compatibility review,
- migration planning,
- ecosystem impact analysis.

Canonical JSON output:

- [`schemas/migration/semantic-delta.schema.json`](../schemas/migration/semantic-delta.schema.json)

### 3.2 `veriqen migrate plan`

Builds a project-specific migration plan for a concrete codebase.

Primary use:

- package upgrade planning,
- AI maintainer task generation,
- review-surface narrowing.

Canonical JSON output:

- [`schemas/migration/migration-plan.schema.json`](../schemas/migration/migration-plan.schema.json)

### 3.3 `veriqen migrate status`

Returns the current migration state of a concrete workspace for a release pair.

Primary use:

- AI maintainer progress tracking,
- CI status dashboards,
- release readiness checks,
- review-surface narrowing.

Canonical JSON output:

- [`schemas/migration/migration-status.schema.json`](../schemas/migration/migration-status.schema.json)

### 3.4 `veriqen migrate apply`

Applies the deterministic portion of a migration plan.

Primary use:

- source rewriting,
- metadata updates,
- generation of post-apply reports.

Bootstrap note:

- the current implementation already includes one deterministic source rewrite for legacy
  `effect [` clauses in `.veri` files.

Canonical JSON output:

- [`schemas/migration/migration-report.schema.json`](../schemas/migration/migration-report.schema.json)

### 3.5 `veriqen migrate validate`

Runs the validation obligations attached to a migration plan or migration report.

Primary use:

- CI gating,
- release approval,
- AI maintainer acceptance checks.

Bootstrap note:

- when the migration plan declares `required_tests` or `required_benchmarks`, validation
  now executes the known bootstrap checks instead of reporting them as perpetually
  pending.
- when the migration plan declares `behavior_regressions`, validation now executes the
  known bootstrap golden-output regressions as part of the same acceptance pass.

Canonical JSON output:

- [`schemas/migration/migration-report.schema.json`](../schemas/migration/migration-report.schema.json)

### 3.6 `veriqen migrate explain`

Explains why a given entity or change is classified the way it is and what migration path
exists.

Canonical JSON output:

- [`schemas/migration/entity-compatibility.schema.json`](../schemas/migration/entity-compatibility.schema.json)

## 4. Global flags

The following flags should be supported consistently wherever they make sense.

### 4.1 `--format <json|text>`

Selects output mode.

Rules:

- `json` is mandatory for automation.
- `text` may be omitted in early implementations if needed.

### 4.2 `--schema-version <n>`

Selects the output schema contract version.

The command must fail if the requested schema version is unknown.

### 4.3 `--toolchain-version <v>`

Pins the version of the Veriqen toolchain used for compatibility reasoning.

### 4.4 `--strict`

Treat warnings or unresolved review sites as command failure where applicable.

### 4.5 `--output <path>`

Writes the JSON result to a file in addition to standard output, or instead of standard
output if the final implementation chooses that behavior explicitly.

## 5. Exit codes

The migration CLI should reserve a small set of stable exit codes.

- `0`: command succeeded and all requested obligations passed
- `1`: command ran, but validation or migration obligations failed
- `2`: invalid command usage or malformed input
- `3`: schema mismatch or unsupported schema version
- `4`: unresolved review sites remain under `--strict`
- `5`: internal tool failure

## 6. Command contracts

### 6.1 `veriqen compat diff`

#### Synopsis

```text
veriqen compat diff --from <version> --to <version> [--format json] [--schema-version 1]
```

#### Required arguments

- `--from`
- `--to`

#### Output

Returns a semantic delta document.

Required top-level fields:

- `schema_version`
- `kind`
- `from_version`
- `to_version`
- `compatibility_summary`
- `changes`

#### Failure conditions

- unknown release version,
- missing compatibility metadata,
- unsupported schema version,
- invalid release pair ordering.

### 6.2 `veriqen migrate plan`

#### Synopsis

```text
veriqen migrate plan <project-path> --from <version> --to <version> [--format json] [--schema-version 1]
```

#### Required arguments

- project path
- `--from`
- `--to`

#### Output

Returns a migration plan document.

Required top-level fields:

- `schema_version`
- `kind`
- `plan_id`
- `target_path`
- `from_version`
- `to_version`
- `workspace_state`
- `source_state`
- `actions`
- `review_sites`
- `validation`

#### Failure conditions

- project cannot be loaded,
- manifest/toolchain mismatch,
- unsupported release pair,
- missing migration metadata needed to build a plan.

### 6.3 `veriqen migrate status`

#### Synopsis

```text
veriqen migrate status <project-path> --from <version> --to <version> [--format json] [--schema-version 1]
```

#### Required arguments

- project path
- `--from`
- `--to`

#### Output

Returns a migration status document describing:

- current workspace manifest state,
- automatic and manual action progress,
- review site progress,
- validation readiness.

#### Failure conditions

- project cannot be loaded,
- manifest cannot be read,
- unsupported release pair,
- schema mismatch.

### 6.4 `veriqen migrate apply`

#### Synopsis

```text
veriqen migrate apply <project-path> --plan <plan.json> [--format json] [--schema-version 1]
```

#### Required arguments

- project path
- `--plan`

#### Output

Returns a migration report document describing applied, skipped, and blocked actions.

#### Behavior

- deterministic actions may be applied automatically,
- unresolved review sites must remain explicit,
- the command must never silently apply a transformation classified as review-required.

#### Failure conditions

- plan does not match project state,
- plan schema mismatch,
- conflicting local modifications,
- rewrite failure,
- invariant violation during application.

### 6.5 `veriqen migrate validate`

#### Synopsis

```text
veriqen migrate validate <project-path> --plan <plan.json> [--format json] [--schema-version 1] [--strict]
```

#### Required arguments

- project path
- `--plan`

#### Output

Returns a migration report with validation results populated.

Validation may include:

- parse/typecheck success,
- contract checks,
- regression suites,
- benchmark guards,
- package-graph consistency checks.

#### Failure conditions

- validation job failure,
- required regression failure,
- unresolved review sites under `--strict`,
- mismatch between project state and plan assumptions.

### 6.6 `veriqen migrate explain`

#### Synopsis

```text
veriqen migrate explain <entity-id> --from <version> --to <version> [--format json] [--schema-version 1]
```

#### Required arguments

- entity identifier
- `--from`
- `--to`

#### Output

Returns an entity-compatibility record describing:

- classification,
- replacement suggestions,
- applicable rules,
- validation needs,
- and unresolved ambiguity if present.

## 7. Idempotence and replay expectations

The CLI should make repeated automation safe enough for CI and AI-maintainer loops.

Required properties:

- a plan should carry a stable `plan_id`,
- a plan should describe the workspace state it assumed when generated,
- `migrate apply` should be idempotent where feasible,
- reapplying a fully applied plan should yield either a no-op report or a precise mismatch,
- `migrate validate` should not mutate project state.

## 8. JSON envelope policy

Every JSON output should include:

- `schema_version`,
- `kind`,
- `toolchain_version`,
- and either a success payload or a structured error payload.

Example error envelope:

```json
{
  "schema_version": "1",
  "kind": "error",
  "toolchain_version": "0.1.0-dev",
  "error": {
    "code": "migration.plan-mismatch",
    "category": "migration",
    "message": "The supplied migration plan does not match the current project state."
  }
}
```

## 9. Open questions

1. Should `migrate apply` require a clean working tree by default?
2. How should mixed-version workspaces be addressed on the command line?
3. Should `migrate validate` support resumable validation steps for large ecosystems?
4. When should `migrate explain` return a single entity record versus a richer semantic delta slice?
