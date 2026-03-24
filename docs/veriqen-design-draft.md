# Veriqen Design Draft

## 1. Purpose

`Veriqen` is a systems programming language and language platform designed for the
post-human-maintenance era.

Its core hypothesis is:

> The limiting factor for future language longevity is not only expressive power or raw
> runtime performance, compile latency, or expressive power, but whether the language can
> be evolved, repaired, optimized, and migrated by machine agents without losing semantic
> integrity.

This pushes the design away from "syntax first" and toward "maintainability of meaning".

## 2. Design Goals

### 2.1 Primary goals

1. **Semantic stability under automated change**
   AI-maintained changes should be forced to preserve meaning, safety, and declared
   compatibility boundaries.
2. **Fast compilation**
   `Veriqen` should preserve a short edit-build-check loop. If the toolchain becomes slow
   to compile ordinary programs, it will lose one of the most practical reasons to adopt
   it over languages with faster feedback cycles.
3. **Practical execution speed**
   `Veriqen` should be able to produce efficient native artifacts for real systems work.
   A GC is acceptable if it improves ergonomics or implementation simplicity, but runtime
   design cannot ignore steady-state performance.
4. **Machine-readable specification**
   The core semantics should exist in a form that automated agents can inspect and reason
   over directly.
5. **Deterministic acceptance pipeline**
   Model output may be probabilistic, but accepted builds, proofs, and release artifacts
   must be reproducible.
6. **Migration-centered evolution**
   The language should evolve by verified translation of programs across versions, not by
   abandoning older code.

### 2.2 Secondary goals

1. Good ergonomics for expert humans.
2. Explicit effect boundaries.
3. Strong tooling for large-scale refactoring.
4. A standard library that favors semantic clarity over API sprawl.

### 2.3 Non-goals

1. Maximizing syntactic cleverness.
2. Allowing unrestricted self-modification of the whole toolchain.
3. Depending on a specific foundation model vendor.
4. Treating natural-language documentation as the only source of truth.

## 3. Core Thesis

Traditional languages are maintained through human institutions: committees, maintainers,
reviewers, migration guides, style conventions, folklore, and informal expertise.

`Veriqen` replaces as much of that folklore as possible with explicit structure:

- a formal core language,
- a typed semantic IR,
- declared compatibility contracts,
- machine-checkable compiler pass invariants,
- AI-readable maintainer documentation,
- machine-queryable maintenance APIs,
- verified migration rules,
- and an AI maintenance loop whose proposals are validated by independent mechanisms.

In other words, `Veriqen` is not only a language. It is:

- a language,
- a compiler,
- a specification oracle,
- a verifier,
- a migration engine,
- a maintainer interface,
- and a governance protocol.

## 4. System Model

The platform is divided into seven layers.

### 4.1 Surface language

Human-facing syntax optimized for readability and explicitness.

Expected traits:

- minimal ambiguity,
- few context-sensitive rules,
- controlled sugar,
- stable formatting behavior,
- declarations that expose effects, ownership, and concurrency structure.

### 4.2 Typed Core IR

The real maintenance target is not plain text but a typed semantic representation.

Requirements:

- normalized binding structure,
- explicit control flow,
- explicit effects,
- explicit ownership or resource discipline,
- source mapping back to the surface language,
- stable identifiers for semantic entities.

### 4.3 Formal specification layer

The core calculus, typing rules, operational semantics, and key metatheorems are captured
in a proof assistant such as Lean.

This layer acts as a constitutional boundary:

- AI may propose implementation changes,
- but the protected semantic contracts live here and are not casually rewritten.

### 4.4 Executable compiler and runtime

A production compiler lowers the typed core IR to native code. The implementation may use
unsafe techniques internally where necessary, but each unsafe boundary must be explicit,
scoped, and testable.

Performance constraints apply here in two directions:

- compilation must stay fast enough that ordinary maintenance and development loops do not
  become materially worse than Go-style feedback cycles,
- and execution must remain fast enough for the language to be credible in systems and
  tooling workloads.

This means `Veriqen` should not treat GC avoidance as a religion, but it also should not
accept architectures that make compilation sluggish by default.

The intended profile split is:

- default native compilation emphasizes fast builds plus only cheap optimization,
- heavier optimization exists, but as an explicit opt-in profile rather than the default
  cost of ordinary development and maintenance.

### 4.5 Verifier and regression system

Every accepted change must be accompanied by enough evidence to answer:

- what changed,
- what should have stayed the same,
- what new obligations were introduced,
- what performance or security tradeoffs moved,
- and how to roll back.

### 4.6 Maintainer interface layer

AI maintainers need a canonical interface to the system, not just source files.

This layer should provide:

- structured explanations of compiler architecture,
- stable identifiers for language constructs and passes,
- machine-readable invariants and contracts,
- dependency and impact graphs,
- change history with semantic classification,
- query endpoints for retrieving this information.

### 4.7 AI maintenance agent layer

AI systems operate here. They do not directly define truth. They propose changes and
supporting evidence against the lower layers.

## 5. Desirable Properties of an AI-Maintained Language

These are the properties `Veriqen` should optimize for from day one.

### 5.1 Hard semantics

The language must minimize hidden behavior.

Desirable traits:

- deterministic evaluation order where practical,
- no undefined behavior in the core language,
- explicit memory and aliasing model,
- explicit concurrency semantics,
- explicit failure semantics.

If a change breaks something, the system should be able to state precisely what was broken.

### 5.2 Structural editability

AI maintenance should operate primarily over semantic structure.

That implies:

- ASTs and IRs are first-class artifacts,
- text diff is not the only change representation,
- refactors can be validated as meaning-preserving transformations,
- syntax is treated partly as a projection of deeper structure.

### 5.3 Self-description

The compiler must expose its own architecture.

Examples:

- each pass declares its inputs, outputs, assumptions, and preserved properties,
- runtime components expose capability and effect metadata,
- the standard library attaches semantic annotations to public APIs,
- performance-sensitive regions are marked explicitly.

### 5.4 Constitutional change boundaries

Not everything should be editable by the same process.

Useful separation:

- frozen semantic kernel,
- changeable optimizer implementation,
- changeable standard library implementation,
- guarded public API contracts,
- explicit compatibility policy,
- auditable release protocol.

### 5.5 Proof-carrying maintenance

A change proposal should contain more than a patch.

Minimum payload:

- code changes,
- rationale,
- affected invariants,
- regression evidence,
- migration impact,
- rollback path.

### 5.6 Deterministic adoption

The system must separate generation from acceptance.

- model output may vary,
- the validation pipeline must not,
- release artifacts must be reproducible,
- accepted semantics must be versioned and stable.

### 5.7 Verified migration

Language evolution should be expressed as a sequence of explicit translations.

An ecosystem survives when:

- old code can be diagnosed automatically,
- migration steps are synthesized or suggested mechanically,
- migrations themselves are testable and, where feasible, formally constrained.

### 5.8 AI legibility

The platform must be understandable to automated maintainers without requiring them to
reverse-engineer intent from prose and incidental code structure.

That implies:

- canonical explainer documents for each subsystem,
- glossary and ontology for semantic concepts,
- stable schemas for querying contracts and invariants,
- reference examples that map surface syntax to semantic IR,
- explicit "how to change this safely" guides for major components.

## 6. Draft Language Principles

### 6.1 Explicit effects

`Veriqen` should avoid making effectful behavior look pure.

Candidate direction:

- effect annotations in function types,
- capability-based access to I/O and other ambient authority,
- effect polymorphism for reusable abstractions.

This helps both humans and maintenance agents reason about change impact.

### 6.2 Resource-aware semantics

The language should have a disciplined model for memory and resource ownership.

Possible options:

- affine or linear ownership,
- region-based resource management,
- explicit escape hatches with narrow `unsafe` scopes.

The exact design is open, but silent aliasing hazards are a poor fit for automated
maintenance.

### 6.3 Predictable concurrency

Concurrency should be designed around analyzable behavior.

Candidate traits:

- structured concurrency,
- typed channels or task scopes,
- explicit isolation or sharing boundaries,
- deterministic submodels where practical.

### 6.4 Capability-oriented standard library

Ambient global authority is hostile to reasoning.

Preferred model:

- I/O, time, randomness, network, and process creation require explicit capabilities,
- effects are visible in the public type of APIs,
- sandboxing hooks are standard, not ad hoc.

### 6.5 Semantic versioning with proofs and migrations

A release is not only a tarball or binary.

It should contain:

- a semantic delta,
- machine-readable migration rules,
- validation reports,
- performance comparisons,
- compatibility classification.

## 7. Toolchain Architecture Sketch

The following architecture is a plausible first version.

1. Parse source to a lossless CST.
2. Elaborate to a typed AST.
3. Lower to a canonical semantic IR.
4. Check IR invariants.
5. Run verified or constrained optimization passes.
6. Lower to a low-level backend IR.
7. Emit native code.
8. Produce proof hints, traces, and migration metadata alongside build artifacts.

The build should optionally emit a maintenance bundle:

- semantic fingerprints,
- API contract summaries,
- effect signatures,
- benchmark baselines,
- compiler decision traces,
- generated regression obligations.

## 8. Role of Lean or Another Proof Assistant

Using Lean for the formal core is strongly aligned with the project.

Recommended role:

- define the core calculus,
- define typing and dynamic semantics,
- prove foundational safety properties,
- specify what compiler passes are allowed to preserve,
- specify migration correctness obligations.

Lean should act as a specification oracle, not necessarily as the entire production
compiler implementation.

This split is important:

- the proof layer defines the constitutional boundary,
- the production compiler optimizes for speed and practicality,
- the maintenance system must show that its changes respect the proof-backed contracts.

## 9. Governance Model

The "self-maintained" claim is only credible with a governance design.

### 9.1 Human role

Humans should retain authority over:

- the semantic constitution,
- trust boundary definitions,
- compatibility policy,
- admission criteria for automated changes,
- ecosystem social contracts.

### 9.2 AI role

AI systems may:

- propose compiler and library changes,
- generate migrations,
- synthesize regression tests,
- identify specification gaps,
- optimize implementations under declared constraints.

AI systems should not silently change the constitutional layer without a higher review tier.

### 9.3 Release gates

Each release should pass independent gates:

1. semantic checks,
2. proof or proof-obligation checks,
3. compatibility classification,
4. benchmark regression checks,
5. security policy checks,
6. staged rollout checks.

## 10. Security Model

AI maintenance expands the attack surface, so `Veriqen` should assume hostile inputs.

Required defenses:

- signed release and artifact provenance,
- isolated execution for maintenance agents,
- training/test data contamination checks where applicable,
- restricted mutation rights for compiler components,
- staged rollout and automatic rollback,
- auditable supply-chain metadata.

## 11. Ecosystem Design Consequences

An AI-maintained language should shape its package ecosystem accordingly.

Suggested package metadata:

- effect summary,
- capability requirements,
- public semantic contracts,
- migration compatibility declarations,
- benchmark expectations,
- unsafe surface inventory.

Packages that expose cleaner semantics should become easier for agents to maintain well.

## 12. Maintainer-Facing Documentation and APIs

This is a first-class design requirement, not project hygiene.

`Veriqen` should assume that some contributors are AI systems operating through retrieval,
tool use, or structured queries. They need documents and APIs designed for maintenance.

### 12.1 Documentation classes

The project should maintain at least five canonical document types.

1. **Constitution docs**
   The frozen semantic commitments, trust boundaries, and compatibility policy.
2. **Subsystem explainers**
   One explainer per major component: parser, elaborator, IR, optimizer, backend, runtime,
   migration engine, release gate.
3. **Change playbooks**
   "If you modify X, you must re-check Y and regenerate Z" style maintenance guidance.
4. **Semantic mapping notes**
   Examples that connect source syntax, typed AST, semantic IR, generated code, and proof
   obligations.
5. **Failure catalogs**
   Known bug classes, regressions, unsafe edges, and typical repair strategies.

These documents should prefer:

- controlled terminology,
- explicit preconditions and postconditions,
- stable section identifiers,
- examples paired with machine-readable artifacts,
- minimal dependence on tacit team lore.

### 12.2 Maintainer API

The toolchain should expose a structured API for maintenance agents.

Candidate capabilities:

- `get_semantic_entity(id)`:
  retrieve the definition, invariants, and references for a language or compiler entity.
- `get_pass_contract(pass_id)`:
  retrieve a compiler pass's input assumptions, output guarantees, and validation steps.
- `impact_analysis(change_set)`:
  estimate affected invariants, tests, packages, migrations, and benchmark suites.
- `list_unsafe_boundaries()`:
  enumerate unsafe regions and their stated justification.
- `get_release_obligations(version_delta)`:
  return proof, migration, compatibility, and benchmark tasks needed for a release.
- `trace_source_to_ir(location)`:
  connect a source fragment to elaborated and lowered representations.

### 12.3 Dual representation rule

Every important maintenance fact should ideally exist in two forms:

- a human-readable explanation,
- and a machine-queryable representation.

If a fact exists only in a meeting note or only in informal prose, it is not truly part of
the AI-maintainable system.

## 13. Draft Syntax Direction

Syntax should serve clarity, not novelty.

Tentative preferences:

- expression-oriented where useful,
- declarations with explicit effects and result types,
- `unsafe` blocks visibly delimited,
- lightweight traits/interfaces,
- structured modules,
- source files using the `.veri` extension,
- compiler-visible documentation comments for semantic intent.

Illustrative pseudo-syntax:

```veriqen
capability Fs
capability Clock

effect Io
effect Time

fn read_config(path: Path) -> Result<Config, IoError>
  uses [Fs]
  effects [Io]

fn main() -> Result<Unit, AppError>
  uses [Fs, Clock]
  effects [Io, Time] {
  let config = read_config("./app.conf")?;
  let started = now()?;
  run(config, started)
}
```

The exact syntax matters less than the fact that effectful authority is explicit.

## 14. Minimal Semantic Kernel Proposal

If the project needs a sharply scoped first milestone, start here:

- first-order functions plus parametric polymorphism,
- algebraic data types,
- pattern matching,
- explicit effects,
- disciplined ownership model,
- no macros in v0,
- no inheritance,
- limited and explicit `unsafe`,
- deterministic build semantics.

This keeps the constitutional core small enough to formalize.

## 15. Roadmap Sketch

### Phase 0: Constitution

- define the project charter,
- define non-negotiable semantic invariants,
- choose proof assistant strategy,
- define the trust boundary,
- define the maintainer documentation schema,
- define the maintainer API schema.

### Phase 1: Core language

- formalize the kernel,
- implement parser and elaborator,
- define semantic IR,
- build an interpreter or reference evaluator.

### Phase 2: Native backend

- lower the IR to a backend such as LLVM, Cranelift, or a custom path,
- define backend correctness obligations,
- measure performance envelopes.

### Phase 3: Maintenance loop

- encode compiler pass metadata,
- synthesize automated regression bundles,
- implement migration generation,
- add release gate automation,
- expose maintainer query APIs.

### Phase 4: Ecosystem

- standard library constitution,
- package metadata requirements,
- compatibility/migration registry,
- trust and provenance infrastructure,
- package-level maintainer metadata and explainer standards.

## 16. Open Questions

These are the most important unresolved issues.

1. How small can the formal kernel remain without crippling ergonomics?
2. Should ownership be affine, linear, borrow-based, or region-based?
3. How much of the optimizer should be formally constrained versus empirically tested?
4. What is the right boundary between proof-carrying and benchmark-carrying maintenance?
5. Should migrations target source text, typed AST, semantic IR, or all three?
6. How should package-level semantic contracts be expressed so that they are both useful
   and maintainable?
7. What counts as a constitution-level change, and how is it ratified?
8. What should the minimum maintainer API be for an AI contributor to operate safely?
9. How much maintainer documentation can be generated versus handwritten?

## 17. First Concrete Deliverables

If this repository grows from concept to implementation, the best next artifacts would be:

1. a short charter document,
2. a core calculus note,
3. a typed IR schema,
4. a release-gate design note,
5. a migration model note,
6. a standard library philosophy note,
7. a maintainer API note,
8. a maintainer documentation schema note.

Those documents would turn the idea from a vision into an executable research program.
