package veriqen

import java.nio.file.Path

object ReleaseAcceptanceChecks:
  final case class TestRecord(
      id: String,
      testKind: String,
      summary: String,
      targetScope: String,
      checkedBy: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("test"),
        "test_id" -> Json.str(id),
        "test_kind" -> Json.str(testKind),
        "summary" -> Json.str(summary),
        "target_scope" -> Json.str(targetScope),
        "checked_by" -> Json.arr(checkedBy.map(Json.str)*)
      )

  final case class BenchmarkRecord(
      id: String,
      benchmarkKind: String,
      suiteId: String,
      summary: String,
      baselineRequired: Boolean,
      checkedBy: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("benchmark"),
        "benchmark_id" -> Json.str(id),
        "benchmark_kind" -> Json.str(benchmarkKind),
        "suite_id" -> Json.str(suiteId),
        "summary" -> Json.str(summary),
        "baseline_required" -> Json.bool(baselineRequired),
        "checked_by" -> Json.arr(checkedBy.map(Json.str)*)
      )

  final case class BehaviorRegressionRecord(
      id: String,
      suiteId: String,
      summary: String,
      fixturePath: Path,
      expectedRender: String,
      checkedBy: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("behavior-regression"),
        "behavior_regression_id" -> Json.str(id),
        "suite_id" -> Json.str(suiteId),
        "summary" -> Json.str(summary),
        "fixture_path" -> Json.str(fixturePath.toString),
        "expected_render" -> Json.str(expectedRender),
        "checked_by" -> Json.arr(checkedBy.map(Json.str)*)
      )

  final case class TestStatus(testId: String, status: String, reason: String, detail: Json):
    def toJson: Json =
      Json.obj(
        "test_id" -> Json.str(testId),
        "status" -> Json.str(status),
        "reason" -> Json.str(reason),
        "detail" -> detail
      )

  final case class BenchmarkStatus(benchmarkId: String, status: String, reason: String, detail: Json):
    def toJson: Json =
      Json.obj(
        "benchmark_id" -> Json.str(benchmarkId),
        "status" -> Json.str(status),
        "reason" -> Json.str(reason),
        "detail" -> detail
      )

  final case class BehaviorRegressionStatus(
      behaviorRegressionId: String,
      status: String,
      reason: String,
      detail: Json
  ):
    def toJson: Json =
      Json.obj(
        "behavior_regression_id" -> Json.str(behaviorRegressionId),
        "status" -> Json.str(status),
        "reason" -> Json.str(reason),
        "detail" -> detail
      )

  private val repoRoot = Path.of(sys.props("user.dir")).toAbsolutePath.normalize
  private val testRecords = List(
    TestRecord(
      id = "test.workspace-typecheck-smoke",
      testKind = "workspace-smoke",
      summary = "Typecheck every `.veri` file reachable from the target workspace path as a deterministic smoke test.",
      targetScope = "workspace-path",
      checkedBy = List("workspace-validation.typecheck")
    )
  ).map(record => record.id -> record).toMap
  private val benchmarkRecords = List(
    BenchmarkRecord(
      id = "benchmark.performance-envelope",
      benchmarkKind = "toolchain-envelope",
      suiteId = "bootstrap-performance-v0",
      summary = "Run the bootstrap compile/run performance envelope suite for the current backend and report machine-readable timings without overstating native support.",
      baselineRequired = true,
      checkedBy = List("benchmark.performance-envelope")
    )
  ).map(record => record.id -> record).toMap
  private val behaviorRegressionRecords = List(
    BehaviorRegressionRecord(
      id = "behavior.example-pure-identity",
      suiteId = "bootstrap-behavior-v0",
      summary = "The canonical pure identity example continues to run with the stable golden result payload.",
      fixturePath = repoRoot.resolve("examples/pure_identity.veri"),
      expectedRender = """{"status":"ok","module":"pure_identity","result":"42","output":[]}""",
      checkedBy = List("release-gate", "migration.validate")
    ),
    BehaviorRegressionRecord(
      id = "behavior.example-string-io",
      suiteId = "bootstrap-behavior-v0",
      summary = "The canonical string I/O example keeps its stable runtime result and observable output.",
      fixturePath = repoRoot.resolve("examples/string_io.veri"),
      expectedRender = """{"status":"ok","module":"string_io","result":"hello!","output":["hello"]}""",
      checkedBy = List("release-gate", "migration.validate")
    )
  ).map(regression => regression.id -> regression).toMap
  private val knownTestIds = testRecords.keySet
  private val knownBenchmarkIds = benchmarkRecords.keySet
  private val knownBehaviorRegressionIds = behaviorRegressionRecords.keySet

  def validateTestIds(ids: List[String]): Either[VeriqenError, List[String]] =
    validateIds(ids.distinct.sorted, knownTestIds, "maintainer.unknown-test", "test")

  def validateBenchmarkIds(ids: List[String]): Either[VeriqenError, List[String]] =
    validateIds(ids.distinct.sorted, knownBenchmarkIds, "maintainer.unknown-benchmark", "benchmark")

  def validateBehaviorRegressionIds(ids: List[String]): Either[VeriqenError, List[String]] =
    validateIds(
      ids.distinct.sorted,
      knownBehaviorRegressionIds,
      "maintainer.unknown-behavior-regression",
      "behavior regression"
    )

  def runTests(targetPath: Path, ids: List[String]): Either[VeriqenError, List[TestStatus]] =
    validateTestIds(ids).flatMap { normalizedIds =>
      normalizedIds.foldLeft[Either[VeriqenError, List[TestStatus]]](Right(Nil)) { (acc, id) =>
        for
          items <- acc
          status <- runTest(targetPath, id)
        yield items :+ status
      }
    }

  def runBenchmarks(ids: List[String]): Either[VeriqenError, List[BenchmarkStatus]] =
    validateBenchmarkIds(ids).flatMap { normalizedIds =>
      normalizedIds.foldLeft[Either[VeriqenError, List[BenchmarkStatus]]](Right(Nil)) { (acc, id) =>
        for
          items <- acc
          status <- runBenchmark(id)
        yield items :+ status
      }
    }

  def runBehaviorRegressions(ids: List[String]): Either[VeriqenError, List[BehaviorRegressionStatus]] =
    validateBehaviorRegressionIds(ids).flatMap { normalizedIds =>
      normalizedIds.foldLeft[Either[VeriqenError, List[BehaviorRegressionStatus]]](Right(Nil)) { (acc, id) =>
        for
          items <- acc
          status <- runBehaviorRegression(id)
        yield items :+ status
      }
    }

  def test(id: String): Either[VeriqenError, Json] =
    testRecords
      .get(id)
      .map(_.toJson)
      .toRight(
        VeriqenError(
          "maintainer.unknown-test",
          ErrorCategory.Maintainer,
          s"Unknown test '$id'",
          None
        )
      )

  def benchmark(id: String): Either[VeriqenError, Json] =
    benchmarkRecords
      .get(id)
      .map(_.toJson)
      .toRight(
        VeriqenError(
          "maintainer.unknown-benchmark",
          ErrorCategory.Maintainer,
          s"Unknown benchmark '$id'",
          None
        )
      )

  def behaviorRegression(id: String): Either[VeriqenError, Json] =
    behaviorRegressionRecords
      .get(id)
      .map(_.toJson)
      .toRight(
        VeriqenError(
          "maintainer.unknown-behavior-regression",
          ErrorCategory.Maintainer,
          s"Unknown behavior regression '$id'",
          None
        )
      )

  def tests(ids: List[String]): Either[VeriqenError, List[TestRecord]] =
    validateTestIds(ids).map(_.flatMap(testRecords.get))

  def benchmarks(ids: List[String]): Either[VeriqenError, List[BenchmarkRecord]] =
    validateBenchmarkIds(ids).map(_.flatMap(benchmarkRecords.get))

  def behaviorRegressions(ids: List[String]): Either[VeriqenError, List[BehaviorRegressionRecord]] =
    validateBehaviorRegressionIds(ids).map(_.flatMap(behaviorRegressionRecords.get))

  private def runTest(targetPath: Path, id: String): Either[VeriqenError, TestStatus] =
    id match
      case "test.workspace-typecheck-smoke" =>
        WorkspaceValidation.typecheck(targetPath).map { result =>
          TestStatus(id, result.status, result.reason, result.detail)
        }
      case other =>
        Left(VeriqenError("maintainer.unknown-test", ErrorCategory.Maintainer, s"Unknown test '$other'", None))

  private def runBenchmark(id: String): Either[VeriqenError, BenchmarkStatus] =
    id match
      case "benchmark.performance-envelope" =>
        PerformanceBenchmark.envelope() match
          case Right(report) =>
            Right(BenchmarkStatus(id, "passed", "Benchmark envelope executed successfully.", report))
          case Left(error) =>
            Right(BenchmarkStatus(id, "failed", error.message, error.toJson))
      case other =>
        Left(VeriqenError("maintainer.unknown-benchmark", ErrorCategory.Maintainer, s"Unknown benchmark '$other'", None))

  private def runBehaviorRegression(id: String): Either[VeriqenError, BehaviorRegressionStatus] =
    behaviorRegressionRecords.get(id) match
      case Some(regression) =>
        if !java.nio.file.Files.exists(regression.fixturePath) then
          Right(
            BehaviorRegressionStatus(
              id,
              "failed",
              s"Behavior regression fixture '${regression.fixturePath}' was not found.",
              Json.obj("file" -> Json.str(regression.fixturePath.toString))
            )
          )
        else
          Main.dispatch(List("run", regression.fixturePath.toString)) match
            case Right(actualJson) =>
              val actualRender = actualJson.render
              Right(
                BehaviorRegressionStatus(
                  id,
                  if actualRender == regression.expectedRender then "passed" else "failed",
                  if actualRender == regression.expectedRender then
                    "Behavior regression matched the canonical golden output."
                  else "Behavior regression diverged from the canonical golden output.",
                  Json.obj(
                    "file" -> Json.str(regression.fixturePath.toString),
                    "expected_render" -> Json.str(regression.expectedRender),
                    "actual" -> actualJson
                  )
                )
              )
            case Left(error) =>
              Right(
                BehaviorRegressionStatus(
                  id,
                  "failed",
                  s"Behavior regression execution failed: ${error.message}",
                  Json.obj(
                    "file" -> Json.str(regression.fixturePath.toString),
                    "diagnostic" -> error.toJson
                  )
                )
              )
      case None =>
        Left(
          VeriqenError(
            "maintainer.unknown-behavior-regression",
            ErrorCategory.Maintainer,
            s"Unknown behavior regression '$id'",
            None
          )
        )

  private def validateIds(
      ids: List[String],
      known: Set[String],
      code: String,
      kind: String
  ): Either[VeriqenError, List[String]] =
    ids.foldLeft[Either[VeriqenError, List[String]]](Right(Nil)) {
      case (Right(acc), id) if known.contains(id) =>
        Right(acc :+ id)
      case (Right(_), id) =>
        Left(VeriqenError(code, ErrorCategory.Maintainer, s"Unknown $kind '$id'", None))
      case (left @ Left(_), _) =>
        left
    }
