package veriqen

import java.nio.file.{Files, Path}

object BenchmarkCli:
  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "benchmark" :: "envelope" :: "--format" :: "json" :: Nil =>
        Some(PerformanceBenchmark.envelope())
      case "benchmark" :: "compare" :: "--baseline" :: baseline :: "--format" :: "json" :: Nil =>
        Some(PerformanceBenchmark.compare(Path.of(baseline)))
      case "benchmark" :: "gate" :: "--baseline" :: baseline :: "--profile" :: profile :: "--format" :: "json" :: Nil =>
        Some(PerformanceBenchmark.gate(Path.of(baseline), profile))
      case "benchmark" :: "envelope" :: _ =>
        Some(
          Left(
            VeriqenError(
              "cli.usage",
              ErrorCategory.Cli,
              "Usage: veriqen benchmark envelope --format json | veriqen benchmark compare --baseline <report.json> --format json | veriqen benchmark gate --baseline <report.json> --profile <default|strict> --format json",
              None
            )
          )
        )
      case "benchmark" :: "compare" :: _ | "benchmark" :: "gate" :: _ =>
        Some(
          Left(
            VeriqenError(
              "cli.usage",
              ErrorCategory.Cli,
              "Usage: veriqen benchmark envelope --format json | veriqen benchmark compare --baseline <report.json> --format json | veriqen benchmark gate --baseline <report.json> --profile <default|strict> --format json",
              None
            )
          )
        )
      case _ =>
        None

object PerformanceBenchmark:
  private val SuiteId = "bootstrap-performance-v0"
  private val Profile = "bootstrap-interpreter"
  private val BackendKind = "interpreter"
  private val BackendPolicy = "interpreter-first-maintenance"
  private val Iterations = 3
  private val RepoRoot = Path.of(sys.props("user.dir")).toAbsolutePath.normalize
  private val SupportedSchemaVersion = "1"

  private final case class GateProfile(id: String, maxCompileRegressionPct: Int, maxRunRegressionPct: Int)
  final case class GateResult(
      passed: Boolean,
      activeValidationIds: List[String],
      failedValidationIds: List[String],
      json: Json
  )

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

  private final case class Report(
      suiteId: String,
      toolchainVersion: String,
      profile: String,
      backendKind: String,
      backendPolicy: String,
      notes: List[String],
      workloads: List[Measurement]
  ):
    def toJson: Json =
      val compileMeasurements = workloads.filter(_.workload.kind == "compile")
      val runMeasurements = workloads.filter(_.workload.kind == "run")
      Json.obj(
        "schema_version" -> Json.str(SupportedSchemaVersion),
        "kind" -> Json.str("performance-envelope-report"),
        "suite_id" -> Json.str(suiteId),
        "toolchain_version" -> Json.str(toolchainVersion),
        "profile" -> Json.str(profile),
        "backend_kind" -> Json.str(backendKind),
        "backend_policy" -> Json.str(backendPolicy),
        "notes" -> Json.arr(notes.map(Json.str)*),
        "workloads" -> Json.arr(workloads.map(_.toJson)*),
        "summary" -> Json.obj(
          "workload_count" -> Json.num(workloads.length),
          "compile_workload_count" -> Json.num(compileMeasurements.length),
          "run_workload_count" -> Json.num(runMeasurements.length),
          "total_median_duration_nanos" -> Json.num(workloads.map(_.medianDurationNanos).sum)
        )
      )

  private final case class WorkloadComparison(
      workloadId: String,
      workloadKind: String,
      baselineMedianNanos: Long,
      currentMedianNanos: Long,
      regressionPct: Long
  ):
    def toJson: Json =
      Json.obj(
        "workload_id" -> Json.str(workloadId),
        "workload_kind" -> Json.str(workloadKind),
        "baseline_median_duration_nanos" -> Json.num(baselineMedianNanos),
        "current_median_duration_nanos" -> Json.num(currentMedianNanos),
        "regression_pct" -> Json.num(regressionPct)
      )

  private val gateProfiles: Map[String, GateProfile] =
    List(
      GateProfile("default", maxCompileRegressionPct = 50, maxRunRegressionPct = 100),
      GateProfile("strict", maxCompileRegressionPct = 10, maxRunRegressionPct = 25)
    ).map(profile => profile.id -> profile).toMap

  private val workloads = List(
    Workload("compile::pure_identity", "compile", RepoRoot.resolve("tests/programs/ok/pure_identity.veri")),
    Workload("compile::use_option_main", "compile", RepoRoot.resolve("examples/use_option_main.veri")),
    Workload("run::string_io", "run", RepoRoot.resolve("examples/string_io.veri")),
    Workload("run::use_option_main", "run", RepoRoot.resolve("examples/use_option_main.veri"))
  )

  def envelope(): Either[VeriqenError, Json] =
    envelopeReport().map(_.toJson)

  def compare(baselinePath: Path): Either[VeriqenError, Json] =
    for
      current <- envelopeReport()
      baseline <- loadReport(baselinePath)
      comparisons <- compareReports(current, baseline)
    yield comparisonJson(current, baselinePath, comparisons)

  def gate(baselinePath: Path, profileId: String): Either[VeriqenError, Json] =
    gateResult(
      loadReport(baselinePath).map(_ -> baselinePath.toAbsolutePath.normalize.toString),
      profileId,
      performanceValidationIds
    ).map(_.json)

  def releaseGate(
      baselineResource: String,
      profileId: String,
      activeValidationIds: List[String]
  ): Either[VeriqenError, GateResult] =
    gateResult(loadResourceReport(baselineResource).map(_ -> baselineResource), profileId, activeValidationIds)

  def validateReleaseBaselineResource(baselineResource: String): Either[VeriqenError, Json] =
    loadResourceReport(baselineResource).map { report =>
      Json.obj(
        "schema_version" -> Json.str(SupportedSchemaVersion),
        "kind" -> Json.str("performance-baseline-validation"),
        "status" -> Json.str("ok"),
        "baseline_path" -> Json.str(baselineResource),
        "suite_id" -> Json.str(report.suiteId),
        "profile" -> Json.str(report.profile),
        "backend_kind" -> Json.str(report.backendKind),
        "backend_policy" -> Json.str(report.backendPolicy),
        "workload_count" -> Json.num(report.workloads.length)
      )
    }

  def validateGateProfile(profileId: String): Either[VeriqenError, Json] =
    gateProfiles
      .get(profileId)
      .toRight(error("benchmark.unknown-profile", s"Unknown benchmark profile '$profileId'"))
      .map { profile =>
        Json.obj(
          "schema_version" -> Json.str(SupportedSchemaVersion),
          "kind" -> Json.str("performance-profile-validation"),
          "status" -> Json.str("ok"),
          "profile" -> Json.str(profile.id),
          "thresholds" -> Json.obj(
            "compile_regression_pct_max" -> Json.num(profile.maxCompileRegressionPct),
            "run_regression_pct_max" -> Json.num(profile.maxRunRegressionPct)
          )
        )
      }

  def performanceValidationIds: List[String] =
    List("compile-latency-check", "runtime-envelope-check")

  private def gateResult(
      baseline: Either[VeriqenError, (Report, String)],
      profileId: String,
      activeValidationIds: List[String]
  ): Either[VeriqenError, GateResult] =
    for
      profile <- gateProfiles.get(profileId).toRight(error("benchmark.unknown-profile", s"Unknown benchmark profile '$profileId'"))
      current <- envelopeReport()
      (baselineReport, baselineLabel) <- baseline
      comparisons <- compareReports(current, baselineReport)
      normalizedActiveValidationIds = activeValidationIds.distinct.sorted
      failedValidationIds = failedValidationIdsFor(profile, comparisons, normalizedActiveValidationIds)
      json = gateJson(profile, current, baselineLabel, comparisons, normalizedActiveValidationIds, failedValidationIds)
    yield GateResult(failedValidationIds.isEmpty, normalizedActiveValidationIds, failedValidationIds, json)

  private def envelopeReport(): Either[VeriqenError, Report] =
    workloads.foldLeft[Either[VeriqenError, List[Measurement]]](Right(Nil)) {
      case (Right(acc), workload) =>
        measure(workload).map(acc :+ _)
      case (left @ Left(_), _) =>
        left
    }.map { measurements =>
      Report(
        suiteId = SuiteId,
        toolchainVersion = MigrationCli.CurrentToolchainVersion,
        profile = Profile,
        backendKind = BackendKind,
        backendPolicy = BackendPolicy,
        notes = List(
          "bootstrap interpreter baseline; native backend pending",
          "native-backend targets remain future policy, not current benchmark guarantees"
        ),
        workloads = measurements
      )
    }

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

  private def compareReports(current: Report, baseline: Report): Either[VeriqenError, List[WorkloadComparison]] =
    if baseline.suiteId != SuiteId then
      Left(error("benchmark.invalid-baseline", s"Expected suite '$SuiteId' but found '${baseline.suiteId}'"))
    else
      current.workloads.foldLeft[Either[VeriqenError, List[WorkloadComparison]]](Right(Nil)) {
        case (Right(acc), measurement) =>
          baseline.workloads.find(_.workload.id == measurement.workload.id) match
            case None =>
              Left(error("benchmark.invalid-baseline", s"Baseline is missing workload '${measurement.workload.id}'"))
            case Some(baselineMeasurement) =>
              val regressionPct =
                if measurement.medianDurationNanos <= baselineMeasurement.medianDurationNanos then 0L
                else ((measurement.medianDurationNanos - baselineMeasurement.medianDurationNanos) * 100L) / baselineMeasurement.medianDurationNanos
              Right(
                acc :+ WorkloadComparison(
                  workloadId = measurement.workload.id,
                  workloadKind = measurement.workload.kind,
                  baselineMedianNanos = baselineMeasurement.medianDurationNanos,
                  currentMedianNanos = measurement.medianDurationNanos,
                  regressionPct = regressionPct
                )
              )
        case (left @ Left(_), _) =>
          left
      }

  private def comparisonJson(current: Report, baselinePath: Path, comparisons: List[WorkloadComparison]): Json =
    val absoluteBaseline = baselinePath.toAbsolutePath.normalize
    Json.obj(
      "schema_version" -> Json.str(SupportedSchemaVersion),
      "kind" -> Json.str("performance-envelope-comparison"),
      "suite_id" -> Json.str(current.suiteId),
      "toolchain_version" -> Json.str(current.toolchainVersion),
      "profile" -> Json.str(current.profile),
      "backend_kind" -> Json.str(current.backendKind),
      "backend_policy" -> Json.str(current.backendPolicy),
      "baseline_path" -> Json.str(absoluteBaseline.toString),
      "comparisons" -> Json.arr(comparisons.map(_.toJson)*),
      "summary" -> Json.obj(
        "workload_count" -> Json.num(comparisons.length),
        "max_compile_regression_pct" -> Json.num(maxRegressionPct(comparisons, "compile")),
        "max_run_regression_pct" -> Json.num(maxRegressionPct(comparisons, "run"))
      )
    )

  private def gateJson(
      profile: GateProfile,
      current: Report,
      baselineLabel: String,
      comparisons: List[WorkloadComparison],
      activeValidationIds: List[String],
      failedValidationIds: List[String]
  ): Json =
    val maxCompileRegressionPct = maxRegressionPct(comparisons, "compile")
    val maxRunRegressionPct = maxRegressionPct(comparisons, "run")
    val failedChecks = List(
      if failedValidationIds.contains("compile-latency-check") then
        Some(
          Json.obj(
            "metric" -> Json.str("compile_regression_pct"),
            "actual_pct" -> Json.num(maxCompileRegressionPct),
            "maximum_pct" -> Json.num(profile.maxCompileRegressionPct)
          )
        )
      else None,
      if failedValidationIds.contains("runtime-envelope-check") then
        Some(
          Json.obj(
            "metric" -> Json.str("run_regression_pct"),
            "actual_pct" -> Json.num(maxRunRegressionPct),
            "maximum_pct" -> Json.num(profile.maxRunRegressionPct)
          )
        )
      else None
    ).flatten

    Json.obj(
      "schema_version" -> Json.str(SupportedSchemaVersion),
      "kind" -> Json.str("performance-gate-report"),
      "suite_id" -> Json.str(current.suiteId),
      "toolchain_version" -> Json.str(current.toolchainVersion),
      "backend_kind" -> Json.str(current.backendKind),
      "backend_policy" -> Json.str(current.backendPolicy),
      "profile" -> Json.str(profile.id),
      "baseline_path" -> Json.str(baselineLabel),
      "active_validation_ids" -> Json.arr(activeValidationIds.map(Json.str)*),
      "status" -> Json.str(if failedChecks.isEmpty then "passed" else "failed"),
      "thresholds" -> Json.obj(
        "compile_regression_pct_max" -> Json.num(profile.maxCompileRegressionPct),
        "run_regression_pct_max" -> Json.num(profile.maxRunRegressionPct)
      ),
      "metrics" -> Json.obj(
        "max_compile_regression_pct" -> Json.num(maxCompileRegressionPct),
        "max_run_regression_pct" -> Json.num(maxRunRegressionPct)
      ),
      "failed_checks" -> Json.arr(failedChecks*),
      "comparisons" -> Json.arr(comparisons.map(_.toJson)*)
    )

  private def failedValidationIdsFor(
      profile: GateProfile,
      comparisons: List[WorkloadComparison],
      activeValidationIds: List[String]
  ): List[String] =
    List(
      if activeValidationIds.contains("compile-latency-check") &&
          maxRegressionPct(comparisons, "compile") > profile.maxCompileRegressionPct
      then Some("compile-latency-check")
      else None,
      if activeValidationIds.contains("runtime-envelope-check") &&
          maxRegressionPct(comparisons, "run") > profile.maxRunRegressionPct
      then Some("runtime-envelope-check")
      else None
    ).flatten

  private def maxRegressionPct(comparisons: List[WorkloadComparison], workloadKind: String): Long =
    comparisons.filter(_.workloadKind == workloadKind).map(_.regressionPct).maxOption.getOrElse(0L)

  private def loadReport(path: Path): Either[VeriqenError, Report] =
    if Files.exists(path) then
      Files.readString(path) match
        case source =>
          for
            json <- JsonParser.parse(source).left.map(jsonErrorToBenchmark)
            report <- parseReport(json)
          yield report
    else Left(error("benchmark.baseline-not-found", s"Baseline report '$path' does not exist"))

  private def loadResourceReport(resourcePath: String): Either[VeriqenError, Report] =
    Option(getClass.getResourceAsStream(resourcePath)) match
      case Some(stream) =>
        try
          val source = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
          for
            json <- JsonParser.parse(source).left.map(jsonErrorToBenchmark)
            report <- parseReport(json)
          yield report
        finally
          stream.close()
      case None =>
        Left(error("benchmark.baseline-not-found", s"Baseline resource '$resourcePath' does not exist"))

  private def parseReport(json: Json): Either[VeriqenError, Report] =
    for
      root <- asObject(json, "performance report root")
      _ <- expectString(root, "schema_version", SupportedSchemaVersion)
      _ <- expectString(root, "kind", "performance-envelope-report")
      suiteId <- stringField(root, "suite_id")
      toolchainVersion <- stringField(root, "toolchain_version")
      profile <- stringField(root, "profile")
      backendKind <- stringField(root, "backend_kind")
      backendPolicy <- stringField(root, "backend_policy")
      notes <- stringArrayField(root, "notes")
      workloadValues <- arrayField(root, "workloads")
      measurements <- sequence(workloadValues.map(parseMeasurement))
    yield Report(suiteId, toolchainVersion, profile, backendKind, backendPolicy, notes, measurements)

  private def parseMeasurement(json: Json): Either[VeriqenError, Measurement] =
    for
      root <- asObject(json, "performance workload")
      workloadId <- stringField(root, "workload_id")
      workloadKind <- stringField(root, "workload_kind")
      path <- stringField(root, "path")
      iterations <- longField(root, "iterations")
      minDurationNanos <- longField(root, "min_duration_nanos")
      medianDurationNanos <- longField(root, "median_duration_nanos")
      maxDurationNanos <- longField(root, "max_duration_nanos")
    yield Measurement(
      workload = Workload(workloadId, workloadKind, Path.of(path)),
      iterations = iterations.toInt,
      minDurationNanos = minDurationNanos,
      medianDurationNanos = medianDurationNanos,
      maxDurationNanos = maxDurationNanos
    )

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ => Left(error("benchmark.invalid-json", s"Expected object for $context"))

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    stringField(root, key).flatMap { value =>
      if value == expected then Right(())
      else Left(error("benchmark.invalid-json", s"Expected '$key' to be '$expected' but found '$value'"))
    }

  private def stringField(root: Map[String, Json], key: String): Either[VeriqenError, String] =
    root.get(key) match
      case Some(Json.JStr(value)) => Right(value)
      case Some(_) => Left(error("benchmark.invalid-json", s"Expected string field '$key'"))
      case None => Left(error("benchmark.invalid-json", s"Missing required field '$key'"))

  private def longField(root: Map[String, Json], key: String): Either[VeriqenError, Long] =
    root.get(key) match
      case Some(Json.JNum(value)) => Right(value)
      case Some(_) => Left(error("benchmark.invalid-json", s"Expected numeric field '$key'"))
      case None => Left(error("benchmark.invalid-json", s"Missing required field '$key'"))

  private def arrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[Json]] =
    root.get(key) match
      case Some(Json.JArr(values)) => Right(values)
      case Some(_) => Left(error("benchmark.invalid-json", s"Expected array field '$key'"))
      case None => Left(error("benchmark.invalid-json", s"Missing required field '$key'"))

  private def stringArrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[String]] =
    arrayField(root, key).flatMap(sequenceStringValues)

  private def sequenceStringValues(values: List[Json]): Either[VeriqenError, List[String]] =
    sequence(values.map {
      case Json.JStr(value) => Right(value)
      case _ => Left(error("benchmark.invalid-json", "Expected string array item"))
    })

  private def sequence[A](values: List[Either[VeriqenError, A]]): Either[VeriqenError, List[A]] =
    values.foldRight[Either[VeriqenError, List[A]]](Right(Nil)) { (item, acc) =>
      for
        head <- item
        tail <- acc
      yield head :: tail
    }

  private def jsonErrorToBenchmark(error: VeriqenError): VeriqenError =
    error.copy(category = ErrorCategory.Cli, code = error.code.replace("json.", "benchmark.json."))

  private def error(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Cli, message, None)
