package veriqen

import java.nio.file.Path

object ReleaseAcceptanceChecks:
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

  private val knownTestIds = Set("test.workspace-typecheck-smoke")
  private val knownBenchmarkIds = Set("benchmark.performance-envelope")

  def validateTestIds(ids: List[String]): Either[VeriqenError, List[String]] =
    validateIds(ids.distinct.sorted, knownTestIds, "maintainer.unknown-test", "test")

  def validateBenchmarkIds(ids: List[String]): Either[VeriqenError, List[String]] =
    validateIds(ids.distinct.sorted, knownBenchmarkIds, "maintainer.unknown-benchmark", "benchmark")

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
