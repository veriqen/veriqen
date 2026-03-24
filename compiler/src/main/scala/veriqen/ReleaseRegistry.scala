package veriqen

import java.nio.file.Path

object ReleaseRegistry:
  val BootstrapSeedVersion = "0.0.9-dev"

  private val currentVersion = MigrationCli.CurrentToolchainVersion

  def semanticDelta(fromVersion: String, toVersion: String): Either[VeriqenError, Json] =
    transitionFor(fromVersion, toVersion).map(_.semanticDeltaJson(currentVersion))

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
    transitions
      .get((fromVersion, toVersion))
      .toRight(
        VeriqenError(
          "migration.unsupported-release-pair",
          ErrorCategory.Migration,
          s"No seeded migration metadata exists for release pair $fromVersion -> $toVersion",
          None
        )
      )

  private lazy val transitions: Map[(String, String), ReleaseTransition] = Map(
    (BootstrapSeedVersion, currentVersion) -> seededTransition,
    (currentVersion, currentVersion) -> emptyTransition(currentVersion)
  )

  private def emptyTransition(version: String): ReleaseTransition =
    ReleaseTransition(
      fromVersion = version,
      toVersion = version,
      changes = Nil,
      actions = Nil,
      reviewSites = Nil,
      validation = ValidationTemplate(
        requiresTypecheck = false,
        requiredTests = Nil,
        requiredBenchmarks = Nil,
        behaviorRegressions = Nil,
        packageGraphChecks = Nil
      )
    )

  private val seededTransition: ReleaseTransition =
    ReleaseTransition(
      fromVersion = BootstrapSeedVersion,
      toVersion = currentVersion,
      changes = List(
        SemanticChange(
          entityId = SourceMigration.LegacyEffectKeywordEntityId,
          entityKind = "syntax",
          summary = "Legacy `effect [` clauses should be rewritten to canonical `effects [` clauses.",
          compatibility = CompatibilityClass.AutoMigratable,
          migrationAvailable = true,
          replacementEntityIds = List(SourceMigration.CanonicalEffectKeywordEntityId),
          preservedInvariants = List("effect clauses remain explicit in surface signatures"),
          newObligations = Nil,
          ruleIds = List(SourceMigration.RenameEffectKeywordRuleId),
          validationRequirements = List("typecheck"),
          preservationClaim = PreservationClaim.SyntacticAdaptation,
          notes = List("Bootstrap source migration rewrites the legacy keyword before typechecking the target release.")
        ),
        SemanticChange(
          entityId = "workspace::toolchain-version-pin",
          entityKind = "workspace",
          summary = "Projects should pin the Veriqen toolchain version for migration-aware automation.",
          compatibility = CompatibilityClass.AutoMigratable,
          migrationAvailable = true,
          replacementEntityIds = Nil,
          preservedInvariants = List("builds remain tied to an explicit toolchain release"),
          newObligations = List("declare-toolchain-version"),
          ruleIds = List("workspace.set-toolchain-version"),
          validationRequirements = List("typecheck"),
          preservationClaim = PreservationClaim.SyntacticAdaptation,
          notes = List("Bootstrap release metadata treats this as a workspace-level upgrade action.")
        ),
        SemanticChange(
          entityId = "workspace::migration-policy",
          entityKind = "workspace",
          summary = "Projects should declare migration policy metadata for release automation and review gating.",
          compatibility = CompatibilityClass.ReviewMigratable,
          migrationAvailable = true,
          replacementEntityIds = Nil,
          preservedInvariants = List("migration review obligations remain explicit"),
          newObligations = List("declare-migration-policy"),
          ruleIds = List("workspace.add-migration-policy"),
          validationRequirements = List("manual-review", "package-graph-check"),
          preservationClaim = PreservationClaim.ContractPreservation,
          notes = List("Bootstrap registry cannot infer the right review policy automatically.")
        ),
        SemanticChange(
          entityId = "workspace::mixed-version-policy",
          entityKind = "workspace",
          summary = "Mixed-version workspace policy must still be written manually when staged upgrades are needed.",
          compatibility = CompatibilityClass.Blocked,
          migrationAvailable = false,
          replacementEntityIds = Nil,
          preservedInvariants = Nil,
          newObligations = List("set-mixed-version-policy-manually"),
          ruleIds = List("workspace.set-mixed-version-policy"),
          validationRequirements = List("manual-review"),
          preservationClaim = PreservationClaim.ContractPreservation,
          notes = List("No automatic migration rule exists yet for mixed-version workspace policy.")
        )
      ),
      actions = List(
        ActionTemplate(
          actionId = SourceMigration.RenameEffectKeywordActionId,
          entityId = SourceMigration.LegacyEffectKeywordEntityId,
          ruleId = SourceMigration.RenameEffectKeywordRuleId,
          layer = MigrationLayer.Source,
          mode = ActionMode.Automatic,
          description = "Rewrite legacy `effect [` clauses to canonical `effects [` clauses in `.veri` source files.",
          validationTags = List("typecheck")
        ),
        ActionTemplate(
          actionId = "action::workspace::set-toolchain-version",
          entityId = "workspace::toolchain-version-pin",
          ruleId = "workspace.set-toolchain-version",
          layer = MigrationLayer.Manifest,
          mode = ActionMode.Automatic,
          description = "Declare Veriqen toolchain version metadata for the target workspace.",
          validationTags = List("typecheck")
        ),
        ActionTemplate(
          actionId = "action::workspace::set-mixed-version-policy",
          entityId = "workspace::mixed-version-policy",
          ruleId = "workspace.set-mixed-version-policy",
          layer = MigrationLayer.Manifest,
          mode = ActionMode.Blocked,
          description = "Define mixed-version workspace policy manually; no automatic migration is available yet.",
          validationTags = List("manual-review")
        )
      ),
      reviewSites = List(
        ReviewSiteTemplate(
          siteId = "review::workspace::migration-policy",
          entityId = "workspace::migration-policy",
          reason = "Choose an explicit migration policy for review-required upgrades.",
          candidates = List("strict", "staged"),
          notes = List("Bootstrap migration planning cannot infer the correct migration policy automatically.")
        )
      ),
      validation = ValidationTemplate(
        requiresTypecheck = true,
        requiredTests = Nil,
        requiredBenchmarks = Nil,
        behaviorRegressions = Nil,
        packageGraphChecks = List("workspace-migration-policy")
      )
    )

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
      requiresTypecheck: Boolean,
      requiredTests: List[String],
      requiredBenchmarks: List[String],
      behaviorRegressions: List[String],
      packageGraphChecks: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "requires_typecheck" -> Json.bool(requiresTypecheck),
        "required_tests" -> Json.arr(requiredTests.map(Json.str)*),
        "required_benchmarks" -> Json.arr(requiredBenchmarks.map(Json.str)*),
        "behavior_regressions" -> Json.arr(behaviorRegressions.map(Json.str)*),
        "package_graph_checks" -> Json.arr(packageGraphChecks.map(Json.str)*)
      )

  final case class ReleaseTransition(
      fromVersion: String,
      toVersion: String,
      changes: List[SemanticChange],
      actions: List[ActionTemplate],
      reviewSites: List[ReviewSiteTemplate],
      validation: ValidationTemplate
  ):
    def semanticDeltaJson(toolchainVersion: String): Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("semantic-delta"),
        "toolchain_version" -> Json.str(toolchainVersion),
        "from_version" -> Json.str(fromVersion),
        "to_version" -> Json.str(toVersion),
        "compatibility_summary" -> Json.obj(
          "transparent" -> Json.num(changes.count(_.compatibility == CompatibilityClass.Transparent)),
          "source_compatible" -> Json.num(changes.count(_.compatibility == CompatibilityClass.SourceCompatible)),
          "auto_migratable" -> Json.num(changes.count(_.compatibility == CompatibilityClass.AutoMigratable)),
          "review_migratable" -> Json.num(changes.count(_.compatibility == CompatibilityClass.ReviewMigratable)),
          "blocked" -> Json.num(changes.count(_.compatibility == CompatibilityClass.Blocked))
        ),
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
          resolutionHint(change, targetPath).map { resolutionJson =>
          Json.obj(
            "schema_version" -> Json.str("1"),
            "kind" -> Json.str("entity-compatibility"),
            "toolchain_version" -> Json.str(toolchainVersion),
            "entity_id" -> Json.str(change.entityId),
            "from_version" -> Json.str(fromVersion),
            "to_version" -> Json.str(toVersion),
            "compatibility" -> Json.str(change.compatibility.wireValue),
            "summary" -> Json.str(change.summary),
            "migration_available" -> Json.bool(change.migrationAvailable),
            "replacement_entity_ids" -> Json.arr(change.replacementEntityIds.map(Json.str)*),
            "rule_ids" -> Json.arr(change.ruleIds.map(Json.str)*),
            "validation" -> Json.obj(
              "requires_typecheck" -> Json.bool(change.validationRequirements.contains("typecheck")),
              "requires_behavior_regression" -> Json.bool(change.validationRequirements.contains("behavior-regression")),
              "requires_manual_review" -> Json.bool(change.validationRequirements.contains("manual-review")),
              "required_tests" -> Json.arr(),
              "required_benchmarks" -> Json.arr()
            ),
            "ambiguities" -> Json.arr(),
            "resolution" -> resolutionJson,
            "notes" -> Json.arr(change.notes.map(Json.str)*)
          )
          }
        }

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
      yield
        val reviewStatuses = reviewSites.map(site => reviewSiteStatusJson(targetPath, site, manifest))
        val pendingAutomatic = automaticSatisfaction.count(!_._2)
        val pendingManual = actions.count(action => action.mode != ActionMode.Automatic && !manifest.manualActionSatisfied(action.actionId))
        val pendingReview = reviewSites.count(site => !manifest.reviewSiteSatisfied(site.siteId))
        val packageGraphReady = validation.packageGraphChecks.forall(manifest.packageGraphCheckSatisfied)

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
            "ready_for_strict_validation" -> Json.bool(pendingManual == 0 && pendingReview == 0 && packageGraphReady)
          ),
          "actions" -> Json.arr(actionStatuses*),
          "review_sites" -> Json.arr(reviewStatuses*),
          "validation" -> validationStatusJson(manifest, pendingReview, pendingManual)
        )

    def releaseGateJson(
        targetPath: Path,
        toolchainVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Json] =
      automaticActionSatisfaction(targetPath, manifest).map { automaticSatisfaction =>
        val pendingAutomatic = automaticSatisfaction.filter(!_._2).map(_._1)
        val pendingManual = actions.filter(action => action.mode != ActionMode.Automatic && !manifest.manualActionSatisfied(action.actionId))
        val pendingReview = reviewSites.filter(site => !manifest.reviewSiteSatisfied(site.siteId))
        val packageGraphReady = validation.packageGraphChecks.forall(manifest.packageGraphCheckSatisfied)
        val validationIds = validationRequirementIds
        val validationDetails = MaintainerMetadata.validationsFor(validationIds)

        val decision =
          if pendingAutomatic.nonEmpty then "pending-automation"
          else if pendingManual.nonEmpty || pendingReview.nonEmpty || !packageGraphReady then "review-required"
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
          } ++ (if packageGraphReady then Nil
                else
                  List(
                    Json.obj(
                      "kind" -> Json.str("validation"),
                      "id" -> Json.str("workspace-migration-policy"),
                      "entity_id" -> Json.str("workspace::migration-policy"),
                      "reason" -> Json.str("Package-graph checks are not yet satisfied.")
                    )
                  ))

        Json.obj(
          "schema_version" -> Json.str("1"),
          "kind" -> Json.str("release-gate"),
          "toolchain_version" -> Json.str(toolchainVersion),
          "target_path" -> Json.str(targetPath.toString),
          "from_version" -> Json.str(fromVersion),
          "to_version" -> Json.str(toVersion),
          "decision" -> Json.str(decision),
          "workspace" -> manifest.toInspectJson,
          "summary" -> Json.obj(
            "automatic_actions_pending" -> Json.num(pendingAutomatic.size),
            "manual_actions_pending" -> Json.num(pendingManual.size),
            "review_sites_pending" -> Json.num(pendingReview.size),
            "package_graph_ready" -> Json.bool(packageGraphReady)
          ),
          "blockers" -> Json.arr(blockers*),
          "required_validations" -> Json.arr(validationIds.map(Json.str)*),
          "required_validation_details" -> Json.arr(validationDetails.map(_.toJson)*)
        )
      }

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
              "from_version" -> Json.str(fromVersion),
              "to_version" -> Json.str(toVersion),
              "entity" -> entityRecord.map(_.toJson).getOrElse(Json.nul),
              "compatibility" -> Json.str(change.compatibility.wireValue),
              "summary" -> Json.str(change.summary),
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
              "resolution" -> resolutionJson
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
      action.actionId match
        case "action::workspace::set-toolchain-version" =>
          Right(manifest.automaticActionSatisfied(action.actionId, toVersion))
        case SourceMigration.RenameEffectKeywordActionId =>
          SourceMigration.legacyEffectKeywordFiles(targetPath).map(_.isEmpty)
        case other =>
          Left(
            VeriqenError(
              "migration.unknown-automatic-action",
              ErrorCategory.Migration,
              s"Unknown automatic migration action '$other'",
              None
            )
          )

    private def actionFiles(targetPath: Path, action: ActionTemplate): Either[VeriqenError, List[String]] =
      action.actionId match
        case SourceMigration.RenameEffectKeywordActionId =>
          SourceMigration.legacyEffectKeywordFiles(targetPath).map(_.map(_.toString))
        case _ =>
          action.layer match
            case MigrationLayer.Manifest =>
              Right(List(WorkspaceManifest.manifestPathForTarget(targetPath).toString))
            case _ =>
              Right(Nil)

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
              if manifest.manualActionSatisfied(action.actionId) then "resolved" else "pending-manual"

        val resolution =
          action.layer match
            case MigrationLayer.Manifest =>
              WorkspaceManifest.resolutionHint(action.entityId, toVersion, Some(targetPath)).getOrElse(Json.nul)
            case MigrationLayer.Source =>
              SourceMigration.resolutionHint(action.entityId, Some(targetPath)).getOrElse(Json.nul)
            case _ =>
              Json.nul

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
        WorkspaceManifest.resolutionHint(site.entityId, toVersion, Some(targetPath)).getOrElse(Json.nul)

      Json.obj(
        "site_id" -> Json.str(site.siteId),
        "entity_id" -> Json.str(site.entityId),
        "status" -> Json.str(if manifest.reviewSiteSatisfied(site.siteId) then "resolved" else "pending-review"),
        "reason" -> Json.str(site.reason),
        "candidates" -> Json.arr(site.candidates.map(Json.str)*),
        "notes" -> Json.arr(site.notes.map(Json.str)*),
        "resolution" -> resolution
      )

    private def validationStatusJson(
        manifest: WorkspaceManifest.State,
        pendingReview: Int,
        pendingManual: Int
    ): Json =
      Json.obj(
        "requires_typecheck" -> Json.bool(validation.requiresTypecheck),
        "required_tests" -> Json.arr(validation.requiredTests.map(Json.str)*),
        "required_benchmarks" -> Json.arr(validation.requiredBenchmarks.map(Json.str)*),
        "behavior_regressions" -> Json.arr(validation.behaviorRegressions.map(Json.str)*),
        "package_graph_checks" -> Json.arr(validation.packageGraphChecks.map(Json.str)*),
        "package_graph_ready" -> Json.bool(validation.packageGraphChecks.forall(manifest.packageGraphCheckSatisfied)),
        "pending_review_sites" -> Json.num(pendingReview),
        "pending_manual_actions" -> Json.num(pendingManual)
      )

    private def validationRequirementIds: List[String] =
      val base = if validation.requiresTypecheck then List("typecheck") else Nil
      base ++ validation.requiredTests ++ validation.requiredBenchmarks ++ validation.behaviorRegressions ++ validation.packageGraphChecks

    private def resolutionHint(change: SemanticChange, targetPath: Option[Path]): Either[VeriqenError, Json] =
      if change.entityKind == "workspace" then WorkspaceManifest.resolutionHint(change.entityId, toVersion, targetPath)
      else if change.entityId == SourceMigration.LegacyEffectKeywordEntityId then SourceMigration.resolutionHint(change.entityId, targetPath)
      else Right(Json.nul)
