package veriqen

import java.nio.file.Path

object ReleaseCli:
  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "release" :: "validate-artifact" :: file :: "--format" :: "json" :: Nil =>
        Some(validateArtifact(Path.of(file)))
      case "release" :: "validate-index" :: file :: "--format" :: "json" :: Nil =>
        Some(validateIndex(Path.of(file)))
      case _ =>
        None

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
