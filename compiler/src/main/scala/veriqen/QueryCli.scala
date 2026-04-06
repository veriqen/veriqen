package veriqen

import java.nio.file.{Files, Path}

object QueryCli:
  private val SupportedSchemaVersion = "1"

  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "query" :: "release-index" :: rest =>
        Some(releaseIndex(rest))
      case "query" :: "release-pair" :: rest =>
        Some(releasePair(rest))
      case "query" :: "release-gate" :: targetPath :: rest =>
        Some(releaseGate(targetPath, rest))
      case "query" :: "package" :: targetPath :: rest =>
        Some(packageStatus(targetPath, rest))
      case "query" :: "entity" :: entityId :: rest =>
        Some(entity(entityId, rest))
      case "query" :: "pass-contract" :: passId :: rest =>
        Some(passContract(passId, rest))
      case "query" :: "validation" :: validationId :: rest =>
        Some(validation(validationId, rest))
      case "query" :: "test" :: testId :: rest =>
        Some(test(testId, rest))
      case "query" :: "benchmark" :: benchmarkId :: rest =>
        Some(benchmark(benchmarkId, rest))
      case "query" :: "behavior-regression" :: behaviorRegressionId :: rest =>
        Some(behaviorRegression(behaviorRegressionId, rest))
      case "query" :: "invariant" :: invariantId :: rest =>
        Some(invariant(invariantId, rest))
      case "query" :: "unsafe-boundary" :: boundaryId :: rest =>
        Some(unsafeBoundary(boundaryId, rest))
      case "query" :: "impact" :: entityId :: rest =>
        Some(impact(entityId, rest))
      case _ =>
        None

  private def releaseGate(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--from", "--to", "--format", "--schema-version"))
      fromVersion <- requiredOption(options, "--from", "query release-gate")
      toVersion <- requiredOption(options, "--to", "query release-gate")
      _ <- validateCommonOptions(options)
      targetPath <- resolveExistingPath(target)
      gate <- ReleaseRegistry.releaseGate(targetPath, fromVersion, toVersion)
    yield gate

  private def packageStatus(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      targetPath <- resolveExistingPath(target)
      status <- PackageManifest.statusJson(targetPath)
    yield status

  private def releasePair(args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--from", "--to", "--format", "--schema-version"))
      fromVersion <- requiredOption(options, "--from", "query release-pair")
      toVersion <- requiredOption(options, "--to", "query release-pair")
      _ <- validateCommonOptions(options)
      record <- ReleaseRegistry.releasePair(fromVersion, toVersion)
    yield record

  private def releaseIndex(args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- ReleaseRegistry.releaseIndex
    yield record

  private def passContract(passId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      contract <- MaintainerMetadata.passContract(passId)
    yield contract

  private def entity(entityId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- MaintainerMetadata.entity(entityId)
    yield record

  private def validation(validationId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- MaintainerMetadata.validation(validationId)
    yield record

  private def test(testId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- ReleaseAcceptanceChecks.test(testId)
    yield record

  private def benchmark(benchmarkId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- ReleaseAcceptanceChecks.benchmark(benchmarkId)
    yield record

  private def behaviorRegression(behaviorRegressionId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- ReleaseAcceptanceChecks.behaviorRegression(behaviorRegressionId)
    yield record

  private def invariant(invariantId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- MaintainerMetadata.invariant(invariantId)
    yield record

  private def unsafeBoundary(boundaryId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--format", "--schema-version"))
      _ <- validateCommonOptions(options)
      record <- MaintainerMetadata.unsafeBoundary(boundaryId)
    yield record

  private def impact(entityId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(args, Set("--from", "--to", "--format", "--schema-version", "--target"))
      fromVersion <- requiredOption(options, "--from", "query impact")
      toVersion <- requiredOption(options, "--to", "query impact")
      _ <- validateCommonOptions(options)
      targetPath <- optionalExistingPath(options.get("--target"))
      summary <- ReleaseRegistry.impactSummary(entityId, fromVersion, toVersion, targetPath)
    yield summary

  private def parseOptions(
      args: List[String],
      allowedValueFlags: Set[String]
  ): Either[VeriqenError, Map[String, String]] =
    def loop(rest: List[String], acc: Map[String, String]): Either[VeriqenError, Map[String, String]] =
      rest match
        case Nil => Right(acc)
        case flag :: Nil if flag.startsWith("--") =>
          Left(queryError("maintainer.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: tail if allowedValueFlags.contains(flag) && value.startsWith("--") =>
          Left(queryError("maintainer.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: tail if allowedValueFlags.contains(flag) =>
          if acc.contains(flag) then Left(queryError("maintainer.duplicate-flag", s"Duplicate flag '$flag'"))
          else loop(tail, acc.updated(flag, value))
        case flag :: _ if flag.startsWith("--") =>
          Left(queryError("maintainer.unknown-flag", s"Unknown flag '$flag'"))
        case token :: _ =>
          Left(queryError("maintainer.unexpected-argument", s"Unexpected argument '$token'"))

    loop(args, Map.empty)

  private def requiredOption(
      options: Map[String, String],
      key: String,
      command: String
  ): Either[VeriqenError, String] =
    options
      .get(key)
      .toRight(queryError("maintainer.missing-required-flag", s"Missing required flag '$key' for $command"))

  private def validateCommonOptions(options: Map[String, String]): Either[VeriqenError, Unit] =
    for
      _ <- validateFormat(options.get("--format"))
      _ <- validateSchemaVersion(options.get("--schema-version"))
    yield ()

  private def validateFormat(format: Option[String]): Either[VeriqenError, Unit] =
    format.getOrElse("json") match
      case "json" => Right(())
      case other => Left(queryError("maintainer.unsupported-format", s"Unsupported format '$other'; only json is available"))

  private def validateSchemaVersion(schemaVersion: Option[String]): Either[VeriqenError, Unit] =
    schemaVersion.getOrElse(SupportedSchemaVersion) match
      case SupportedSchemaVersion => Right(())
      case other =>
        Left(
          queryError(
            "maintainer.unsupported-schema-version",
            s"Unsupported schema version '$other'; supported version is $SupportedSchemaVersion"
          )
        )

  private def resolveExistingPath(target: String): Either[VeriqenError, Path] =
    val path = Path.of(target).toAbsolutePath.normalize
    if Files.exists(path) then Right(path)
    else Left(queryError("maintainer.path-not-found", s"Path '$target' does not exist"))

  private def optionalExistingPath(target: Option[String]): Either[VeriqenError, Option[Path]] =
    target match
      case Some(path) => resolveExistingPath(path).map(Some(_))
      case None => Right(None)

  private def queryError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Maintainer, message, None)
