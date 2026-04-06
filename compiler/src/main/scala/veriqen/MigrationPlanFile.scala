package veriqen

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*

object MigrationPlanFile:
  final case class LoadedAction(actionId: String, mode: String, files: List[Path])
  final case class LoadedPostActionHash(actionId: String, contentHash: String)
  final case class LoadedRewriteMatch(entityId: String, actionId: String, present: Boolean)
  final case class LoadedSourceState(
      path: Path,
      contentHash: String,
      postActionHashes: List[LoadedPostActionHash],
      rewriteMatches: List[LoadedRewriteMatch]
  ):
    def accepts(hash: String): Boolean =
      hash == contentHash || postActionHashes.exists(_.contentHash == hash)

  final case class LoadedWorkspaceState(
      manifestExists: Boolean,
      toolchainVersion: Option[String],
      migrationPolicy: Option[String],
      mixedVersionPolicy: Option[String]
  )
  final case class LoadedValidation(
      requiresTypecheck: Boolean,
      requiredTests: List[String],
      requiredBenchmarks: List[String],
      behaviorRegressions: List[String],
      packageGraphChecks: List[String]
  )
  final case class LoadedPlan(
      path: Path,
      planId: String,
      targetPath: Path,
      fromVersion: String,
      toVersion: String,
      workspaceState: LoadedWorkspaceState,
      sourceState: List[LoadedSourceState],
      actionIds: List[LoadedAction],
      reviewSiteIds: List[String],
      validation: LoadedValidation
  )
  final case class ValidationResult(
      typecheckPassed: Boolean,
      testsPassed: Boolean,
      benchmarksPassed: Boolean,
      behaviorRegressionsPassed: Boolean,
      packageGraphPassed: Boolean,
      failedChecks: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "typecheck_passed" -> Json.bool(typecheckPassed),
        "tests_passed" -> Json.bool(testsPassed),
        "benchmarks_passed" -> Json.bool(benchmarksPassed),
        "behavior_regressions_passed" -> Json.bool(behaviorRegressionsPassed),
        "package_graph_passed" -> Json.bool(packageGraphPassed),
        "failed_checks" -> Json.arr(failedChecks.map(Json.str)*)
      )

  final case class ApplyOutcome(
      manifest: WorkspaceManifest.State,
      appliedActions: List[LoadedAction],
      changedFiles: List[String],
      noOp: Boolean,
      skippedActions: List[String],
      reviewSitesRemaining: List[String]
  )

  final case class AutomaticApplyResult(manifest: WorkspaceManifest.State, changedFiles: List[String])

  def load(pathText: String): Either[VeriqenError, LoadedPlan] =
    val planPath = Path.of(pathText).toAbsolutePath.normalize
    for
      _ <- ensureExists(planPath)
      json <- JsonParser.parse(Files.readString(planPath))
      root <- asObject(json, "migration plan root")
      _ <- expectString(root, "kind", "migration-plan")
      _ <- expectString(root, "schema_version", "1")
      _ <- expectString(root, "toolchain_version", MigrationCli.CurrentToolchainVersion)
      planId <- stringField(root, "plan_id")
      targetPathText <- stringField(root, "target_path")
      fromVersion <- stringField(root, "from_version")
      toVersion <- stringField(root, "to_version")
      workspaceState <- workspaceStateSection(root)
      sourceState <- sourceStateSection(root)
      actions <- actionList(root)
      reviewSites <- reviewSiteList(root)
      validation <- validationSection(root)
    yield
      LoadedPlan(
        path = planPath,
        planId = planId,
        targetPath = Path.of(targetPathText).toAbsolutePath.normalize,
        fromVersion = fromVersion,
        toVersion = toVersion,
        workspaceState = workspaceState,
        sourceState = sourceState,
        actionIds = actions,
        reviewSiteIds = reviewSites,
        validation = validation
      )

  def validateTarget(plan: LoadedPlan, targetText: String): Either[VeriqenError, Path] =
    val targetPath = Path.of(targetText).toAbsolutePath.normalize
    for
      _ <- ensureExists(targetPath)
      _ <-
        if targetPath == plan.targetPath then Right(())
        else
          Left(
            migrationError(
              "migration.plan-target-mismatch",
              s"Plan target '${plan.targetPath}' does not match command target '$targetPath'"
            )
          )
    yield targetPath

  def applyReport(plan: LoadedPlan, targetPath: Path): Either[VeriqenError, Json] =
    applyPlan(plan, targetPath).map { outcome =>
      val validation = pendingValidation(plan, outcome.manifest, outcome.reviewSitesRemaining, outcome.skippedActions)
      val status =
        if outcome.noOp then "noop"
        else if outcome.skippedActions.nonEmpty || outcome.reviewSitesRemaining.nonEmpty || validation.failedChecks.nonEmpty then "partial"
        else "applied"

      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("migration-report"),
        "toolchain_version" -> Json.str(MigrationCli.CurrentToolchainVersion),
        "plan_id" -> Json.str(plan.planId),
        "execution_id" -> Json.str(s"apply::${plan.planId}"),
        "from_version" -> Json.str(plan.fromVersion),
        "to_version" -> Json.str(plan.toVersion),
        "status" -> Json.str(status),
        "applied_actions" -> Json.arr(outcome.appliedActions.map(action => Json.str(action.actionId))*),
        "skipped_actions" -> Json.arr(outcome.skippedActions.map(Json.str)*),
        "review_sites_remaining" -> Json.arr(outcome.reviewSitesRemaining.map(Json.str)*),
        "validation_results" -> validation.toJson,
        "diagnostics" -> Json.arr(
          diagnosticsForApply(outcome)*
        )
      )
    }

  def validateReport(plan: LoadedPlan, targetPath: Path, strict: Boolean): Either[VeriqenError, Json] =
    for
      manifest <- validateCurrentState(plan, targetPath)
      appliedActions <- resolvedAutomaticActions(plan, targetPath, manifest)
    yield
      val reviewSitesRemaining = unresolvedReviewSites(plan, manifest)
      val skippedActions = unresolvedManualActions(plan, manifest)
      val validation = runValidation(plan, targetPath, manifest, reviewSitesRemaining, skippedActions, strict)
      val hasExecutionFailure =
        !validation.typecheckPassed || !validation.testsPassed || !validation.benchmarksPassed || !validation.behaviorRegressionsPassed
      val hasStrictFailure =
        strict && (!validation.packageGraphPassed || reviewSitesRemaining.nonEmpty || skippedActions.nonEmpty)
      val status =
        if hasExecutionFailure || hasStrictFailure then "failed"
        else if reviewSitesRemaining.nonEmpty || skippedActions.nonEmpty then "partial"
        else if !validation.packageGraphPassed then "partial"
        else "validated"

      val diagnostics =
        validation.failedChecks.map { check =>
          Json.obj(
            "code" -> Json.str("migration.validation-failed"),
            "category" -> Json.str("migration"),
            "message" -> Json.str(s"Validation requirement failed: $check")
          )
        }

      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("migration-report"),
        "toolchain_version" -> Json.str(MigrationCli.CurrentToolchainVersion),
        "plan_id" -> Json.str(plan.planId),
        "execution_id" -> Json.str(s"validate::${plan.planId}"),
        "from_version" -> Json.str(plan.fromVersion),
        "to_version" -> Json.str(plan.toVersion),
        "status" -> Json.str(status),
        "applied_actions" -> Json.arr(appliedActions.map(Json.str)*),
        "skipped_actions" -> Json.arr(skippedActions.map(Json.str)*),
        "review_sites_remaining" -> Json.arr(reviewSitesRemaining.map(Json.str)*),
        "validation_results" -> validation.toJson,
        "diagnostics" -> Json.arr(diagnostics*)
      )

  private def applyPlan(plan: LoadedPlan, targetPath: Path): Either[VeriqenError, ApplyOutcome] =
    for
      manifest <- validateCurrentState(plan, targetPath)
      newlyAppliedActions <- pendingAutomaticActions(plan, targetPath, manifest)
      automaticApplyResult <- applyAutomaticActions(plan, targetPath, manifest)
      writtenManifest <-
        if newlyAppliedActions.exists(action => actionWritesManifest(action.actionId)) then
          WorkspaceManifest.write(automaticApplyResult.manifest)
        else Right(automaticApplyResult.manifest)
    yield
      ApplyOutcome(
        manifest = writtenManifest,
        appliedActions = newlyAppliedActions,
        changedFiles = automaticApplyResult.changedFiles ++
          (if newlyAppliedActions.exists(action => actionWritesManifest(action.actionId)) then
             List(writtenManifest.manifestPath.toString)
           else Nil),
        noOp = newlyAppliedActions.isEmpty,
        skippedActions = unresolvedManualActions(plan, writtenManifest),
        reviewSitesRemaining = unresolvedReviewSites(plan, writtenManifest)
      )

  private def applyAutomaticActions(
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, AutomaticApplyResult] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .foldLeft[Either[VeriqenError, AutomaticApplyResult]](Right(AutomaticApplyResult(manifest, Nil))) { (acc, action) =>
        acc.flatMap(result => applyAutomaticAction(action, plan, targetPath, result))
      }

  private def applyAutomaticAction(
      action: LoadedAction,
      plan: LoadedPlan,
      targetPath: Path,
      current: AutomaticApplyResult
  ): Either[VeriqenError, AutomaticApplyResult] =
    MigrationRuntime.actionHandler(action.actionId).flatMap { handler =>
      handler
        .applyAutomatic(action.files, targetPath, plan.toVersion, MigrationRuntime.AutomaticActionResult(current.manifest, current.changedFiles))
        .map(result => AutomaticApplyResult(result.manifest, result.changedFiles))
    }

  private def resolvedAutomaticActions(
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, List[String]] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .foldLeft[Either[VeriqenError, List[String]]](Right(Nil)) { (acc, action) =>
        for
          ids <- acc
          satisfied <- automaticActionSatisfied(action, plan, targetPath, manifest)
        yield if satisfied then ids :+ action.actionId else ids
      }

  private def pendingAutomaticActions(
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, List[LoadedAction]] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .foldLeft[Either[VeriqenError, List[LoadedAction]]](Right(Nil)) { (acc, action) =>
        for
          items <- acc
          satisfied <- automaticActionSatisfied(action, plan, targetPath, manifest)
        yield if satisfied then items else items :+ action
      }

  private def unresolvedManualActions(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.actionIds
      .filter(_.mode != "automatic")
      .filterNot(action => actionSatisfied(action.actionId, manifest, plan.toVersion))
      .map(_.actionId)

  private def unresolvedReviewSites(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.reviewSiteIds.filterNot(siteId => reviewSiteSatisfied(siteId, manifest, plan.toVersion))

  private def runValidation(
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State,
      reviewSitesRemaining: List[String],
      skippedActions: List[String],
      strict: Boolean
  ): ValidationResult =
    val typecheckPassed =
      if plan.validation.requiresTypecheck then
        WorkspaceValidation.typecheck(targetPath) match
          case Right(result) => result.status == "passed"
          case Left(_) => false
      else true
    val testsPassed =
      if plan.validation.requiredTests.isEmpty then true
      else
        ReleaseAcceptanceChecks.runTests(targetPath, plan.validation.requiredTests) match
          case Right(statuses) => statuses.forall(_.status == "passed")
          case Left(_) => false
    val benchmarksPassed =
      if plan.validation.requiredBenchmarks.isEmpty then true
      else
        ReleaseAcceptanceChecks.runBenchmarks(plan.validation.requiredBenchmarks) match
          case Right(statuses) => statuses.forall(_.status == "passed")
          case Left(_) => false
    val behaviorRegressionsPassed =
      if plan.validation.behaviorRegressions.isEmpty then true
      else
        ReleaseAcceptanceChecks.runBehaviorRegressions(plan.validation.behaviorRegressions) match
          case Right(statuses) => statuses.forall(_.status == "passed")
          case Left(_) => false
    val packageGraphPassed =
      plan.validation.packageGraphChecks.forall(check => packageGraphCheckSatisfied(check, manifest, plan.toVersion)) && (!strict || reviewSitesRemaining.isEmpty)

    val failedChecks =
      List(
        if typecheckPassed then None else Some("typecheck"),
        if testsPassed then None else Some("required-tests"),
        if benchmarksPassed then None else Some("required-benchmarks"),
        if behaviorRegressionsPassed then None else Some("behavior-regressions"),
        if packageGraphPassed then None else Some("package-graph"),
        if strict && reviewSitesRemaining.nonEmpty then Some("review-sites-remaining") else None,
        if strict && skippedActions.nonEmpty then Some("manual-actions-remaining") else None
      ).flatten

    ValidationResult(typecheckPassed, testsPassed, benchmarksPassed, behaviorRegressionsPassed, packageGraphPassed, failedChecks)

  private def pendingValidation(
      plan: LoadedPlan,
      manifest: WorkspaceManifest.State,
      reviewSitesRemaining: List[String],
      skippedActions: List[String]
  ): ValidationResult =
    ValidationResult(
      typecheckPassed = !plan.validation.requiresTypecheck,
      testsPassed = plan.validation.requiredTests.isEmpty,
      benchmarksPassed = plan.validation.requiredBenchmarks.isEmpty,
      behaviorRegressionsPassed = plan.validation.behaviorRegressions.isEmpty,
      packageGraphPassed =
        plan.validation.packageGraphChecks.forall(check => packageGraphCheckSatisfied(check, manifest, plan.toVersion)) &&
          reviewSitesRemaining.isEmpty &&
          skippedActions.isEmpty,
      failedChecks =
        List(
          if plan.validation.requiresTypecheck then Some("typecheck-pending") else None,
          if plan.validation.behaviorRegressions.nonEmpty then Some("behavior-regressions-pending") else None,
          if plan.validation.packageGraphChecks.nonEmpty || reviewSitesRemaining.nonEmpty || skippedActions.nonEmpty then
            Some("package-graph-pending")
          else None
        ).flatten
    )

  private def diagnosticsForApply(outcome: ApplyOutcome): List[Json] =
    val progressDiagnostic =
      if outcome.noOp then
        Json.obj(
          "code" -> Json.str("migration.noop"),
          "category" -> Json.str("migration"),
          "message" -> Json.str("Migration apply made no workspace changes because all automatic actions were already satisfied.")
        )
      else
        Json.obj(
          "code" -> Json.str("migration.automatic-actions-applied"),
          "category" -> Json.str("migration"),
          "message" -> Json.str("Deterministic migration actions were applied; rerun validation before accepting the upgrade.")
        )

    val fileDiagnostics =
      outcome.changedFiles.map { file =>
        Json.obj(
          "code" -> Json.str("migration.file-updated"),
          "category" -> Json.str("migration"),
          "message" -> Json.str(s"Migration apply updated '$file'."),
          "file" -> Json.str(file)
        )
      }

    List(
      Json.obj(
        "code" -> Json.str("migration.validation-pending"),
        "category" -> Json.str("migration"),
        "message" -> Json.str("Migration apply completed, but validation has not been executed yet.")
      ),
      progressDiagnostic
    ) ++ fileDiagnostics

  private def validateCurrentState(plan: LoadedPlan, targetPath: Path): Either[VeriqenError, WorkspaceManifest.State] =
    WorkspaceManifest.loadForTarget(targetPath).flatMap { manifest =>
      val manifestEntitiesWithRuntimeSurface =
        (plan.actionIds.flatMap(action => MigrationRuntime.actionHandler(action.actionId).toOption.collect {
          case handler if handler.layer == ReleaseRegistry.MigrationLayer.Manifest => handler.entityId
        }) ++
          plan.reviewSiteIds.flatMap(siteId => MigrationRuntime.reviewSiteHandler(siteId).toOption.map(_.entityId))).distinct

      def fieldAccepted(field: String, expected: Option[String], actual: Option[String]): Boolean =
        expected == actual ||
          manifestEntitiesWithRuntimeSurface.exists { entityId =>
            WorkspaceManifest
              .resolutionSpec(entityId, plan.toVersion)
              .toOption
              .exists(_.field == field) &&
            WorkspaceManifest.entitySatisfied(manifest, entityId, plan.toVersion).getOrElse(false)
          }

      val workspaceMismatches =
        List(
          fieldMismatch(
            "toolchain_version",
            plan.workspaceState.toolchainVersion,
            manifest.toolchainVersion,
            fieldAccepted("toolchain_version", plan.workspaceState.toolchainVersion, manifest.toolchainVersion)
          ),
          fieldMismatch(
            "migration_policy",
            plan.workspaceState.migrationPolicy,
            manifest.migrationPolicy,
            fieldAccepted("migration_policy", plan.workspaceState.migrationPolicy, manifest.migrationPolicy)
          ),
          fieldMismatch(
            "mixed_version_policy",
            plan.workspaceState.mixedVersionPolicy,
            manifest.mixedVersionPolicy,
            fieldAccepted("mixed_version_policy", plan.workspaceState.mixedVersionPolicy, manifest.mixedVersionPolicy)
          ),
          if plan.workspaceState.manifestExists && !Files.exists(manifest.manifestPath) then
            Some("workspace manifest expected by plan is missing")
          else None
        ).flatten

      validateCurrentSourceState(plan, targetPath).flatMap { sourceMismatches =>
        val mismatches = workspaceMismatches ++ sourceMismatches
        if mismatches.isEmpty then Right(manifest)
        else
          Left(
            migrationError(
              "migration.plan-mismatch",
              s"Current workspace state no longer matches migration plan assumptions: ${mismatches.mkString("; ")}"
            )
          )
      }
    }

  private def validateCurrentSourceState(plan: LoadedPlan, targetPath: Path): Either[VeriqenError, List[String]] =
    SourceMigration.sourceState(targetPath).map { currentState =>
      val expectedByPath = plan.sourceState.map(snapshot => snapshot.path -> snapshot).toMap
      val currentByPath = currentState.map(snapshot => snapshot.path -> snapshot).toMap

      val missingFiles =
        expectedByPath.keySet.diff(currentByPath.keySet).toList.sortBy(_.toString).map(path => s"source file missing: $path")
      val unexpectedFiles =
        currentByPath.keySet.diff(expectedByPath.keySet).toList.sortBy(_.toString).map(path => s"unexpected source file present: $path")
      val changedFiles =
        expectedByPath.toList.sortBy(_._1.toString).flatMap { case (path, expected) =>
          currentByPath.get(path).flatMap { actual =>
            if expected.accepts(actual.contentHash) then None
            else
              Some(
                s"source file $path expected hash ${expected.contentHash} or allowed post-action hash, found ${actual.contentHash}"
              )
          }
        }

      missingFiles ++ unexpectedFiles ++ changedFiles
    }

  private def fieldMismatch(
      field: String,
      expected: Option[String],
      actual: Option[String],
      accepted: Boolean
  ): Option[String] =
    if accepted then None
    else Some(s"$field expected ${renderField(expected)} but found ${renderField(actual)}")

  private def renderField(value: Option[String]): String =
    value.getOrElse("null")

  private def actionWritesManifest(actionId: String): Boolean =
    MigrationRuntime
      .actionHandler(actionId)
      .toOption
      .exists(_.layer == ReleaseRegistry.MigrationLayer.Manifest)

  private def actionSatisfied(actionId: String, manifest: WorkspaceManifest.State, targetVersion: String): Boolean =
    MigrationRuntime.actionHandler(actionId).flatMap(_.isSatisfied(manifest.rootPath, targetVersion, manifest)).getOrElse(false)

  private def reviewSiteSatisfied(siteId: String, manifest: WorkspaceManifest.State, targetVersion: String): Boolean =
    MigrationRuntime.reviewSiteHandler(siteId).map(_.isSatisfied(targetVersion, manifest)).getOrElse(false)

  private def packageGraphCheckSatisfied(validationId: String, manifest: WorkspaceManifest.State, targetVersion: String): Boolean =
    MigrationRuntime.packageGraphCheckHandler(validationId).map(_.isSatisfied(targetVersion, manifest)).getOrElse(false)

  private def automaticActionSatisfied(
      action: LoadedAction,
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, Boolean] =
    MigrationRuntime.actionHandler(action.actionId).flatMap(_.isSatisfied(targetPath, plan.toVersion, manifest))

  private def actionList(root: Map[String, Json]): Either[VeriqenError, List[LoadedAction]] =
    arrayField(root, "actions").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[LoadedAction]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "action")
          actionId <- stringField(obj, "action_id")
          mode <- stringField(obj, "mode")
          files <- optionalStringArrayField(obj, "files")
        yield items :+ LoadedAction(actionId, mode, files.map(path => Path.of(path).toAbsolutePath.normalize))
      }
    }

  private def workspaceStateSection(root: Map[String, Json]): Either[VeriqenError, LoadedWorkspaceState] =
    for
      workspaceJson <- field(root, "workspace_state")
      workspaceObj <- asObject(workspaceJson, "workspace state")
      manifestExists <- booleanField(workspaceObj, "exists")
      toolchainVersion <- optionalStringField(workspaceObj, "toolchain_version")
      migrationPolicy <- optionalStringField(workspaceObj, "migration_policy")
      mixedVersionPolicy <- optionalStringField(workspaceObj, "mixed_version_policy")
    yield LoadedWorkspaceState(manifestExists, toolchainVersion, migrationPolicy, mixedVersionPolicy)

  private def sourceStateSection(root: Map[String, Json]): Either[VeriqenError, List[LoadedSourceState]] =
    arrayField(root, "source_state").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[LoadedSourceState]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "source state")
          pathText <- stringField(obj, "path")
          contentHash <- stringField(obj, "content_hash")
          postActionHashes <- postActionHashesSection(obj)
          rewriteMatches <- rewriteMatchesSection(obj)
        yield
          items :+ LoadedSourceState(
            path = Path.of(pathText).toAbsolutePath.normalize,
            contentHash = contentHash,
            postActionHashes = postActionHashes,
            rewriteMatches = rewriteMatches
          )
      }
    }

  private def rewriteMatchesSection(root: Map[String, Json]): Either[VeriqenError, List[LoadedRewriteMatch]] =
    arrayField(root, "rewrite_matches").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[LoadedRewriteMatch]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "rewrite match")
          entityId <- stringField(obj, "entity_id")
          actionId <- stringField(obj, "action_id")
          present <- booleanField(obj, "present")
        yield items :+ LoadedRewriteMatch(entityId, actionId, present)
      }
    }

  private def postActionHashesSection(root: Map[String, Json]): Either[VeriqenError, List[LoadedPostActionHash]] =
    arrayField(root, "post_action_hashes").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[LoadedPostActionHash]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "post-action hash")
          actionId <- stringField(obj, "action_id")
          contentHash <- stringField(obj, "content_hash")
        yield items :+ LoadedPostActionHash(actionId, contentHash)
      }
    }

  private def reviewSiteList(root: Map[String, Json]): Either[VeriqenError, List[String]] =
    arrayField(root, "review_sites").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[String]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "review site")
          siteId <- stringField(obj, "site_id")
        yield items :+ siteId
      }
    }

  private def validationSection(root: Map[String, Json]): Either[VeriqenError, LoadedValidation] =
    for
      validationJson <- field(root, "validation")
      validationObj <- asObject(validationJson, "validation section")
      requiresTypecheck <- booleanField(validationObj, "requires_typecheck")
      requiredTests <- stringArrayField(validationObj, "required_tests")
      requiredBenchmarks <- stringArrayField(validationObj, "required_benchmarks")
      behaviorRegressions <- stringArrayField(validationObj, "behavior_regressions")
      packageGraphChecks <- stringArrayField(validationObj, "package_graph_checks")
    yield LoadedValidation(requiresTypecheck, requiredTests, requiredBenchmarks, behaviorRegressions, packageGraphChecks)

  private def ensureExists(path: Path): Either[VeriqenError, Unit] =
    if Files.exists(path) then Right(())
    else Left(migrationError("migration.path-not-found", s"Path '$path' does not exist"))

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    stringField(root, key).flatMap { value =>
      if value == expected then Right(())
      else Left(migrationError("migration.plan-field-mismatch", s"Expected '$key' to equal '$expected', found '$value'"))
    }

  private def field(root: Map[String, Json], key: String): Either[VeriqenError, Json] =
    root.get(key).toRight(migrationError("migration.plan-missing-field", s"Missing required field '$key'"))

  private def stringField(root: Map[String, Json], key: String): Either[VeriqenError, String] =
    field(root, key).flatMap {
      case Json.JStr(value) => Right(value)
      case _ => Left(migrationError("migration.plan-type-mismatch", s"Field '$key' must be a string"))
    }

  private def booleanField(root: Map[String, Json], key: String): Either[VeriqenError, Boolean] =
    field(root, key).flatMap {
      case Json.JBool(value) => Right(value)
      case _ => Left(migrationError("migration.plan-type-mismatch", s"Field '$key' must be a boolean"))
    }

  private def optionalStringField(root: Map[String, Json], key: String): Either[VeriqenError, Option[String]] =
    root.get(key) match
      case None | Some(Json.JNull) => Right(None)
      case Some(Json.JStr(value)) => Right(Some(value))
      case Some(_) => Left(migrationError("migration.plan-type-mismatch", s"Field '$key' must be a string or null"))

  private def arrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[Json]] =
    field(root, key).flatMap {
      case Json.JArr(values) => Right(values)
      case _ => Left(migrationError("migration.plan-type-mismatch", s"Field '$key' must be an array"))
    }

  private def stringArrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[String]] =
    arrayField(root, key).flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[String]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          string <-
            value match
              case Json.JStr(v) => Right(v)
              case _ => Left(migrationError("migration.plan-type-mismatch", s"Field '$key' must contain only strings"))
        yield items :+ string
      }
    }

  private def optionalStringArrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[String]] =
    root.get(key) match
      case None | Some(Json.JNull) => Right(Nil)
      case Some(_) => stringArrayField(root, key)

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ => Left(migrationError("migration.plan-type-mismatch", s"Expected object for $context"))

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)
