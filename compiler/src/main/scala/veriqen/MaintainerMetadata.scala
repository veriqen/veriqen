package veriqen

object MaintainerMetadata:
  final case class ValidationRecord(
      id: String,
      validationKind: String,
      summary: String,
      checkedBy: List[String],
      satisfiedWhen: List[String],
      typicalFailureModes: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("validation"),
        "validation_id" -> Json.str(id),
        "validation_kind" -> Json.str(validationKind),
        "summary" -> Json.str(summary),
        "checked_by" -> Json.arr(checkedBy.map(Json.str)*),
        "satisfied_when" -> Json.arr(satisfiedWhen.map(Json.str)*),
        "typical_failure_modes" -> Json.arr(typicalFailureModes.map(Json.str)*)
      )

  final case class InvariantRecord(
      id: String,
      subsystem: String,
      summary: String,
      checkedBy: List[String],
      relatedPasses: List[String],
      relatedEntities: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("invariant"),
        "invariant_id" -> Json.str(id),
        "subsystem" -> Json.str(subsystem),
        "summary" -> Json.str(summary),
        "checked_by" -> Json.arr(checkedBy.map(Json.str)*),
        "related_passes" -> Json.arr(relatedPasses.map(Json.str)*),
        "related_entities" -> Json.arr(relatedEntities.map(Json.str)*)
      )

  final case class EntityRecord(
      id: String,
      entityKind: String,
      subsystem: String,
      summary: String,
      sourceOfTruth: String,
      effects: List[String],
      relatedInvariants: List[String],
      relatedPasses: List[String],
      unsafeBoundaries: List[String],
      requiredValidations: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("entity"),
        "entity_id" -> Json.str(id),
        "entity_kind" -> Json.str(entityKind),
        "subsystem" -> Json.str(subsystem),
        "summary" -> Json.str(summary),
        "source_of_truth" -> Json.str(sourceOfTruth),
        "effects" -> Json.arr(effects.map(Json.str)*),
        "related_invariants" -> Json.arr(relatedInvariants.map(Json.str)*),
        "related_passes" -> Json.arr(relatedPasses.map(Json.str)*),
        "unsafe_boundaries" -> Json.arr(unsafeBoundaries.map(Json.str)*),
        "required_validations" -> Json.arr(requiredValidations.map(Json.str)*)
      )

  final case class PassContractRecord(
      id: String,
      subsystem: String,
      summary: String,
      inputs: List[String],
      outputs: List[String],
      guarantees: List[String],
      invariants: List[String],
      requiredRegressions: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("pass-contract"),
        "pass_id" -> Json.str(id),
        "subsystem" -> Json.str(subsystem),
        "summary" -> Json.str(summary),
        "inputs" -> Json.arr(inputs.map(Json.str)*),
        "outputs" -> Json.arr(outputs.map(Json.str)*),
        "guarantees" -> Json.arr(guarantees.map(Json.str)*),
        "invariants" -> Json.arr(invariants.map(Json.str)*),
        "required_regressions" -> Json.arr(requiredRegressions.map(Json.str)*)
      )

  final case class UnsafeBoundaryRecord(
      id: String,
      subsystem: String,
      boundaryKind: String,
      summary: String,
      risks: List[String],
      containedByInvariants: List[String],
      requiredValidations: List[String],
      relatedEntities: List[String],
      relatedPasses: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("unsafe-boundary"),
        "boundary_id" -> Json.str(id),
        "subsystem" -> Json.str(subsystem),
        "boundary_kind" -> Json.str(boundaryKind),
        "summary" -> Json.str(summary),
        "risks" -> Json.arr(risks.map(Json.str)*),
        "contained_by_invariants" -> Json.arr(containedByInvariants.map(Json.str)*),
        "required_validations" -> Json.arr(requiredValidations.map(Json.str)*),
        "related_entities" -> Json.arr(relatedEntities.map(Json.str)*),
        "related_passes" -> Json.arr(relatedPasses.map(Json.str)*)
      )

  private val validationRecords: Map[String, ValidationRecord] =
    List(
      ValidationRecord(
        id = "typecheck",
        validationKind = "automated",
        summary = "Re-run parsing, signature collection, typechecking, and effect checking for the affected workspace.",
        checkedBy = List(
          "parser.parse-module",
          "checker.collect-signatures",
          "checker.typecheck-module",
          "checker.effect-check"
        ),
        satisfiedWhen = List("all touched `.veri` modules compile without checker or effect errors"),
        typicalFailureModes = List("type mismatch", "unknown constructor", "undeclared effect")
      ),
      ValidationRecord(
        id = "manual-review",
        validationKind = "human-policy",
        summary = "A maintainer must choose or confirm a policy value rather than letting automation invent one.",
        checkedBy = List("human-review"),
        satisfiedWhen = List("all review sites and manual actions are explicitly resolved"),
        typicalFailureModes = List("pending review site", "unapproved manual action")
      ),
      ValidationRecord(
        id = "package-graph-check",
        validationKind = "workspace-policy",
        summary = "The workspace declares package-graph migration policy strongly enough that declared package dependencies are either upgraded to the target release or explicitly admitted by staged rollout policy.",
        checkedBy = List("migration.validate"),
        satisfiedWhen = List("workspace migration policy is declared and every declared package dependency is either on the target toolchain or explicitly covered by mixed-version policy"),
        typicalFailureModes = List("missing migration policy", "dependency package has not been upgraded", "staged rollout policy still ambiguous")
      ),
      ValidationRecord(
        id = "workspace-migration-policy",
        validationKind = "workspace-check",
        summary = "Concrete package-graph check that verifies `veriqen-workspace.json` declares a migration policy and that the current package dependency graph is acceptable for the target release.",
        checkedBy = List("migration.validate"),
        satisfiedWhen = List("workspace manifest contains `migration_policy` with an allowed value and any declared package dependencies satisfy target-release coordination"),
        typicalFailureModes = List("missing migration policy", "invalid migration policy value", "dependency package is still on a different toolchain without staged allowance")
      ),
      ValidationRecord(
        id = "compile-latency-check",
        validationKind = "performance-budget",
        summary = "Benchmark results confirm the current interpreter-first maintenance loop stays fast enough for iterative development and preserves a Go-like feedback loop for the benchmarked bootstrap scale classes.",
        checkedBy = List("benchmark.performance-envelope"),
        satisfiedWhen = List(
          "the current backend remains within the compile-latency budget on the reference benchmark suite"
        ),
        typicalFailureModes = List(
          "current backend regresses beyond compile budget",
          "backend selection or execution mode adds avoidable latency to the maintenance loop",
          "cold-start overhead dominates the edit-build-check loop"
        )
      ),
      ValidationRecord(
        id = "runtime-envelope-check",
        validationKind = "performance-budget",
        summary = "Benchmark results confirm the current execution backend remains within the practical bootstrap runtime envelope while future native-backend targets stay explicitly aspirational.",
        checkedBy = List("benchmark.performance-envelope"),
        satisfiedWhen = List("the current benchmark backend reports runtime metrics for the benchmark suite without overstating native availability"),
        typicalFailureModes = List("runtime regressions in the current backend", "performance metadata claims native guarantees that the implementation does not yet provide")
      )
    ).map(record => record.id -> record).toMap

  private val invariantRecords: Map[String, InvariantRecord] =
    List(
      InvariantRecord(
        id = "parse.brace-structured-syntax",
        subsystem = "parser",
        summary = "Bootstrap Veriqen source is parsed with explicit brace-delimited structure and stable spans.",
        checkedBy = List("parser.parse-module"),
        relatedPasses = List("parser.parse-module"),
        relatedEntities = Nil
      ),
      InvariantRecord(
        id = "syntax.model-disambiguation-visible",
        subsystem = "surface-syntax",
        summary = "Canonical Veriqen surface forms remain distinguishable from adjacent Scala-, Kotlin-, and Rust-like languages through stable always-on markers.",
        checkedBy = List("parser.parse-module", "docs.syntax-distinctiveness"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        relatedEntities = List(
          SyntaxPolicy.FunctionKeywordEntityId,
          SourceMigration.CanonicalEffectKeywordEntityId,
          "syntax::module-use-keyword",
          "syntax::model-disambiguation-markers"
        )
      ),
      InvariantRecord(
        id = "module.direct-imports-explicit",
        subsystem = "module-system",
        summary = "Bootstrap module dependencies remain explicit through direct `use <module>` declarations rather than implicit search or Scala-style import surfaces.",
        checkedBy = List("parser.parse-module", "driver.load-module-graph", "checker.collect-signatures"),
        relatedPasses = List("parser.parse-module", "checker.collect-signatures"),
        relatedEntities = List("syntax::module-use-keyword")
      ),
      InvariantRecord(
        id = "type.top-level-contracts-explicit",
        subsystem = "checker",
        summary = "Top-level function signatures remain explicit while local bindings can still be inferred.",
        checkedBy = List("checker.typecheck-module"),
        relatedPasses = List("checker.collect-signatures", "checker.typecheck-module"),
        relatedEntities = Nil
      ),
      InvariantRecord(
        id = "effect.declared-effects-visible",
        subsystem = "checker",
        summary = "Declared public effects remain visible and undeclared inferred effects are rejected.",
        checkedBy = List("checker.effect-check"),
        relatedPasses = List("checker.typecheck-module", "checker.effect-check"),
        relatedEntities = Nil
      ),
      InvariantRecord(
        id = SyntaxPolicy.FunctionKeywordInvariantId,
        subsystem = "parser",
        summary = "Function declarations use the canonical `fn` keyword, and legacy `def` declarations remain machine-identifiable migration inputs rather than silently accepted parser surface.",
        checkedBy = List("parser.parse-module", "migration.apply"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        relatedEntities = List(SyntaxPolicy.LegacyFunctionKeywordEntityId, SyntaxPolicy.FunctionKeywordEntityId)
      ),
      InvariantRecord(
        id = "parse.effect-clause-keyword-canonical",
        subsystem = "parser",
        summary = "Function effect clauses use the canonical `effects` keyword in bootstrap surface syntax.",
        checkedBy = List("parser.parse-module", "migration.apply"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        relatedEntities = List(SourceMigration.LegacyEffectKeywordEntityId, SourceMigration.CanonicalEffectKeywordEntityId)
      ),
      InvariantRecord(
        id = "migration.review-sites-explicit",
        subsystem = "migration",
        summary = "Review-required migration obligations are never silently auto-applied.",
        checkedBy = List("migration.plan", "migration.apply", "migration.validate"),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate"),
        relatedEntities = List("workspace::migration-policy", "workspace::mixed-version-policy")
      ),
      InvariantRecord(
        id = "migration.plan-assumptions-replay-safe",
        subsystem = "migration",
        summary = "Migration plans record workspace and source-state assumptions and reject incompatible replay with a precise mismatch.",
        checkedBy = List("migration.plan", "migration.apply", "migration.validate"),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate"),
        relatedEntities = List(
          SourceMigration.LegacyEffectKeywordEntityId,
          SyntaxPolicy.LegacyFunctionKeywordEntityId,
          "workspace::toolchain-version-pin",
          "workspace::migration-policy",
          "workspace::mixed-version-policy"
        )
      ),
      InvariantRecord(
        id = "performance.compile-feedback-loop",
        subsystem = "performance",
        summary = "Current compile latency remains low enough that the edit-build-check loop stays credible against Go-like feedback loops for the benchmarked bootstrap scale classes.",
        checkedBy = List("benchmark.performance-envelope", "docs.performance-envelope"),
        relatedPasses = List("benchmark.performance-envelope"),
        relatedEntities = List("toolchain::compile-latency-budget")
      ),
      InvariantRecord(
        id = "performance.native-defaults-fast",
        subsystem = "performance",
        summary = "Performance metadata stays honest about the current interpreter-first backend while preserving the long-term policy that future native defaults should stay fast-first and heavier optimization should remain opt-in.",
        checkedBy = List("benchmark.performance-envelope", "docs.performance-envelope"),
        relatedPasses = List("benchmark.performance-envelope"),
        relatedEntities = List("toolchain::compile-latency-budget", "runtime::execution-envelope")
      )
    ).map(record => record.id -> record).toMap

  private val passContractRecords: Map[String, PassContractRecord] =
    List(
      PassContractRecord(
        id = "parser.parse-module",
        subsystem = "parser",
        summary = "Parses `.veri` source into a module AST with stable source spans.",
        inputs = List("source-text"),
        outputs = List("module-ast"),
        guarantees = List(
          "brace-delimited syntax is parsed deterministically",
          "canonical `fn` declarations stay distinguishable from nearby Scala-family syntax",
          "legacy `def` declarations fail with a stable machine-readable diagnostic until a registered source migration rewrites them",
          "direct module dependencies are surfaced as explicit `use` declarations",
          "all AST nodes retain source spans for diagnostics and inspection"
        ),
        invariants = List("parse.brace-structured-syntax", SyntaxPolicy.FunctionKeywordInvariantId, "syntax.model-disambiguation-visible", "module.direct-imports-explicit"),
        requiredRegressions = List("parser/brace-module", "parser/fn-declaration", "parser/match-expr", "parser/use-declaration")
      ),
      PassContractRecord(
        id = "driver.load-module-graph",
        subsystem = "module-system",
        summary = "Loads the explicit sibling-module graph induced by `use` declarations before checker passes run.",
        inputs = List("entry-module-path", "source-text"),
        outputs = List("module-graph"),
        guarantees = List(
          "missing imported sibling modules are rejected with machine-readable diagnostics",
          "import cycles are rejected before checker passes assume a stable module graph",
          "loaded module names remain unique within the current compilation graph"
        ),
        invariants = List("module.direct-imports-explicit"),
        requiredRegressions = List("driver/import-not-found", "driver/import-cycle")
      ),
      PassContractRecord(
        id = "checker.collect-signatures",
        subsystem = "checker",
        summary = "Collects top-level enum, constructor, value, and function signatures before expression checking.",
        inputs = List("module-ast"),
        outputs = List("signature-environment"),
        guarantees = List(
          "top-level duplicate names are rejected before later passes run",
          "constructor names share one explicit term namespace with top-level values and functions inside a module",
          "stable entity ids exist for top-level language constructs"
        ),
        invariants = List("type.top-level-contracts-explicit"),
        requiredRegressions = List("checker/duplicate-top-level", "checker/top-level-term-namespace")
      ),
      PassContractRecord(
        id = "checker.typecheck-module",
        subsystem = "checker",
        summary = "Checks expressions against HM+ADT rules and elaborates them to typed core.",
        inputs = List("module-ast", "signature-environment"),
        outputs = List("typed-core"),
        guarantees = List(
          "typed expressions are normalized after type inference",
          "constructor and branch usage is checked against known ADT signatures",
          "basic match exhaustiveness and unreachable-case checks reject obviously dead branches",
          "open-domain matches require a top-level catch-all when bootstrap exhaustiveness cannot close the pattern space",
          "local binder conflicts are rejected so name resolution stays explicit across parameters, blocks, and patterns",
          "imported term-name conflicts are rejected so cross-module value/function/constructor resolution stays explicit"
        ),
        invariants = List("type.top-level-contracts-explicit"),
        requiredRegressions = List(
          "checker/polymorphic-def",
          "checker/match-branch-types",
          "checker/match-exhaustiveness",
          "checker/match-reachability",
          "checker/match-open-domain",
          "checker/local-binder-conflicts",
          "checker/import-term-conflicts"
        )
      ),
      PassContractRecord(
        id = "checker.effect-check",
        subsystem = "checker",
        summary = "Validates that inferred effects remain within each definition's declared effect set.",
        inputs = List("typed-core"),
        outputs = List("effect-checked-typed-core"),
        guarantees = List(
          "undeclared inferred effects are rejected",
          "effect summaries remain available for maintainer inspection"
        ),
        invariants = List("effect.declared-effects-visible"),
        requiredRegressions = List("effects/undeclared-effect", "effects/io-main")
      ),
      PassContractRecord(
        id = "migration.plan",
        subsystem = "migration",
        summary = "Builds a replay-safe migration plan from release metadata and current workspace plus source state.",
        inputs = List("release-pair", "workspace-manifest", "workspace-sources"),
        outputs = List("migration-plan"),
        guarantees = List(
          "workspace assumptions are embedded in the plan",
          "source fingerprints and allowed deterministic post-action hashes are embedded in the plan for every registered source rewrite",
          "review-required obligations remain explicit"
        ),
        invariants = List("migration.review-sites-explicit", "migration.plan-assumptions-replay-safe"),
        requiredRegressions = List("migration/plan-state-capture", "migration/review-sites")
      ),
      PassContractRecord(
        id = "migration.apply",
        subsystem = "migration",
        summary = "Applies deterministic migration actions while preserving replay safety.",
        inputs = List("migration-plan", "workspace-manifest"),
        outputs = List("migration-report", "updated-workspace-manifest"),
        guarantees = List(
          "registered automatic actions can be replayed safely",
          "already satisfied plans produce a structured no-op result"
        ),
        invariants = List("migration.review-sites-explicit", "migration.plan-assumptions-replay-safe"),
        requiredRegressions = List("migration/noop-reapply", "migration/automatic-manifest-update")
      ),
      PassContractRecord(
        id = "migration.validate",
        subsystem = "migration",
        summary = "Validates a migration plan against current workspace state and configured strictness.",
        inputs = List("migration-plan", "workspace-manifest", "workspace-sources"),
        outputs = List("migration-report"),
        guarantees = List(
          "validation never mutates workspace state",
          "plan drift is rejected before success is reported"
        ),
        invariants = List("migration.plan-assumptions-replay-safe"),
        requiredRegressions = List("migration/strict-validation", "migration/plan-mismatch")
      ),
      PassContractRecord(
        id = "benchmark.performance-envelope",
        subsystem = "performance",
        summary = "Measures compile-latency and execution envelopes for the current backend while preserving explicit room for future native profiles in the same report shape.",
        inputs = List("benchmark-workloads", "toolchain-profile", "reference-hardware-class"),
        outputs = List("performance-report"),
        guarantees = List(
          "the report names the active backend kind explicitly",
          "compile latency and runtime measurements stay tied to explicit benchmark workloads"
        ),
        invariants = List("performance.compile-feedback-loop", "performance.native-defaults-fast"),
        requiredRegressions = List("performance/default-compile-latency", "performance/native-runtime-envelope")
      )
    ).map(record => record.id -> record).toMap

  private val entityRecords: Map[String, EntityRecord] =
    List(
      EntityRecord(
        id = SourceMigration.LegacyEffectKeywordEntityId,
        entityKind = "syntax",
        subsystem = "parser",
        summary = "Legacy surface keyword form for effect clauses that should be rewritten to the canonical `effects` clause before parsing.",
        sourceOfTruth = "surface syntax + migration registry",
        effects = Nil,
        relatedInvariants = List("parse.brace-structured-syntax", "parse.effect-clause-keyword-canonical"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = SourceMigration.CanonicalEffectKeywordEntityId,
        entityKind = "syntax",
        subsystem = "parser",
        summary = "Canonical effect-clause keyword for bootstrap Veriqen signatures. Function effect clauses use `effects [...]` rather than the legacy `effect [...]` surface.",
        sourceOfTruth = "surface syntax + parser + migration registry",
        effects = Nil,
        relatedInvariants = List("parse.effect-clause-keyword-canonical", "syntax.model-disambiguation-visible"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = SyntaxPolicy.LegacyFunctionKeywordEntityId,
        entityKind = "syntax",
        subsystem = "parser",
        summary = "Legacy surface keyword form for function declarations. `def` declarations are rejected by the parser and should be rewritten to canonical `fn` declarations before validation.",
        sourceOfTruth = "surface syntax + parser diagnostic + migration registry",
        effects = Nil,
        relatedInvariants = List("parse.brace-structured-syntax", SyntaxPolicy.FunctionKeywordInvariantId),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = SyntaxPolicy.FunctionKeywordEntityId,
        entityKind = "syntax",
        subsystem = "parser",
        summary = "Canonical Veriqen function declarations use the `fn` keyword in brace-bodied forms such as `fn main(): Int { ... }`; legacy surface `def` syntax is rejected by the parser.",
        sourceOfTruth = "surface syntax + parser + examples",
        effects = Nil,
        relatedInvariants = List("parse.brace-structured-syntax", SyntaxPolicy.FunctionKeywordInvariantId, "syntax.model-disambiguation-visible"),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = "syntax::module-use-keyword",
        entityKind = "syntax",
        subsystem = "module-system",
        summary = "Canonical direct-import keyword for bootstrap Veriqen modules. `use helper` loads a sibling module without drifting into Scala-style `import` habits or implicit import surfaces.",
        sourceOfTruth = "surface syntax + parser + driver + examples",
        effects = Nil,
        relatedInvariants = List("syntax.model-disambiguation-visible", "module.direct-imports-explicit"),
        relatedPasses = List("parser.parse-module", "checker.collect-signatures"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = "syntax::model-disambiguation-markers",
        entityKind = "syntax",
        subsystem = "surface-syntax",
        summary = "Veriqen keeps nearby-language familiarity while using always-on markers such as `.veri`, canonical `fn` declarations, explicit `use` imports, and explicit `effects [...]` clauses to avoid silent fallback into Scala, Kotlin, or Rust mode.",
        sourceOfTruth = "syntax-distinctiveness policy + parser + examples",
        effects = Nil,
        relatedInvariants = List(
          "syntax.model-disambiguation-visible",
          "module.direct-imports-explicit",
          "parse.effect-clause-keyword-canonical"
        ),
        relatedPasses = List("parser.parse-module", "migration.apply"),
        unsafeBoundaries = Nil,
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = "workspace::toolchain-version-pin",
        entityKind = "workspace",
        subsystem = "migration",
        summary = "Workspace-level toolchain pin used to keep migration and validation bound to an explicit Veriqen release.",
        sourceOfTruth = "workspace-manifest + release-registry",
        effects = Nil,
        relatedInvariants = List("migration.plan-assumptions-replay-safe"),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate"),
        unsafeBoundaries = List("boundary::workspace-manifest-filesystem"),
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = "workspace::migration-policy",
        entityKind = "workspace",
        subsystem = "migration",
        summary = "Workspace review policy that determines how migration-required changes are approved and gated.",
        sourceOfTruth = "workspace-manifest + release-registry",
        effects = Nil,
        relatedInvariants = List("migration.review-sites-explicit", "migration.plan-assumptions-replay-safe"),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate"),
        unsafeBoundaries = List("boundary::workspace-manifest-filesystem", "boundary::maintainer-policy-handoff"),
        requiredValidations = List("manual-review", "package-graph-check")
      ),
      EntityRecord(
        id = "workspace::mixed-version-policy",
        entityKind = "workspace",
        subsystem = "migration",
        summary = "Workspace policy that governs whether staged mixed-version rollouts are forbidden or explicitly allowed.",
        sourceOfTruth = "workspace-manifest + release-registry",
        effects = Nil,
        relatedInvariants = List("migration.review-sites-explicit", "migration.plan-assumptions-replay-safe"),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate"),
        unsafeBoundaries = List("boundary::workspace-manifest-filesystem", "boundary::maintainer-policy-handoff"),
        requiredValidations = List("manual-review")
      ),
      EntityRecord(
        id = "package::manifest",
        entityKind = "package",
        subsystem = "ecosystem",
        summary = "Package-level manifest that declares package identity, version, and direct dependency edges for dependency-aware maintenance.",
        sourceOfTruth = "package-manifest",
        effects = Nil,
        relatedInvariants = List("migration.plan-assumptions-replay-safe"),
        relatedPasses = List("migration.validate", "query.package"),
        unsafeBoundaries = Nil,
        requiredValidations = List("package-graph-check")
      ),
      EntityRecord(
        id = "package::dependency-graph",
        entityKind = "package",
        subsystem = "ecosystem",
        summary = "Direct package dependency graph used to decide whether a workspace can advance to a target release immediately or only through staged rollout.",
        sourceOfTruth = "package-manifest + workspace-manifest",
        effects = Nil,
        relatedInvariants = List("migration.review-sites-explicit", "migration.plan-assumptions-replay-safe"),
        relatedPasses = List("migration.status", "migration.validate", "query.package", "query.release-gate"),
        unsafeBoundaries = List("boundary::workspace-manifest-filesystem"),
        requiredValidations = List("package-graph-check")
      ),
      EntityRecord(
        id = "toolchain::compile-latency-budget",
        entityKind = "performance-budget",
        subsystem = "toolchain",
        summary = "Current fast-compilation envelope for the interpreter-first bootstrap backend. Veriqen should stay fast enough for iterative development now, while future native defaults remain a stated target rather than an implicit promise.",
        sourceOfTruth = "performance envelope policy + benchmark reports",
        effects = Nil,
        relatedInvariants = List("performance.compile-feedback-loop", "performance.native-defaults-fast"),
        relatedPasses = List("benchmark.performance-envelope"),
        unsafeBoundaries = Nil,
        requiredValidations = List("compile-latency-check")
      ),
      EntityRecord(
        id = "runtime::execution-envelope",
        entityKind = "performance-budget",
        subsystem = "runtime",
        summary = "Practical execution-speed envelope for the current bootstrap backend. Runtime reports must stay honest about the interpreter-first implementation while keeping the future native fast-default / opt-in-optimization policy visible.",
        sourceOfTruth = "performance envelope policy + benchmark reports",
        effects = Nil,
        relatedInvariants = List("performance.native-defaults-fast"),
        relatedPasses = List("benchmark.performance-envelope"),
        unsafeBoundaries = Nil,
        requiredValidations = List("runtime-envelope-check")
      ),
      EntityRecord(
        id = "builtin::printInt",
        entityKind = "builtin",
        subsystem = "runtime",
        summary = "Bootstrap observable output primitive that writes an integer to the runtime output stream.",
        sourceOfTruth = "checker builtins + interpreter runtime",
        effects = List("Io"),
        relatedInvariants = List("effect.declared-effects-visible"),
        relatedPasses = List("checker.effect-check"),
        unsafeBoundaries = List("boundary::runtime-io-output"),
        requiredValidations = List("typecheck")
      ),
      EntityRecord(
        id = "effect::Io",
        entityKind = "effect",
        subsystem = "checker",
        summary = "Bootstrap named effect used to surface observable I/O in public contracts and typed-core summaries.",
        sourceOfTruth = "surface signatures + checker + runtime",
        effects = Nil,
        relatedInvariants = List("effect.declared-effects-visible"),
        relatedPasses = List("checker.effect-check"),
        unsafeBoundaries = List("boundary::runtime-io-output"),
        requiredValidations = List("typecheck")
      )
    ).map(record => record.id -> record).toMap

  private val unsafeBoundaryRecords: Map[String, UnsafeBoundaryRecord] =
    List(
      UnsafeBoundaryRecord(
        id = "boundary::runtime-io-output",
        subsystem = "runtime",
        boundaryKind = "observable-io",
        summary = "Effectful output crosses from typed-core evaluation into observable runtime output through bootstrap builtins.",
        risks = List(
          "observable behavior can drift if builtins are changed without explicit effect tracking",
          "future I/O expansion could bypass declared effects if runtime and checker metadata diverge"
        ),
        containedByInvariants = List("effect.declared-effects-visible"),
        requiredValidations = List("typecheck"),
        relatedEntities = List("builtin::printInt", "effect::Io"),
        relatedPasses = List("checker.effect-check")
      ),
      UnsafeBoundaryRecord(
        id = "boundary::workspace-manifest-filesystem",
        subsystem = "migration",
        boundaryKind = "filesystem",
        summary = "Migration state persists to `veriqen-workspace.json`, so replay safety depends on explicit manifest I/O contracts.",
        risks = List(
          "automation can drift if manifest reads and writes are not tied to recorded workspace assumptions",
          "policy fields can be misreported if file-system state changes outside the migration protocol"
        ),
        containedByInvariants = List("migration.plan-assumptions-replay-safe", "migration.review-sites-explicit"),
        requiredValidations = List("manual-review", "package-graph-check"),
        relatedEntities = List(
          "workspace::toolchain-version-pin",
          "workspace::migration-policy",
          "workspace::mixed-version-policy"
        ),
        relatedPasses = List("migration.plan", "migration.apply", "migration.validate")
      ),
      UnsafeBoundaryRecord(
        id = "boundary::maintainer-policy-handoff",
        subsystem = "migration",
        boundaryKind = "human-policy",
        summary = "Review sites and blocked actions are explicit governance handoff points where automation must stop and surface a choice.",
        risks = List(
          "auto-resolving policy choices would collapse governance into uncontrolled automation",
          "release readiness becomes misleading if review completion is inferred instead of recorded"
        ),
        containedByInvariants = List("migration.review-sites-explicit"),
        requiredValidations = List("manual-review"),
        relatedEntities = List("workspace::migration-policy", "workspace::mixed-version-policy"),
        relatedPasses = List("migration.plan", "migration.validate")
      )
    ).map(record => record.id -> record).toMap

  def validation(id: String): Either[VeriqenError, Json] =
    validationRecords
      .get(id)
      .map(_.toJson)
      .toRight(maintainerError("maintainer.unknown-validation", s"Unknown validation '$id'"))

  def invariant(id: String): Either[VeriqenError, Json] =
    invariantRecords
      .get(id)
      .map(_.toJson)
      .toRight(maintainerError("maintainer.unknown-invariant", s"Unknown invariant '$id'"))

  def entity(id: String): Either[VeriqenError, Json] =
    entityRecords
      .get(id)
      .map(_.toJson)
      .toRight(maintainerError("maintainer.unknown-entity", s"Unknown maintainer entity '$id'"))

  def passContract(id: String): Either[VeriqenError, Json] =
    passContractRecords
      .get(id)
      .map(_.toJson)
      .toRight(maintainerError("maintainer.unknown-pass-contract", s"Unknown pass contract '$id'"))

  def unsafeBoundary(id: String): Either[VeriqenError, Json] =
    unsafeBoundaryRecords
      .get(id)
      .map(_.toJson)
      .toRight(maintainerError("maintainer.unknown-unsafe-boundary", s"Unknown unsafe boundary '$id'"))

  def entityRecord(id: String): Option[EntityRecord] =
    entityRecords.get(id)

  def passContractsFor(ids: List[String]): List[PassContractRecord] =
    ids.flatMap(passContractRecords.get)

  def validationsFor(ids: List[String]): List[ValidationRecord] =
    ids.flatMap(validationRecords.get)

  def validateValidationIds(ids: List[String]): Either[VeriqenError, List[ValidationRecord]] =
    ids.foldLeft[Either[VeriqenError, List[ValidationRecord]]](Right(Nil)) {
      case (Right(acc), id) =>
        validationRecords
          .get(id)
          .toRight(maintainerError("maintainer.unknown-validation", s"Unknown validation '$id'"))
          .map(acc :+ _)
      case (left @ Left(_), _) =>
        left
    }

  def validateInvariantIds(ids: List[String]): Either[VeriqenError, List[InvariantRecord]] =
    ids.foldLeft[Either[VeriqenError, List[InvariantRecord]]](Right(Nil)) {
      case (Right(acc), id) =>
        invariantRecords
          .get(id)
          .toRight(maintainerError("maintainer.unknown-invariant", s"Unknown invariant '$id'"))
          .map(acc :+ _)
      case (left @ Left(_), _) =>
        left
    }

  def validateEntityIds(ids: List[String]): Either[VeriqenError, List[EntityRecord]] =
    ids.foldLeft[Either[VeriqenError, List[EntityRecord]]](Right(Nil)) {
      case (Right(acc), id) =>
        entityRecords
          .get(id)
          .toRight(maintainerError("maintainer.unknown-entity", s"Unknown maintainer entity '$id'"))
          .map(acc :+ _)
      case (left @ Left(_), _) =>
        left
    }

  def invariantsFor(ids: List[String]): List[InvariantRecord] =
    ids.flatMap(invariantRecords.get)

  def unsafeBoundariesFor(ids: List[String]): List[UnsafeBoundaryRecord] =
    ids.flatMap(unsafeBoundaryRecords.get)

  def impactMetadata(entityId: String): (List[InvariantRecord], List[PassContractRecord]) =
    val invariants = invariantRecords.values.filter(_.relatedEntities.contains(entityId)).toList.sortBy(_.id)
    val passes = passContractRecords.values.filter(_.invariants.exists(id => invariants.exists(_.id == id))).toList.sortBy(_.id)
    (invariants, passes)

  private def maintainerError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Maintainer, message, None)
