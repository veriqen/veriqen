package veriqen

import java.nio.file.Path

object BenchmarkCli:
  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "benchmark" :: "envelope" :: "--format" :: "json" :: Nil =>
        Some(PerformanceBenchmark.envelope())
      case "benchmark" :: "envelope" :: _ =>
        Some(
          Left(
            VeriqenError(
              "cli.usage",
              ErrorCategory.Cli,
              "Usage: veriqen benchmark envelope --format json",
              None
            )
          )
        )
      case _ =>
        None

object PerformanceBenchmark:
  private val SuiteId = "bootstrap-performance-v0"
  private val Profile = "bootstrap-interpreter"
  private val DefaultNativePolicy = "fast-first-minimal-optimization"
  private val Iterations = 3
  private val RepoRoot = Path.of(sys.props("user.dir")).toAbsolutePath.normalize

  private final case class Workload(id: String, kind: String, path: Path)
  private final case class Measurement(
      workload: Workload,
      iterations: Int,
      minDurationNanos: Long,
      medianDurationNanos: Long,
      maxDurationNanos: Long
  ):
    def toJson: Json =
      Json.obj(
        "workload_id" -> Json.str(workload.id),
        "workload_kind" -> Json.str(workload.kind),
        "path" -> Json.str(workload.path.toString),
        "iterations" -> Json.num(iterations),
        "min_duration_nanos" -> Json.num(minDurationNanos),
        "median_duration_nanos" -> Json.num(medianDurationNanos),
        "max_duration_nanos" -> Json.num(maxDurationNanos)
      )

  private val workloads = List(
    Workload("compile::pure_identity", "compile", RepoRoot.resolve("tests/programs/ok/pure_identity.veri")),
    Workload("compile::use_option_main", "compile", RepoRoot.resolve("examples/use_option_main.veri")),
    Workload("run::string_io", "run", RepoRoot.resolve("examples/string_io.veri")),
    Workload("run::use_option_main", "run", RepoRoot.resolve("examples/use_option_main.veri"))
  )

  def envelope(): Either[VeriqenError, Json] =
    workloads.foldLeft[Either[VeriqenError, List[Measurement]]](Right(Nil)) {
      case (Right(acc), workload) =>
        measure(workload).map(acc :+ _)
      case (left @ Left(_), _) =>
        left
    }.map(reportJson)

  private def measure(workload: Workload): Either[VeriqenError, Measurement] =
    repeat(Iterations) {
      val start = System.nanoTime()
      execute(workload).map { _ =>
        math.max(1L, System.nanoTime() - start)
      }
    }.map { durations =>
      val sorted = durations.sorted
      Measurement(
        workload = workload,
        iterations = Iterations,
        minDurationNanos = sorted.head,
        medianDurationNanos = sorted(sorted.length / 2),
        maxDurationNanos = sorted.last
      )
    }

  private def execute(workload: Workload): Either[VeriqenError, Unit] =
    workload.kind match
      case "compile" =>
        Driver.compile(workload.path).map(_ => ())
      case "run" =>
        Driver.compile(workload.path).flatMap(compilation => Interpreter.run(compilation.checked, compilation.allChecked).map(_ => ()))
      case other =>
        Left(
          VeriqenError(
            "benchmark.unknown-workload-kind",
            ErrorCategory.Cli,
            s"Unknown benchmark workload kind '$other'",
            None
          )
        )

  private def repeat[A](count: Int)(step: => Either[VeriqenError, A]): Either[VeriqenError, List[A]] =
    (1 to count).foldLeft[Either[VeriqenError, List[A]]](Right(Nil)) {
      case (Right(acc), _) => step.map(acc :+ _)
      case (left @ Left(_), _) => left
    }

  private def reportJson(measurements: List[Measurement]): Json =
    val compileMeasurements = measurements.filter(_.workload.kind == "compile")
    val runMeasurements = measurements.filter(_.workload.kind == "run")
    Json.obj(
      "schema_version" -> Json.str("1"),
      "kind" -> Json.str("performance-envelope-report"),
      "suite_id" -> Json.str(SuiteId),
      "toolchain_version" -> Json.str(MigrationCli.CurrentToolchainVersion),
      "profile" -> Json.str(Profile),
      "default_native_policy" -> Json.str(DefaultNativePolicy),
      "notes" -> Json.arr(
        Json.str("bootstrap interpreter baseline; native backend pending"),
        Json.str("default native policy remains fast-first with heavier optimization opt-in")
      ),
      "workloads" -> Json.arr(measurements.map(_.toJson)*),
      "summary" -> Json.obj(
        "workload_count" -> Json.num(measurements.length),
        "compile_workload_count" -> Json.num(compileMeasurements.length),
        "run_workload_count" -> Json.num(runMeasurements.length),
        "total_median_duration_nanos" -> Json.num(measurements.map(_.medianDurationNanos).sum)
      )
    )
