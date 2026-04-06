package veriqen

import java.nio.file.Path

object ReleaseRegistry:
  val BootstrapSeedVersion = "0.1.0-dev"
  val InitialBootstrapSeedVersion = "0.0.9-dev"
  val CanonicalIndexResource = "/veriqen/releases/index.json"

  private val currentVersion = MigrationCli.CurrentToolchainVersion
  private val BootstrapEntityKinds = List("syntax", "workspace")
  private val BootstrapValidationRequirementIds = List("typecheck", "manual-review", "package-graph-check")

  private def summaryCountJson[A](keys: List[(String, A)], values: List[A]): Json =
    Json.obj(keys.map { case (wireKey, value) =>
      wireKey -> Json.num(values.count(_ == value))
    }*)

  private def compatibilitySummaryJson(changes: List[SemanticChange]): Json =
    Json.obj(
      "transparent" -> Json.num(changes.count(_.compatibility == CompatibilityClass.Transparent)),
      "source_compatible" -> Json.num(changes.count(_.compatibility == CompatibilityClass.SourceCompatible)),
      "auto_migratable" -> Json.num(changes.count(_.compatibility == CompatibilityClass.AutoMigratable)),
      "review_migratable" -> Json.num(changes.count(_.compatibility == CompatibilityClass.ReviewMigratable)),
      "blocked" -> Json.num(changes.count(_.compatibility == CompatibilityClass.Blocked))
    )

  private def actionModeSummaryJson(actions: List[ActionTemplate]): Json =
    Json.obj(
      "automatic" -> Json.num(actions.count(_.mode == ActionMode.Automatic)),
      "proposed" -> Json.num(actions.count(_.mode == ActionMode.Proposed)),
      "blocked" -> Json.num(actions.count(_.mode == ActionMode.Blocked))
    )

  private def entityKindSummaryJson(changes: List[SemanticChange]): Json =
    summaryCountJson(BootstrapEntityKinds.map(kind => kind -> kind), changes.map(_.entityKind))

  private def actionLayerSummaryJson(actions: List[ActionTemplate]): Json =
    summaryCountJson(
      List(
        "source" -> MigrationLayer.Source,
        "surface_ast" -> MigrationLayer.SurfaceAst,
        "typed_core" -> MigrationLayer.TypedCore,
        "manifest" -> MigrationLayer.Manifest,
        "release_metadata" -> MigrationLayer.ReleaseMetadata
      ),
      actions.map(_.layer)
    )

  private def preservationClaimSummaryJson(changes: List[SemanticChange]): Json =
    summaryCountJson(
      List(
        "syntactic_adaptation" -> PreservationClaim.SyntacticAdaptation,
        "contract_preservation" -> PreservationClaim.ContractPreservation,
        "behavioral_preservation" -> PreservationClaim.BehavioralPreservation,
        "proof_backed_preservation" -> PreservationClaim.ProofBackedPreservation
      ),
      changes.map(_.preservationClaim)
    )

  private def validationRequirementSummaryJson(changes: List[SemanticChange]): Json =
    summaryCountJson(
      BootstrapValidationRequirementIds.map(validationId => validationId.replace('-', '_') -> validationId),
      changes.flatMap(_.validationRequirements)
    )

  def releaseIndex: Either[VeriqenError, Json] =
    indexDocument.map { index =>
      val pairs = index.indexedTransitions
        .sortBy(item => (item.transition.fromVersion, item.transition.toVersion))
        .map { item =>
          val transition = item.transition
          Json.obj(
            "artifact_reference" -> Json.str(item.reference),
            "from_version" -> Json.str(transition.fromVersion),
            "to_version" -> Json.str(transition.toVersion),
            "performance_baseline" -> Json.str(transition.performanceBaseline),
            "performance_profile" -> Json.str(transition.performanceProfile),
            "change_count" -> Json.num(transition.changes.length),
            "action_count" -> Json.num(transition.actions.length),
            "review_site_count" -> Json.num(transition.reviewSites.length),
            "compatibility_summary" -> compatibilitySummaryJson(transition.changes),
            "entity_kind_summary" -> entityKindSummaryJson(transition.changes),
            "action_layer_summary" -> actionLayerSummaryJson(transition.actions),
            "action_mode_summary" -> actionModeSummaryJson(transition.actions),
            "preservation_claim_summary" -> preservationClaimSummaryJson(transition.changes),
            "validation_requirement_summary" -> validationRequirementSummaryJson(transition.changes),
            "required_validation_count" -> Json.num(transition.validation.requiredValidationIds.distinct.length),
            "required_test_count" -> Json.num(transition.validation.requiredTests.distinct.length),
            "required_benchmark_count" -> Json.num(transition.validation.requiredBenchmarks.distinct.length),
            "required_behavior_regression_count" -> Json.num(transition.validation.behaviorRegressions.distinct.length),
            "requires_typecheck" -> Json.bool(transition.validation.requiresTypecheck)
          )
        }
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-index"),
        "toolchain_version" -> Json.str(currentVersion),
        "index_resource" -> Json.str(CanonicalIndexResource),
        "resources" -> Json.arr(index.resources.map(Json.str)*),
        "pair_count" -> Json.num(pairs.length),
        "pairs" -> Json.arr(pairs*)
      )
    }

  def semanticDelta(fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    transitionFor(fromVersion, toVersion).map(_.semanticDeltaJson(currentVersion))

  def releasePair(fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    transitionFor(fromVersion, toVersion).map(_.releaseTransitionJson(currentVersion))

  def migrationPlan(targetPath: Path, fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    for
      transition <- transitionFor(fromVersion, toVersion)
      manifest <- WorkspaceManifest.loadForTarget(targetPath)
      plan <- transition.migrationPlanJson(targetPath, currentVersion, manifest)
    yield plan

  def migrationStatus(targetPath: Path, fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    for
      transition <- transitionFor(fromVersion, toVersion)
      manifest <- WorkspaceManifest.loadForTarget(targetPath)
      status <- transition.migrationStatusJson(targetPath, currentVersion, manifest)
    yield status

  def releaseGate(targetPath: Path, fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    for
      transition <- transitionFor(fromVersion, toVersion)
      manifest <- WorkspaceManifest.loadForTarget(targetPath)
      gate <- transition.releaseGateJson(targetPath, currentVersion, manifest)
    yield gate

  def entityCompatibility(
      entityId: String,
      fromVersion: String,
      toVersion: String,
      targetPath: Option[Path] = None
  ): Either[VeriqenError, Json] =
    transitionFor(fromVersion, toVersion).flatMap(_.entityCompatibilityJson(entityId, currentVersion, targetPath))

  def impactSummary(
      entityId: String,
      fromVersion: String,
      toVersion: String,
      targetPath: Option[Path]
  ): Either[VeriqenError, Json] =
    transitionFor(fromVersion, toVersion).flatMap(_.impactSummaryJson(entityId, currentVersion, targetPath))

  private def transitionFor(fromVersion: String, toVersion: String): Either[VeriqenError, ReleaseTransition] =
    transitionsByPair.flatMap { index =>
      index
        .get((fromVersion, toVersion))
        .toRight(
          VeriqenError(
            "migration.unsupported-release-pair",
            ErrorCategory.Migration,
            s"No seeded migration metadata exists for release pair $fromVersion -> $toVersion",
            None
          )
        )
    }

  private lazy val indexDocument: Either[VeriqenError, ReleaseArtifactLoader.ReleaseIndexDocument] =
    ReleaseArtifactLoader.loadIndexDocument(CanonicalIndexResource)

  private lazy val transitionsByPair: Either[VeriqenError, Map[(String, String), ReleaseTransition]] =
    indexDocument.map(_.transitionsByPair)

  enum CompatibilityClass(val wireValue: String):
    case Transparent extends CompatibilityClass("transparent")
    case SourceCompatible extends CompatibilityClass("source-compatible")
    case AutoMigratable extends CompatibilityClass("auto-migratable")
    case ReviewMigratable extends CompatibilityClass("review-migratable")
    case Blocked extends CompatibilityClass("blocked")

  enum PreservationClaim(val wireValue: String):
    case SyntacticAdaptation extends PreservationClaim("syntactic-adaptation")
    case ContractPreservation extends PreservationClaim("contract-preservation")
    case BehavioralPreservation extends PreservationClaim("behavioral-preservation")
    case ProofBackedPreservation extends PreservationClaim("proof-backed-preservation")

  enum MigrationLayer(val wireValue: String):
    case Source extends MigrationLayer("source")
    case SurfaceAst extends MigrationLayer("surface-ast")
    case TypedCore extends MigrationLayer("typed-core")
    case Manifest extends MigrationLayer("manifest")
    case ReleaseMetadata extends MigrationLayer("release-metadata")

  enum ActionMode(val wireValue: String):
    case Automatic extends ActionMode("automatic")
    case Proposed extends ActionMode("proposed")
    case Blocked extends ActionMode("blocked")

  final case class SemanticChange(
      entityId: String,
      entityKind: String,
      summary: String,
      compatibility: CompatibilityClass,
      migrationAvailable: Boolean,
      replacementEntityIds: List[String],
      preservedInvariants: List[String],
      newObligations: List[String],
      ruleIds: List[String],
      validationRequirements: List[String],
      preservationClaim: PreservationClaim,
      notes: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "entity_id" -> Json.str(entityId),
        "entity_kind" -> Json.str(entityKind),
        "summary" -> Json.str(summary),
        "compatibility" -> Json.str(compatibility.wireValue),
        "migration_available" -> Json.bool(migrationAvailable),
        "replacement_entity_ids" -> Json.arr(replacementEntityIds.map(Json.str)*),
        "preserved_invariants" -> Json.arr(preservedInvariants.map(Json.str)*),
        "new_obligations" -> Json.arr(newObligations.map(Json.str)*),
        "rule_ids" -> Json.arr(ruleIds.map(Json.str)*),
        "validation_requirements" -> Json.arr(validationRequirements.map(Json.str)*),
        "preservation_claim" -> Json.str(preservationClaim.wireValue),
        "notes" -> Json.arr(notes.map(Json.str)*)
      )

  final case class ActionTemplate(
      actionId: String,
      entityId: String,
      ruleId: String,
      layer: MigrationLayer,
      mode: ActionMode,
      description: String,
      validationTags: List[String]
  ):
    def toJson(files: List[String] = Nil): Json =
      Json.obj(
        "action_id" -> Json.str(actionId),
        "entity_id" -> Json.str(entityId),
        "rule_id" -> Json.str(ruleId),
        "layer" -> Json.str(layer.wireValue),
        "mode" -> Json.str(mode.wireValue),
        "description" -> Json.str(description),
        "files" -> Json.arr(files.map(Json.str)*),
        "depends_on" -> Json.arr(),
        "validation_tags" -> Json.arr(validationTags.map(Json.str)*)
      )

  final case class ReviewSiteTemplate(
      siteId: String,
      entityId: String,
      reason: String,
      candidates: List[String],
      notes: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "site_id" -> Json.str(siteId),
        "entity_id" -> Json.str(entityId),
        "reason" -> Json.str(reason),
        "candidates" -> Json.arr(candidates.map(Json.str)*),
        "notes" -> Json.arr(notes.map(Json.str)*)
      )

  final case class ValidationTemplate(
      requiredValidationIds: List[String],
      requiresTypecheck: Boolean,
      requiredTests: List[String],
      requiredBenchmarks: List[String],
      behaviorRegressions: List[String],
      packageGraphChecks: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "required_validations" -> Json.arr(requiredValidationIds.map(Json.str)*),
        "requires_typecheck" -> Json.bool(requiresTypecheck),
        "required_tests" -> Json.arr(requiredTests.map(Json.str)*),
        "required_benchmarks" -> Json.arr(requiredBenchmarks.map(Json.str)*),
        "behavior_regressions" -> Json.arr(behaviorRegressions.map(Json.str)*),
        "package_graph_checks" -> Json.arr(packageGraphChecks.map(Json.str)*)
      )

  final case class ValidationStatus(
      validationId: String,
      validationKind: String,
      status: String,
      reason: String,
      detail: Json
  ):
    def toJson: Json =
      Json.obj(
        "validation_id" -> Json.str(validationId),
        "validation_kind" -> Json.str(validationKind),
        "status" -> Json.str(status),
        "reason" -> Json.str(reason),
        "detail" -> detail
      )

  final case class ReleaseTransition(
      fromVersion: String,
      toVersion: String,
      performanceBaseline: String,
      performanceProfile: String,
      changes: List[SemanticChange],
      actions: List[ActionTemplate],
      reviewSites: List[ReviewSiteTemplate],
      validation: ValidationTemplate
  ):
    def summaryJson: Json =
      Json.obj(
        "change_count" -> Json.num(changes.length),
        "action_count" -> Json.num(actions.length),
        "review_site_count" -> Json.num(reviewSites.length),
        "compatibility_summary" -> compatibilitySummaryJson(changes),
        "entity_kind_summary" -> entityKindSummaryJson(changes),
        "action_layer_summary" -> actionLayerSummaryJson(actions),
        "action_mode_summary" -> actionModeSummaryJson(actions),
        "preservation_claim_summary" -> preservationClaimSummaryJson(changes),
        "validation_requirement_summary" -> validationRequirementSummaryJson(changes),
        "required_validation_count" -> Json.num(validation.requiredValidationIds.distinct.length),
        "required_test_count" -> Json.num(validation.requiredTests.distinct.length),
        "required_benchmark_count" -> Json.num(validation.requiredBenchmarks.distinct.length),
        "required_behavior_regression_count" -> Json.num(validation.behaviorRegressions.distinct.length),
        "requires_typecheck" -> Json.bool(validation.requiresTypecheck)
      )

    def releaseTransitionJson(toolchainVersion: String): Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-transition"),
        "toolchain_version" -> Json.str(toolchainVersion),
        "from_version" -> Json.str(fromVersion),
        "to_version" -> Json.str(toVersion),
        "performance_baseline" -> Json.str(performanceBaseline),
        "performance_profile" -> Json.str(performanceProfile),
        "summary" -> summaryJson,
        "changes" -> Json.arr(changes.map(_.toJson)*),
        "actions" -> Json.arr(actions.map(_.toJson())*),
        "review_sites" -> Json.arr(reviewSites.map(_.toJson)*),
        "validation" -> validation.toJson
      )

    def semanticDeltaJson(toolchainVersion: String): Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("semantic-delta"),
        "toolchain_version" -> Json.str(toolchainVersion),
        "from_version" -> Json.str(fromVersion),
        "to_version" -> Json.str(toVersion),
        "compatibility_summary" -> compatibilitySummaryJson(changes),
        "changes" -> Json.arr(changes.map(_.toJson)*)
      )

    def entityCompatibilityJson(
        entityId: String,
        toolchainVersion: String,
        targetPath: Option[Path]
    ): Either[VeriqenError, Json] =
      changes
        .find(_.entityId == entityId)
        .toRight(
          VeriqenError(
            "migration.unknown-entity",
            ErrorCategory.Migration,
            s"No migration metadata exists for entity '$entityId' in release pair $fromVersion -> $toVersion",
            None
          )
        )
        .flatMap { change =>
          val relatedActions = actions.filter(_.entityId == change.entityId)
          val relatedReviewSites = reviewSites.filter(_.entityId == change.entityId)
          resolutionHint(change, targetPath).map { resolutionJson =>
          val validationIds = change.validationRequirements.sorted
          val validationDetails = MaintainerMetadata.validationsFor(validationIds)
          Json.obj(
            "schema_version" -> Json.str("1"),
            "kind" -> Json.str("entity-compatibility"),
            "toolchain_version" -> Json.str(toolchainVersion),
            "entity_id" -> Json.str(change.entityId),
            "entity_kind" -> Json.str(change.entityKind),
            "from_version" -> Json.str(fromVersion),
            "to_version" -> Json.str(toVersion),
            "compatibility" -> Json.str(change.compatibility.wireValue),
            "summary" -> Json.str(change.summary),
            "migration_available" -> Json.bool(change.migrationAvailable),
            "replacement_entity_ids" -> Json.arr(change.replacementEntityIds.map(Json.str)*),
            "preserved_invariants" -> Json.arr(change.preservedInvariants.map(Json.str)*),
            "new_obligations" -> Json.arr(change.newObligations.map(Json.str)*),
            "rule_ids" -> Json.arr(change.ruleIds.map(Json.str)*),
            "preservation_claim" -> Json.str(change.preservationClaim.wireValue),
            "validation" -> Json.obj(
              "required_validation_ids" -> Json.arr(validationIds.map(Json.str)*),
              "required_validation_details" -> Json.arr(validationDetails.map(_.toJson)*),
              "requires_typecheck" -> Json.bool(change.validationRequirements.contains("typecheck")),
              "requires_manual_review" -> Json.bool(change.validationRequirements.contains("manual-review"))
            ),
            "required_migrations" -> Json.obj(
              "actions" -> Json.arr(relatedActions.map(action => Json.obj(
                "action_id" -> Json.str(action.actionId),
                "mode" -> Json.str(action.mode.wireValue),
                "layer" -> Json.str(action.layer.wireValue),
                "description" -> Json.str(action.description)
              ))*),
              "review_sites" -> Json.arr(relatedReviewSites.map(_.toJson)*)
            ),
            "resolution" -> resolutionJson,
            "notes" -> Json.arr(change.notes.map(Json.str)*)
          )
          }
        }

  /*
   * Existing definitions continue below.
   */

    def migrationPlanJson(targetPath: Path, toolchainVersion: String, manifest: WorkspaceManifest.State): Either[VeriqenError, Json] =
      for
        actionJsons <- collectActionJsons(targetPath)
        sourceState <- SourceMigration.sourceState(targetPath)
      yield
        Json.obj(
          "schema_version" -> Json.str("1"),
          "kind" -> Json.str("migration-plan"),
          "toolchain_version" -> Json.str(toolchainVersion),
          "plan_id" -> Json.str(s"plan::${targetPath.toString}::$fromVersion::$toVersion"),
          "target_path" -> Json.str(targetPath.toString),
          "from_version" -> Json.str(fromVersion),
          "to_version" -> Json.str(toVersion),
          "workspace_state" -> manifest.toInspectJson,
          "source_state" -> Json.arr(sourceState.map(_.toJson)*),
          "actions" -> Json.arr(actionJsons*),
          "review_sites" -> Json.arr(reviewSites.map(_.toJson)*),
          "validation" -> validation.toJson,
          "summary" -> Json.obj(
            "automatic_actions" -> Json.num(actions.count(_.mode == ActionMode.Automatic)),
            "review_required" -> Json.num(reviewSites.size),
            "blocked_actions" -> Json.num(actions.count(_.mode == ActionMode.Blocked))
          )
        )

    def migrationStatusJson(
        targetPath: Path,
        toolchainVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Json] =
      for
        actionStatuses <- actions.foldLeft[Either[VeriqenError, List[Json]]](Right(Nil)) { (acc, action) =>
          for
            items <- acc
            status <- actionStatusJson(targetPath, action, manifest)
          yield items :+ status
        }
        automaticSatisfaction <- automaticActionSatisfaction(targetPath, manifest)
        packageGraph <- PackageManifest.graphStatus(targetPath, toVersion, manifest)
      yield
        val reviewStatuses = reviewSites.map(site => reviewSiteStatusJson(targetPath, site, manifest))
        val pendingAutomatic = automaticSatisfaction.count(!_._2)
        val pendingManual = actions.count(action => action.mode != ActionMode.Automatic && !manualActionSatisfied(action, manifest))
        val pendingReview = reviewSites.count(site => !reviewSiteSatisfied(site, manifest))
        val packageGraphReady = validation.packageGraphChecks.forall(packageGraphCheckSatisfied(_, manifest))

        Json.obj(
          "schema_version" -> Json.str("1"),
          "kind" -> Json.str("migration-status"),
          "toolchain_version" -> Json.str(toolchainVersion),
          "target_path" -> Json.str(targetPath.toString),
          "from_version" -> Json.str(fromVersion),
          "to_version" -> Json.str(toVersion),
          "workspace" -> manifest.toInspectJson,
          "summary" -> Json.obj(
            "automatic_actions_total" -> Json.num(actions.count(_.mode == ActionMode.Automatic)),
            "automatic_actions_pending" -> Json.num(pendingAutomatic),
            "manual_actions_total" -> Json.num(actions.count(_.mode != ActionMode.Automatic)),
            "manual_actions_pending" -> Json.num(pendingManual),
            "review_sites_total" -> Json.num(reviewSites.size),
            "review_sites_pending" -> Json.num(pendingReview),
            "package_graph_ready" -> Json.bool(packageGraphReady),
            "package_dependencies_total" -> Json.num(packageGraph.dependencies.length),
            "package_dependencies_staged" -> Json.num(packageGraph.stagedDependencies.length),
            "package_dependencies_blocking" -> Json.num(packageGraph.blockingDependencies.length),
            "ready_for_strict_validation" -> Json.bool(pendingManual == 0 && pendingReview == 0 && packageGraphReady)
          ),
          "actions" -> Json.arr(actionStatuses*),
          "review_sites" -> Json.arr(reviewStatuses*),
          "package_graph" -> packageGraph.toJson,
          "validation" -> validationStatusJson(manifest, pendingReview, pendingManual, packageGraph, packageGraphReady)
        )

    def releaseGateJson(
        targetPath: Path,
        toolchainVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Json] =
      for
        automaticSatisfaction <- automaticActionSatisfaction(targetPath, manifest)
        packageGraph <- PackageManifest.graphStatus(targetPath, toVersion, manifest)
        performanceGate <- PerformanceBenchmark.releaseGate(
          performanceBaseline,
          performanceProfile,
          validation.requiredValidationIds.filter(PerformanceBenchmark.performanceValidationIds.contains)
        )
        validationDetails <- validationRequirementDetails
        testDetails <- ReleaseAcceptanceChecks.tests(validation.requiredTests)
        benchmarkDetails <- ReleaseAcceptanceChecks.benchmarks(validation.requiredBenchmarks)
        behaviorRegressionDetails <- ReleaseAcceptanceChecks.behaviorRegressions(validation.behaviorRegressions)
        testStatuses <- ReleaseAcceptanceChecks.runTests(targetPath, validation.requiredTests)
        benchmarkStatuses <- ReleaseAcceptanceChecks.runBenchmarks(validation.requiredBenchmarks)
        behaviorRegressionStatuses <- ReleaseAcceptanceChecks.runBehaviorRegressions(validation.behaviorRegressions)
        validationStatuses <- evaluateValidationStatuses(
          targetPath = targetPath,
          manifest = manifest,
          pendingReview = reviewSites.count(site => !reviewSiteSatisfied(site, manifest)),
          pendingManual = actions.count(action => action.mode != ActionMode.Automatic && !manualActionSatisfied(action, manifest)),
          packageGraphReady = validation.packageGraphChecks.forall(packageGraphCheckSatisfied(_, manifest)),
          packageGraphStatus = packageGraph,
          performanceGate = performanceGate,
          validationDetails = validationDetails
        )
      yield
        val pendingAutomatic = automaticSatisfaction.filter(!_._2).map(_._1)
        val pendingManual = actions.filter(action => action.mode != ActionMode.Automatic && !manualActionSatisfied(action, manifest))
        val pendingReview = reviewSites.filter(site => !reviewSiteSatisfied(site, manifest))
        val packageGraphReady = validation.packageGraphChecks.forall(packageGraphCheckSatisfied(_, manifest))
        val performanceReady = performanceGate.passed
        val validationIds = validation.requiredValidationIds.distinct.sorted
        val failedValidationStatuses = validationStatuses.filter(_.status == "failed")
        val nonPerformanceValidationFailures =
          failedValidationStatuses.filterNot(status => PerformanceBenchmark.performanceValidationIds.contains(status.validationId))
        val performanceValidationFailures =
          failedValidationStatuses.filter(status => PerformanceBenchmark.performanceValidationIds.contains(status.validationId))
        val failedTestStatuses = testStatuses.filter(_.status == "failed")
        val failedBenchmarkStatuses = benchmarkStatuses.filter(_.status == "failed")
        val failedBehaviorRegressionStatuses = behaviorRegressionStatuses.filter(_.status == "failed")

        val decision =
          if pendingAutomatic.nonEmpty then "pending-automation"
          else if pendingManual.nonEmpty || pendingReview.nonEmpty || !packageGraphReady then "review-required"
          else if nonPerformanceValidationFailures.nonEmpty then "validation-failed"
          else if failedTestStatuses.nonEmpty then "test-failed"
          else if failedBehaviorRegressionStatuses.nonEmpty then "behavior-regression-failed"
          else if failedBenchmarkStatuses.nonEmpty then "benchmark-failed"
          else if performanceValidationFailures.nonEmpty || !performanceReady then "performance-regression"
          else "ready"

        val blockers =
          pendingAutomatic.map { action =>
            Json.obj(
              "kind" -> Json.str("automatic-action"),
              "id" -> Json.str(action.actionId),
              "entity_id" -> Json.str(action.entityId),
              "reason" -> Json.str(action.description)
            )
          } ++ pendingManual.map { action =>
            Json.obj(
              "kind" -> Json.str("manual-action"),
              "id" -> Json.str(action.actionId),
              "entity_id" -> Json.str(action.entityId),
              "reason" -> Json.str(action.description)
            )
          } ++ pendingReview.map { site =>
            Json.obj(
              "kind" -> Json.str("review-site"),
              "id" -> Json.str(site.siteId),
              "entity_id" -> Json.str(site.entityId),
              "reason" -> Json.str(site.reason)
            )
          } ++ packageGraph.blockingDependencies.map(_.toBlockerJson)
            ++ (if packageGraphReady then Nil
                else
                  List(
                    Json.obj(
                      "kind" -> Json.str("validation"),
                      "id" -> Json.str("workspace-migration-policy"),
                      "entity_id" -> Json.str("workspace::migration-policy"),
                      "reason" -> Json.str("Package-graph checks are not yet satisfied.")
                    )
                  )) ++ (if performanceReady then Nil
                        else
                          List(
                            Json.obj(
                              "kind" -> Json.str("validation"),
                              "id" -> Json.str("compile-latency-check"),
                              "entity_id" -> Json.str("toolchain::compile-latency-budget"),
                              "reason" -> Json.str("Performance gate did not pass against the saved baseline.")
                            )
                          )) ++ failedTestStatuses.map(testBlockerJson)
                            ++ failedBehaviorRegressionStatuses.map(behaviorRegressionBlockerJson)
                            ++ failedBenchmarkStatuses.map(benchmarkBlockerJson)
                            ++ failedValidationStatuses
                            .filterNot(status => status.validationId == "compile-latency-check" && !performanceReady)
                            .map(validationBlockerJson)

        Json.obj(
          "schema_version" -> Json.str("1"),
          "kind" -> Json.str("release-gate"),
          "toolchain_version" -> Json.str(toolchainVersion),
          "target_path" -> Json.str(targetPath.toString),
          "from_version" -> Json.str(fromVersion),
          "to_version" -> Json.str(toVersion),
          "performance_baseline" -> Json.str(performanceBaseline),
          "performance_profile" -> Json.str(performanceProfile),
          "transition_summary" -> summaryJson,
          "decision" -> Json.str(decision),
          "workspace" -> manifest.toInspectJson,
          "summary" -> Json.obj(
            "automatic_actions_pending" -> Json.num(pendingAutomatic.size),
            "manual_actions_pending" -> Json.num(pendingManual.size),
            "review_sites_pending" -> Json.num(pendingReview.size),
            "package_graph_ready" -> Json.bool(packageGraphReady),
            "package_dependencies_total" -> Json.num(packageGraph.dependencies.length),
            "package_dependencies_staged" -> Json.num(packageGraph.stagedDependencies.length),
            "package_dependencies_blocking" -> Json.num(packageGraph.blockingDependencies.length),
            "performance_ready" -> Json.bool(performanceReady)
          ),
          "blockers" -> Json.arr(blockers*),
          "package_graph" -> packageGraph.toJson,
          "performance_gate" -> performanceGate.json,
          "required_validations" -> Json.arr(validationIds.map(Json.str)*),
          "test_statuses" -> Json.arr(testStatuses.map(_.toJson)*),
          "benchmark_statuses" -> Json.arr(benchmarkStatuses.map(_.toJson)*),
          "behavior_regression_statuses" -> Json.arr(behaviorRegressionStatuses.map(_.toJson)*),
          "validation_statuses" -> Json.arr(validationStatuses.map(_.toJson)*),
          "required_test_details" -> Json.arr(testDetails.map(_.toJson)*),
          "required_benchmark_details" -> Json.arr(benchmarkDetails.map(_.toJson)*),
          "required_behavior_regression_details" -> Json.arr(behaviorRegressionDetails.map(_.toJson)*),
          "required_validation_details" -> Json.arr(validationDetails.map(_.toJson)*)
        )

    def impactSummaryJson(
        entityId: String,
        toolchainVersion: String,
        targetPath: Option[Path]
    ): Either[VeriqenError, Json] =
      changes
        .find(_.entityId == entityId)
        .toRight(
          VeriqenError(
            "maintainer.unknown-impact-entity",
            ErrorCategory.Maintainer,
            s"No impact metadata exists for entity '$entityId' in release pair $fromVersion -> $toVersion",
            None
          )
        )
        .flatMap { change =>
          val relatedActions = actions.filter(_.entityId == entityId)
          val relatedReviewSites = reviewSites.filter(_.entityId == entityId)
          val (invariants, passes) = MaintainerMetadata.impactMetadata(entityId)
          val entityRecord = MaintainerMetadata.entityRecord(entityId)
          val validationDetails = MaintainerMetadata.validationsFor(change.validationRequirements.sorted)
          val unsafeBoundaries = entityRecord.toList.flatMap(record => MaintainerMetadata.unsafeBoundariesFor(record.unsafeBoundaries))
          resolutionHint(change, targetPath).map { resolutionJson =>
            Json.obj(
              "schema_version" -> Json.str("1"),
              "kind" -> Json.str("impact-summary"),
              "toolchain_version" -> Json.str(toolchainVersion),
              "entity_id" -> Json.str(entityId),
              "entity_kind" -> Json.str(change.entityKind),
              "from_version" -> Json.str(fromVersion),
              "to_version" -> Json.str(toVersion),
              "entity" -> entityRecord.map(_.toJson).getOrElse(Json.nul),
              "compatibility" -> Json.str(change.compatibility.wireValue),
              "summary" -> Json.str(change.summary),
              "migration_available" -> Json.bool(change.migrationAvailable),
              "replacement_entity_ids" -> Json.arr(change.replacementEntityIds.map(Json.str)*),
              "preserved_invariants" -> Json.arr(change.preservedInvariants.map(Json.str)*),
              "new_obligations" -> Json.arr(change.newObligations.map(Json.str)*),
              "rule_ids" -> Json.arr(change.ruleIds.map(Json.str)*),
              "preservation_claim" -> Json.str(change.preservationClaim.wireValue),
              "affected_invariants" -> Json.arr(invariants.map(_.toJson)*),
              "related_passes" -> Json.arr(passes.map(_.toJson)*),
              "required_validations" -> Json.arr(change.validationRequirements.sorted.map(Json.str)*),
              "required_validation_details" -> Json.arr(validationDetails.map(_.toJson)*),
              "related_unsafe_boundaries" -> Json.arr(unsafeBoundaries.map(_.toJson)*),
              "required_migrations" -> Json.obj(
                "actions" -> Json.arr(relatedActions.map(action => Json.obj(
                  "action_id" -> Json.str(action.actionId),
                  "mode" -> Json.str(action.mode.wireValue),
                  "layer" -> Json.str(action.layer.wireValue),
                  "description" -> Json.str(action.description)
                ))*),
                "review_sites" -> Json.arr(relatedReviewSites.map(_.toJson)*)
              ),
              "resolution" -> resolutionJson,
              "notes" -> Json.arr(change.notes.map(Json.str)*)
            )
          }
        }

    private def collectActionJsons(targetPath: Path): Either[VeriqenError, List[Json]] =
      actions.foldLeft[Either[VeriqenError, List[Json]]](Right(Nil)) { (acc, action) =>
        for
          items <- acc
          files <- actionFiles(targetPath, action)
        yield items :+ action.toJson(files)
      }

    private def automaticActionSatisfaction(
        targetPath: Path,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, List[(ActionTemplate, Boolean)]] =
      actions
        .filter(_.mode == ActionMode.Automatic)
        .foldLeft[Either[VeriqenError, List[(ActionTemplate, Boolean)]]](Right(Nil)) { (acc, action) =>
          for
            items <- acc
            satisfied <- automaticActionSatisfied(targetPath, action, manifest)
          yield items :+ (action -> satisfied)
        }

    private def automaticActionSatisfied(
        targetPath: Path,
        action: ActionTemplate,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean] =
      MigrationRuntime.actionHandler(action.actionId).flatMap(_.isSatisfied(targetPath, toVersion, manifest))

    private def actionFiles(targetPath: Path, action: ActionTemplate): Either[VeriqenError, List[String]] =
      MigrationRuntime.actionHandler(action.actionId).flatMap(_.files(targetPath))

    private def actionStatusJson(
        targetPath: Path,
        action: ActionTemplate,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Json] =
      for
        files <- actionFiles(targetPath, action)
        automaticSatisfied <-
          if action.mode == ActionMode.Automatic then automaticActionSatisfied(targetPath, action, manifest)
          else Right(false)
      yield
        val status =
          action.mode match
            case ActionMode.Automatic =>
              if automaticSatisfied then "applied" else "pending-auto"
            case _ =>
              if manualActionSatisfied(action, manifest) then "resolved" else "pending-manual"

        val resolution =
          MigrationRuntime.actionHandler(action.actionId).flatMap(_.resolutionHint(toVersion, Some(targetPath))).getOrElse(Json.nul)

        Json.obj(
          "action_id" -> Json.str(action.actionId),
          "entity_id" -> Json.str(action.entityId),
          "layer" -> Json.str(action.layer.wireValue),
          "mode" -> Json.str(action.mode.wireValue),
          "status" -> Json.str(status),
          "description" -> Json.str(action.description),
          "files" -> Json.arr(files.map(Json.str)*),
          "validation_tags" -> Json.arr(action.validationTags.map(Json.str)*),
          "resolution" -> resolution
        )

    private def reviewSiteStatusJson(targetPath: Path, site: ReviewSiteTemplate, manifest: WorkspaceManifest.State): Json =
      val resolution =
        MigrationRuntime.reviewSiteHandler(site.siteId).flatMap(_.resolutionHint(toVersion, Some(targetPath))).getOrElse(Json.nul)

      Json.obj(
        "site_id" -> Json.str(site.siteId),
        "entity_id" -> Json.str(site.entityId),
        "status" -> Json.str(if reviewSiteSatisfied(site, manifest) then "resolved" else "pending-review"),
        "reason" -> Json.str(site.reason),
        "candidates" -> Json.arr(site.candidates.map(Json.str)*),
        "notes" -> Json.arr(site.notes.map(Json.str)*),
        "resolution" -> resolution
      )

    private def validationStatusJson(
        manifest: WorkspaceManifest.State,
        pendingReview: Int,
        pendingManual: Int,
        packageGraphStatus: PackageManifest.GraphStatus,
        packageGraphReady: Boolean
    ): Json =
      Json.obj(
        "required_validations" -> Json.arr(validation.requiredValidationIds.map(Json.str)*),
        "requires_typecheck" -> Json.bool(validation.requiresTypecheck),
        "required_tests" -> Json.arr(validation.requiredTests.map(Json.str)*),
        "required_benchmarks" -> Json.arr(validation.requiredBenchmarks.map(Json.str)*),
        "behavior_regressions" -> Json.arr(validation.behaviorRegressions.map(Json.str)*),
        "package_graph_checks" -> Json.arr(validation.packageGraphChecks.map(Json.str)*),
        "package_graph_ready" -> Json.bool(packageGraphReady),
        "package_dependencies_total" -> Json.num(packageGraphStatus.dependencies.length),
        "package_dependencies_staged" -> Json.num(packageGraphStatus.stagedDependencies.length),
        "package_dependencies_blocking" -> Json.num(packageGraphStatus.blockingDependencies.length),
        "pending_review_sites" -> Json.num(pendingReview),
        "pending_manual_actions" -> Json.num(pendingManual)
      )

    private def validationRequirementDetails: Either[VeriqenError, List[MaintainerMetadata.ValidationRecord]] =
      MaintainerMetadata.validateValidationIds(validation.requiredValidationIds.distinct.sorted)

    private def evaluateValidationStatuses(
        targetPath: Path,
        manifest: WorkspaceManifest.State,
        pendingReview: Int,
        pendingManual: Int,
        packageGraphReady: Boolean,
        packageGraphStatus: PackageManifest.GraphStatus,
        performanceGate: PerformanceBenchmark.GateResult,
        validationDetails: List[MaintainerMetadata.ValidationRecord]
    ): Either[VeriqenError, List[ValidationStatus]] =
      validationDetails.foldLeft[Either[VeriqenError, List[ValidationStatus]]](Right(Nil)) { (acc, record) =>
        for
          items <- acc
          status <- evaluateValidationStatus(
            targetPath,
            manifest,
            pendingReview,
            pendingManual,
            packageGraphReady,
            packageGraphStatus,
            performanceGate,
            record
          )
        yield items :+ status
      }

    private def evaluateValidationStatus(
        targetPath: Path,
        manifest: WorkspaceManifest.State,
        pendingReview: Int,
        pendingManual: Int,
        packageGraphReady: Boolean,
        packageGraphStatus: PackageManifest.GraphStatus,
        performanceGate: PerformanceBenchmark.GateResult,
        record: MaintainerMetadata.ValidationRecord
    ): Either[VeriqenError, ValidationStatus] =
      record.id match
        case "typecheck" =>
          WorkspaceValidation.typecheck(targetPath).map { result =>
            ValidationStatus(record.id, record.validationKind, result.status, result.reason, result.detail)
          }
        case "workspace-migration-policy" =>
          val policySatisfied = WorkspaceManifest.entitySatisfied(manifest, "workspace::migration-policy", toVersion).getOrElse(false)
          Right(
            ValidationStatus(
              record.id,
              record.validationKind,
              if packageGraphCheckSatisfied("workspace-migration-policy", manifest) then "passed" else "pending",
              if !policySatisfied then "Workspace migration policy is not declared yet."
              else if packageGraphStatus.ready then "Workspace migration policy and dependency graph are acceptable for the target release."
              else "Workspace migration policy is declared, but dependency upgrades are still pending for the target release.",
              Json.obj(
                "workspace_root" -> Json.str(manifest.rootPath.toString),
                "manifest_path" -> Json.str(manifest.manifestPath.toString),
                "package_graph" -> packageGraphStatus.toJson
              )
            )
          )
        case "package-graph-check" =>
          Right(
            ValidationStatus(
              record.id,
              record.validationKind,
              if packageGraphReady then "passed" else "pending",
              if packageGraphReady then "Package-graph policy checks are satisfied."
              else if packageGraphStatus.blockingDependencies.nonEmpty then
                "Package dependency graph still has unresolved dependency upgrades."
              else "Package-graph policy checks are still pending workspace policy resolution.",
              Json.obj(
                "workspace_root" -> Json.str(manifest.rootPath.toString),
                "package_graph" -> packageGraphStatus.toJson
              )
            )
          )
        case "manual-review" =>
          val pending = pendingReview > 0 || pendingManual > 0
          Right(
            ValidationStatus(
              record.id,
              record.validationKind,
              if pending then "pending" else "passed",
              if pending then "Manual review obligations remain unresolved." else "Manual review obligations are resolved.",
              Json.obj(
                "pending_review_sites" -> Json.num(pendingReview),
                "pending_manual_actions" -> Json.num(pendingManual)
              )
            )
          )
        case validationId if PerformanceBenchmark.performanceValidationIds.contains(validationId) =>
          Right(performanceValidationStatus(record, performanceGate))
        case other =>
          Right(
            ValidationStatus(
              other,
              record.validationKind,
              "pending",
              s"Validation '$other' is declared but not yet executable in bootstrap release-gate evaluation.",
              Json.nul
            )
          )

    private def performanceValidationStatus(
        record: MaintainerMetadata.ValidationRecord,
        performanceGate: PerformanceBenchmark.GateResult
    ): ValidationStatus =
      val active = performanceGate.activeValidationIds.contains(record.id)
      val failed = performanceGate.failedValidationIds.contains(record.id)
      ValidationStatus(
        record.id,
        record.validationKind,
        if !active then "skipped" else if failed then "failed" else "passed",
        if !active then "Validation is not active for this release pair."
        else if failed then "Performance gate reported a regression for this validation."
        else "Performance gate passed for this validation.",
        performanceGate.json
      )

    private def validationBlockerJson(status: ValidationStatus): Json =
      Json.obj(
        "kind" -> Json.str("validation"),
        "id" -> Json.str(status.validationId),
        "entity_id" -> Json.str(validationEntityId(status.validationId)),
        "reason" -> Json.str(status.reason)
      )

    private def testBlockerJson(status: ReleaseAcceptanceChecks.TestStatus): Json =
      Json.obj(
        "kind" -> Json.str("test"),
        "id" -> Json.str(status.testId),
        "entity_id" -> Json.str("workspace::source-state"),
        "reason" -> Json.str(status.reason)
      )

    private def benchmarkBlockerJson(status: ReleaseAcceptanceChecks.BenchmarkStatus): Json =
      Json.obj(
        "kind" -> Json.str("benchmark"),
        "id" -> Json.str(status.benchmarkId),
        "entity_id" -> Json.str("toolchain::compile-latency-budget"),
        "reason" -> Json.str(status.reason)
      )

    private def behaviorRegressionBlockerJson(status: ReleaseAcceptanceChecks.BehaviorRegressionStatus): Json =
      Json.obj(
        "kind" -> Json.str("behavior-regression"),
        "id" -> Json.str(status.behaviorRegressionId),
        "entity_id" -> Json.str("runtime::behavior-regression-suite"),
        "reason" -> Json.str(status.reason)
      )

    private def validationEntityId(validationId: String): String =
      validationId match
        case "typecheck" => "workspace::source-state"
        case "compile-latency-check" => "toolchain::compile-latency-budget"
        case "runtime-envelope-check" => "runtime::execution-envelope"
        case "workspace-migration-policy" => "workspace::migration-policy"
        case "package-graph-check" => "package::dependency-graph"
        case "manual-review" => "boundary::maintainer-policy-handoff"
        case other => s"validation::$other"

    private def resolutionHint(change: SemanticChange, targetPath: Option[Path]): Either[VeriqenError, Json] =
      MigrationRuntime.changeResolutionHint(change.entityId, toVersion, targetPath)

    private def manualActionSatisfied(action: ActionTemplate, manifest: WorkspaceManifest.State): Boolean =
      MigrationRuntime.actionHandler(action.actionId).flatMap(_.isSatisfied(manifest.rootPath, toVersion, manifest)).getOrElse(false)

    private def reviewSiteSatisfied(site: ReviewSiteTemplate, manifest: WorkspaceManifest.State): Boolean =
      MigrationRuntime.reviewSiteHandler(site.siteId).map(_.isSatisfied(toVersion, manifest)).getOrElse(false)

    private def packageGraphCheckSatisfied(validationId: String, manifest: WorkspaceManifest.State): Boolean =
      MigrationRuntime.packageGraphCheckHandler(validationId).map(_.isSatisfied(toVersion, manifest)).getOrElse(false)
