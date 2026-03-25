# Veriqen Maintainer Query Contract Draft

## 1. Purpose

This document defines the first machine-facing query surface for AI maintainers.

The goal is not to replace source inspection.
It is to provide structured answers to recurring maintenance questions such as:

- What blocks a release right now?
- What exactly is the release-pair artifact being enforced?
- Which maintainer-facing entity is this?
- What guarantees does a pass provide?
- What does a validation tag actually mean?
- Which invariant matters here?
- Where are the explicit unsafe boundaries?
- What migrations and validations are implicated by a given entity?
- Which syntax forms are canonical, and which markers keep Veriqen distinct from nearby
  languages?
- Which artifact-declared tests and benchmarks belong to the acceptance surface, and what
  do those ids actually mean?
- Which behavior regression ids are part of the acceptance surface, and what golden
  outputs do they protect?

## 2. Design principles

### 2.1 JSON-first

All maintainer queries must support a stable JSON output mode.

### 2.2 Stable identifiers

Passes, invariants, release gates, and migration-relevant entities should have durable
identifiers.

### 2.3 Bounded answers

Each query should answer one maintenance question directly rather than dumping large
amounts of unrelated state.

## 3. Command families

### 3.1 `veriqen query release-index`

Returns the canonical release-index record that the current toolchain is using.
This lets an AI maintainer inspect which artifact references are active in the registry
before selecting a concrete release pair.

### 3.2 `veriqen query release-pair`

Returns the canonical release-transition record for a concrete release pair.
The bootstrap record now also carries the release-pair performance baseline that must be
used when evaluating performance readiness, plus the named performance gate profile that
defines which threshold set the release should obey.
The nested validation payload also carries explicit `required_validations`, so the
release artifact itself can state which validation ids belong to the acceptance surface.

### 3.3 `veriqen query release-gate`

Returns a release-readiness decision for a concrete workspace and release pair.
The response embeds the performance gate result evaluated against the release-pair's saved
baseline and named gate profile, so "ready" is no longer only about migration and review
state.
The embedded performance report also carries `active_validation_ids`, which makes it
explicit which performance validations from the release artifact were actually enforced
for that decision.
The top-level release-gate response now also carries `validation_statuses`, so AI
maintainers can see which required validations passed, failed, or remain pending without
reconstructing that state from blockers alone.
The same response now also carries `test_statuses` and `benchmark_statuses` for
artifact-declared smoke tests and benchmark runs, so the acceptance surface can include
more than policy checks.
The same response now also carries `behavior_regression_statuses`, so release readiness
can include stable golden-output behavior checks instead of only compile/performance
signals.
The same response now also carries `required_test_details`,
`required_benchmark_details`, and `required_behavior_regression_details`, so an AI
maintainer can inspect the declared acceptance surface directly from the gate response.

### 3.4 `veriqen query pass-contract`

Returns the contract for a named compiler or migration pass.

### 3.5 `veriqen query entity`

Returns curated maintainer metadata for a stable entity identifier.

### 3.6 `veriqen query validation`

Returns the definition of a named validation obligation.

### 3.7 `veriqen query test`

Returns the definition of a named test obligation from the acceptance surface.

### 3.8 `veriqen query benchmark`

Returns the definition of a named benchmark obligation from the acceptance surface.

### 3.9 `veriqen query behavior-regression`

Returns the definition of a named behavior regression, including its canonical fixture
path and expected golden output.

### 3.10 `veriqen query invariant`

Returns the definition of a named invariant.

### 3.11 `veriqen query unsafe-boundary`

Returns the description of a named unsafe or governance boundary.

### 3.12 `veriqen query impact`

Returns the maintenance impact summary for a release-pair entity.

## 4. Initial schema targets

- [`schemas/release/release-transition.schema.json`](../schemas/release/release-transition.schema.json)
- [`schemas/maintainer/release-index.schema.json`](../schemas/maintainer/release-index.schema.json)
- [`schemas/maintainer/release-gate.schema.json`](../schemas/maintainer/release-gate.schema.json)
- [`schemas/maintainer/entity.schema.json`](../schemas/maintainer/entity.schema.json)
- [`schemas/maintainer/pass-contract.schema.json`](../schemas/maintainer/pass-contract.schema.json)
- [`schemas/maintainer/validation.schema.json`](../schemas/maintainer/validation.schema.json)
- [`schemas/maintainer/test.schema.json`](../schemas/maintainer/test.schema.json)
- [`schemas/maintainer/benchmark.schema.json`](../schemas/maintainer/benchmark.schema.json)
- [`schemas/maintainer/behavior-regression.schema.json`](../schemas/maintainer/behavior-regression.schema.json)
- [`schemas/maintainer/invariant.schema.json`](../schemas/maintainer/invariant.schema.json)
- [`schemas/maintainer/unsafe-boundary.schema.json`](../schemas/maintainer/unsafe-boundary.schema.json)
- [`schemas/maintainer/impact-summary.schema.json`](../schemas/maintainer/impact-summary.schema.json)

## 5. Open questions

1. How much pass metadata should be generated automatically versus curated by hand?
2. When should query responses include full transitive impact graphs instead of bounded summaries?
3. When should validation obligations be executable policies rather than descriptive metadata?
