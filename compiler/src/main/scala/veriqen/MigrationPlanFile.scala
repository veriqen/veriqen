package veriqen

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*

object MigrationPlanFile:
  final case class LoadedAction(actionId: String, mode: String)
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
      actionIds: List[LoadedAction],
      reviewSiteIds: List[String],
      validation: LoadedValidation
  )
  final case class ValidationResult(
      typecheckPassed: Boolean,
      testsPassed: Boolean,
      benchmarksPassed: Boolean,
      packageGraphPassed: Boolean,
      failedChecks: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "typecheck_passed" -> Json.bool(typecheckPassed),
        "tests_passed" -> Json.bool(testsPassed),
        "benchmarks_passed" -> Json.bool(benchmarksPassed),
        "package_graph_passed" -> Json.bool(packageGraphPassed),
        "failed_checks" -> Json.arr(failedChecks.map(Json.str)*)
      )

  final case class ApplyOutcome(
      manifest: WorkspaceManifest.State,
      appliedActions: List[String],
      noOp: Boolean,
      skippedActions: List[String],
      reviewSitesRemaining: List[String]
  )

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
        "applied_actions" -> Json.arr(outcome.appliedActions.map(Json.str)*),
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
    yield
      val reviewSitesRemaining = unresolvedReviewSites(plan, manifest)
      val skippedActions = unresolvedManualActions(plan, manifest)
      val appliedActions = resolvedAutomaticActions(plan, manifest)
      val validation = runValidation(plan, targetPath, manifest, reviewSitesRemaining, skippedActions, strict)
      val hasExecutionFailure = !validation.typecheckPassed || !validation.testsPassed || !validation.benchmarksPassed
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
      newlyAppliedActions = pendingAutomaticActions(plan, manifest)
      updatedManifest <- applyAutomaticActions(plan, manifest)
      writtenManifest <-
        if newlyAppliedActions.nonEmpty then WorkspaceManifest.write(updatedManifest)
        else Right(updatedManifest)
    yield
      ApplyOutcome(
        manifest = writtenManifest,
        appliedActions = newlyAppliedActions,
        noOp = newlyAppliedActions.isEmpty,
        skippedActions = unresolvedManualActions(plan, writtenManifest),
        reviewSitesRemaining = unresolvedReviewSites(plan, writtenManifest)
      )

  private def applyAutomaticActions(
      plan: LoadedPlan,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, WorkspaceManifest.State] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .foldLeft[Either[VeriqenError, WorkspaceManifest.State]](Right(manifest)) { (acc, action) =>
        acc.flatMap(state => applyAutomaticAction(action.actionId, plan, state))
      }

  private def applyAutomaticAction(
      actionId: String,
      plan: LoadedPlan,
      manifest: WorkspaceManifest.State
  ): Either[VeriqenError, WorkspaceManifest.State] =
    actionId match
      case "action::workspace::set-toolchain-version" =>
        Right(manifest.withToolchainVersion(plan.toVersion))
      case other =>
        Left(migrationError("migration.unknown-automatic-action", s"Unknown automatic migration action '$other'"))

  private def resolvedAutomaticActions(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .filter(action => manifest.automaticActionSatisfied(action.actionId, plan.toVersion))
      .map(_.actionId)

  private def pendingAutomaticActions(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.actionIds
      .filter(_.mode == "automatic")
      .filterNot(action => manifest.automaticActionSatisfied(action.actionId, plan.toVersion))
      .map(_.actionId)

  private def unresolvedManualActions(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.actionIds
      .filter(_.mode != "automatic")
      .filterNot(action => manifest.manualActionSatisfied(action.actionId))
      .map(_.actionId)

  private def unresolvedReviewSites(plan: LoadedPlan, manifest: WorkspaceManifest.State): List[String] =
    plan.reviewSiteIds.filterNot(manifest.reviewSiteSatisfied)

  private def runValidation(
      plan: LoadedPlan,
      targetPath: Path,
      manifest: WorkspaceManifest.State,
      reviewSitesRemaining: List[String],
      skippedActions: List[String],
      strict: Boolean
  ): ValidationResult =
    val typecheckPassed =
      if plan.validation.requiresTypecheck then compileAllVeri(targetPath).isRight else true
    val testsPassed = plan.validation.requiredTests.isEmpty
    val benchmarksPassed = plan.validation.requiredBenchmarks.isEmpty
    val packageGraphPassed =
      plan.validation.packageGraphChecks.forall(manifest.packageGraphCheckSatisfied) && (!strict || reviewSitesRemaining.isEmpty)

    val failedChecks =
      List(
        if typecheckPassed then None else Some("typecheck"),
        if testsPassed then None else Some("required-tests"),
        if benchmarksPassed then None else Some("required-benchmarks"),
        if packageGraphPassed then None else Some("package-graph"),
        if strict && reviewSitesRemaining.nonEmpty then Some("review-sites-remaining") else None,
        if strict && skippedActions.nonEmpty then Some("manual-actions-remaining") else None
      ).flatten

    ValidationResult(typecheckPassed, testsPassed, benchmarksPassed, packageGraphPassed, failedChecks)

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
      packageGraphPassed =
        plan.validation.packageGraphChecks.forall(manifest.packageGraphCheckSatisfied) && reviewSitesRemaining.isEmpty && skippedActions.isEmpty,
      failedChecks =
        List(
          if plan.validation.requiresTypecheck then Some("typecheck-pending") else None,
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
          "code" -> Json.str("migration.manifest-updated"),
          "category" -> Json.str("migration"),
          "message" -> Json.str(s"Workspace manifest updated at '${outcome.manifest.manifestPath}'.")
        )

    List(
      Json.obj(
        "code" -> Json.str("migration.validation-pending"),
        "category" -> Json.str("migration"),
        "message" -> Json.str("Migration apply completed, but validation has not been executed yet.")
      ),
      progressDiagnostic
    )

  private def validateCurrentState(plan: LoadedPlan, targetPath: Path): Either[VeriqenError, WorkspaceManifest.State] =
    WorkspaceManifest.loadForTarget(targetPath).flatMap { manifest =>
      val mismatches =
        List(
          fieldMismatch(
            "toolchain_version",
            plan.workspaceState.toolchainVersion,
            manifest.toolchainVersion,
            manifest.toolchainVersion == plan.workspaceState.toolchainVersion ||
              manifest.toolchainVersion.contains(plan.toVersion) && plan.actionIds.exists(_.actionId == "action::workspace::set-toolchain-version")
          ),
          fieldMismatch(
            "migration_policy",
            plan.workspaceState.migrationPolicy,
            manifest.migrationPolicy,
            manifest.migrationPolicy == plan.workspaceState.migrationPolicy ||
              manifest.migrationPolicy.nonEmpty && plan.reviewSiteIds.contains("review::workspace::migration-policy")
          ),
          fieldMismatch(
            "mixed_version_policy",
            plan.workspaceState.mixedVersionPolicy,
            manifest.mixedVersionPolicy,
            manifest.mixedVersionPolicy == plan.workspaceState.mixedVersionPolicy ||
              manifest.mixedVersionPolicy.nonEmpty && plan.actionIds.exists(_.actionId == "action::workspace::set-mixed-version-policy")
          ),
          if plan.workspaceState.manifestExists && !Files.exists(manifest.manifestPath) then
            Some("workspace manifest expected by plan is missing")
          else None
        ).flatten

      if mismatches.isEmpty then Right(manifest)
      else
        Left(
          migrationError(
            "migration.plan-mismatch",
            s"Current workspace state no longer matches migration plan assumptions: ${mismatches.mkString("; ")}"
          )
        )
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

  private def compileAllVeri(targetPath: Path): Either[VeriqenError, Unit] =
    val files =
      if Files.isDirectory(targetPath) then
        val stream = Files.walk(targetPath)
        try stream.iterator().asScala.filter(path => Files.isRegularFile(path) && path.getFileName.toString.endsWith(".veri")).toList
        finally stream.close()
      else if targetPath.getFileName.toString.endsWith(".veri") then
        List(targetPath)
      else
        Nil

    files.foldLeft[Either[VeriqenError, Unit]](Right(())) { (acc, path) =>
      acc.flatMap(_ => Driver.compile(path).map(_ => ()))
    }

  private def actionList(root: Map[String, Json]): Either[VeriqenError, List[LoadedAction]] =
    arrayField(root, "actions").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[LoadedAction]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "action")
          actionId <- stringField(obj, "action_id")
          mode <- stringField(obj, "mode")
        yield items :+ LoadedAction(actionId, mode)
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

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ => Left(migrationError("migration.plan-type-mismatch", s"Expected object for $context"))

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)
