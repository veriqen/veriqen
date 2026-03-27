package veriqen

import java.nio.file.Path

object ReleaseCli:
  private val SupportedSchemaVersion = "1"

  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "release" :: "validate-workspace" :: target :: rest =>
        Some(validateWorkspace(target, rest))
      case "release" :: "validate-artifact" :: file :: "--format" :: "json" :: Nil =>
        Some(validateArtifact(Path.of(file)))
      case "release" :: "validate-index" :: file :: "--format" :: "json" :: Nil =>
        Some(validateIndex(Path.of(file)))
      case _ =>
        None

  private def validateWorkspace(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--from", "--to", "--format", "--schema-version"))
      fromVersion <- requiredOption(options, "--from", "release validate-workspace")
      toVersion <- requiredOption(options, "--to", "release validate-workspace")
      _ <- validateCommonOptions(options)
      targetPath <- resolveExistingPath(target)
      gate <- ReleaseRegistry.releaseGate(targetPath, fromVersion, toVersion)
      decision <- stringField(gate, "decision", "release-gate")
      blockerCount <- arrayLength(gate, "blockers", "release-gate")
    yield
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-workspace-validation"),
        "status" -> Json.str(if decision == "ready" then "passed" else "failed"),
        "target_path" -> Json.str(targetPath.toString),
        "from_version" -> Json.str(fromVersion),
        "to_version" -> Json.str(toVersion),
        "decision" -> Json.str(decision),
        "blocker_count" -> Json.num(blockerCount),
        "gate" -> gate
      )

  private def validateArtifact(path: Path): Either[VeriqenError, Json] =
    for
      transition <- ReleaseArtifactLoader.loadFile(path)
      baselineValidation <- PerformanceBenchmark.validateReleaseBaselineResource(transition.performanceBaseline)
      profileValidation <- PerformanceBenchmark.validateGateProfile(transition.performanceProfile)
      validationRecords <- MaintainerMetadata.validateValidationIds(transition.validation.requiredValidationIds.distinct.sorted)
      testIds <- ReleaseAcceptanceChecks.validateTestIds(transition.validation.requiredTests)
      benchmarkIds <- ReleaseAcceptanceChecks.validateBenchmarkIds(transition.validation.requiredBenchmarks)
      behaviorRegressionIds <- ReleaseAcceptanceChecks.validateBehaviorRegressionIds(transition.validation.behaviorRegressions)
    yield
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-artifact-validation"),
        "status" -> Json.str("ok"),
        "path" -> Json.str(path.toAbsolutePath.normalize.toString),
        "from_version" -> Json.str(transition.fromVersion),
        "to_version" -> Json.str(transition.toVersion),
        "performance_baseline" -> Json.str(transition.performanceBaseline),
        "performance_profile" -> Json.str(transition.performanceProfile),
        "summary" -> transition.summaryJson,
        "required_validation_count" -> Json.num(validationRecords.length),
        "required_test_count" -> Json.num(testIds.length),
        "required_benchmark_count" -> Json.num(benchmarkIds.length),
        "required_behavior_regression_count" -> Json.num(behaviorRegressionIds.length),
        "performance_baseline_validation" -> baselineValidation,
        "performance_profile_validation" -> profileValidation,
        "change_count" -> Json.num(transition.changes.length),
        "action_count" -> Json.num(transition.actions.length),
        "review_site_count" -> Json.num(transition.reviewSites.length),
        "requires_typecheck" -> Json.bool(transition.validation.requiresTypecheck)
      )

  private def validateIndex(path: Path): Either[VeriqenError, Json] =
    for
      transitions <- ReleaseArtifactLoader.loadIndexFile(path)
      validatedPairs <- transitions.values.toList
        .sortBy(transition => (transition.fromVersion, transition.toVersion))
        .foldLeft[Either[VeriqenError, List[Json]]](Right(Nil)) { (acc, transition) =>
          for
            items <- acc
            baselineValidation <- PerformanceBenchmark.validateReleaseBaselineResource(transition.performanceBaseline)
            profileValidation <- PerformanceBenchmark.validateGateProfile(transition.performanceProfile)
            validationRecords <- MaintainerMetadata.validateValidationIds(transition.validation.requiredValidationIds.distinct.sorted)
            testIds <- ReleaseAcceptanceChecks.validateTestIds(transition.validation.requiredTests)
            benchmarkIds <- ReleaseAcceptanceChecks.validateBenchmarkIds(transition.validation.requiredBenchmarks)
            behaviorRegressionIds <- ReleaseAcceptanceChecks.validateBehaviorRegressionIds(transition.validation.behaviorRegressions)
          yield
            items :+ Json.obj(
              "from_version" -> Json.str(transition.fromVersion),
              "to_version" -> Json.str(transition.toVersion),
              "performance_baseline" -> Json.str(transition.performanceBaseline),
              "performance_baseline_status" -> Json.str("ok"),
              "performance_baseline_validation" -> baselineValidation,
              "performance_profile" -> Json.str(transition.performanceProfile),
              "performance_profile_status" -> Json.str("ok"),
              "performance_profile_validation" -> profileValidation,
              "summary" -> transition.summaryJson,
              "required_validation_count" -> Json.num(validationRecords.length),
              "required_test_count" -> Json.num(testIds.length),
              "required_benchmark_count" -> Json.num(benchmarkIds.length),
              "required_behavior_regression_count" -> Json.num(behaviorRegressionIds.length),
              "change_count" -> Json.num(transition.changes.length),
              "action_count" -> Json.num(transition.actions.length)
            )
        }
    yield
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-index-validation"),
        "status" -> Json.str("ok"),
        "path" -> Json.str(path.toAbsolutePath.normalize.toString),
        "pair_count" -> Json.num(transitions.size),
        "performance_baseline_count" -> Json.num(validatedPairs.length),
        "performance_profile_count" -> Json.num(validatedPairs.length),
        "pairs" -> Json.arr(validatedPairs*)
      )

  private def parseOptions(
      args: List[String],
      allowedValueFlags: Set[String]
  ): Either[VeriqenError, Map[String, String]] =
    def loop(rest: List[String], acc: Map[String, String]): Either[VeriqenError, Map[String, String]] =
      rest match
        case Nil => Right(acc)
        case flag :: Nil if flag.startsWith("--") =>
          Left(releaseError("release.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: _ if allowedValueFlags.contains(flag) && value.startsWith("--") =>
          Left(releaseError("release.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: tail if allowedValueFlags.contains(flag) =>
          if acc.contains(flag) then Left(releaseError("release.duplicate-flag", s"Duplicate flag '$flag'"))
          else loop(tail, acc.updated(flag, value))
        case flag :: _ if flag.startsWith("--") =>
          Left(releaseError("release.unknown-flag", s"Unknown flag '$flag'"))
        case token :: _ =>
          Left(releaseError("release.unexpected-argument", s"Unexpected argument '$token'"))

    loop(args, Map.empty)

  private def requiredOption(
      options: Map[String, String],
      key: String,
      command: String
  ): Either[VeriqenError, String] =
    options
      .get(key)
      .toRight(releaseError("release.missing-required-flag", s"Missing required flag '$key' for $command"))

  private def validateCommonOptions(options: Map[String, String]): Either[VeriqenError, Unit] =
    for
      _ <- validateFormat(options.get("--format"))
      _ <- validateSchemaVersion(options.get("--schema-version"))
    yield ()

  private def validateFormat(format: Option[String]): Either[VeriqenError, Unit] =
    format.getOrElse("json") match
      case "json" => Right(())
      case other => Left(releaseError("release.unsupported-format", s"Unsupported format '$other'; only json is available"))

  private def validateSchemaVersion(schemaVersion: Option[String]): Either[VeriqenError, Unit] =
    schemaVersion.getOrElse(SupportedSchemaVersion) match
      case SupportedSchemaVersion => Right(())
      case other =>
        Left(
          releaseError(
            "release.unsupported-schema-version",
            s"Unsupported schema version '$other'; supported version is $SupportedSchemaVersion"
          )
        )

  private def resolveExistingPath(target: String): Either[VeriqenError, Path] =
    val path = Path.of(target).toAbsolutePath.normalize
    if java.nio.file.Files.exists(path) then Right(path)
    else Left(releaseError("release.path-not-found", s"Path '$target' does not exist"))

  private def stringField(json: Json, key: String, context: String): Either[VeriqenError, String] =
    json match
      case Json.JObj(fields) =>
        fields.toMap.get(key) match
          case Some(Json.JStr(value)) => Right(value)
          case Some(_) => Left(releaseError("release.invalid-response-shape", s"Field '$key' in $context must be a string"))
          case None => Left(releaseError("release.invalid-response-shape", s"Missing field '$key' in $context"))
      case _ =>
        Left(releaseError("release.invalid-response-shape", s"Expected object for $context"))

  private def arrayLength(json: Json, key: String, context: String): Either[VeriqenError, Int] =
    json match
      case Json.JObj(fields) =>
        fields.toMap.get(key) match
          case Some(Json.JArr(values)) => Right(values.length)
          case Some(_) => Left(releaseError("release.invalid-response-shape", s"Field '$key' in $context must be an array"))
          case None => Left(releaseError("release.invalid-response-shape", s"Missing field '$key' in $context"))
      case _ =>
        Left(releaseError("release.invalid-response-shape", s"Expected object for $context"))

  private def releaseError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Maintainer, message, None)
