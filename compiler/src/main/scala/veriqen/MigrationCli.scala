package veriqen

import java.nio.file.{Files, Path}

object MigrationCli:
  val CurrentToolchainVersion = "0.1.0-dev"
  private val SupportedSchemaVersion = "1"

  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "compat" :: "diff" :: rest =>
        Some(compatDiff(rest))
      case "migrate" :: "status" :: targetPath :: rest =>
        Some(migrateStatus(targetPath, rest))
      case "migrate" :: "plan" :: targetPath :: rest =>
        Some(migratePlan(targetPath, rest))
      case "migrate" :: "explain" :: entityId :: rest =>
        Some(migrateExplain(entityId, rest))
      case "migrate" :: "apply" :: targetPath :: rest =>
        Some(migrateApply(targetPath, rest))
      case "migrate" :: "validate" :: targetPath :: rest =>
        Some(migrateValidate(targetPath, rest))
      case _ =>
        None

  private def compatDiff(args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--from", "--to", "--format", "--schema-version", "--toolchain-version")
      )
      fromVersion <- requiredOption(options.values, "--from", "compat diff")
      toVersion <- requiredOption(options.values, "--to", "compat diff")
      _ <- validateCommonOptions(options)
      semanticDelta <- ReleaseRegistry.semanticDelta(fromVersion, toVersion)
    yield semanticDelta

  private def migratePlan(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--from", "--to", "--format", "--schema-version", "--toolchain-version")
      )
      fromVersion <- requiredOption(options.values, "--from", "migrate plan")
      toVersion <- requiredOption(options.values, "--to", "migrate plan")
      _ <- validateCommonOptions(options)
      targetPath <- resolveExistingPath(target)
      migrationPlan <- ReleaseRegistry.migrationPlan(targetPath, fromVersion, toVersion)
    yield migrationPlan

  private def migrateStatus(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--from", "--to", "--format", "--schema-version", "--toolchain-version")
      )
      fromVersion <- requiredOption(options.values, "--from", "migrate status")
      toVersion <- requiredOption(options.values, "--to", "migrate status")
      _ <- validateCommonOptions(options)
      targetPath <- resolveExistingPath(target)
      migrationStatus <- ReleaseRegistry.migrationStatus(targetPath, fromVersion, toVersion)
    yield migrationStatus

  private def migrateExplain(entityId: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--from", "--to", "--format", "--schema-version", "--toolchain-version", "--target")
      )
      fromVersion <- requiredOption(options.values, "--from", "migrate explain")
      toVersion <- requiredOption(options.values, "--to", "migrate explain")
      _ <- validateCommonOptions(options)
      targetPath <- optionalExistingPath(options.values.get("--target"))
      explanation <- ReleaseRegistry.entityCompatibility(entityId, fromVersion, toVersion, targetPath)
    yield explanation

  private def migrateApply(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--plan", "--format", "--schema-version", "--toolchain-version")
      )
      planPath <- requiredOption(options.values, "--plan", "migrate apply")
      _ <- validateCommonOptions(options)
      plan <- MigrationPlanFile.load(planPath)
      targetPath <- MigrationPlanFile.validateTarget(plan, target)
      report <- MigrationPlanFile.applyReport(plan, targetPath)
    yield report

  private def migrateValidate(target: String, args: List[String]): Either[VeriqenError, Json] =
    for
      options <- parseOptions(
        args,
        Set("--plan", "--format", "--schema-version", "--toolchain-version"),
        Set("--strict")
      )
      planPath <- requiredOption(options.values, "--plan", "migrate validate")
      _ <- validateCommonOptions(options)
      plan <- MigrationPlanFile.load(planPath)
      targetPath <- MigrationPlanFile.validateTarget(plan, target)
      report <- MigrationPlanFile.validateReport(plan, targetPath, options.switches.contains("--strict"))
    yield report

  private def parseOptions(
      args: List[String],
      allowedValueFlags: Set[String],
      allowedSwitchFlags: Set[String] = Set.empty
  ): Either[VeriqenError, ParsedOptions] =
    def loop(rest: List[String], acc: ParsedOptions): Either[VeriqenError, ParsedOptions] =
      rest match
        case Nil =>
          Right(acc)
        case flag :: tail if allowedSwitchFlags.contains(flag) =>
          if acc.switches.contains(flag) then
            Left(migrationError("migration.duplicate-flag", s"Duplicate flag '$flag'"))
          else
            loop(tail, acc.copy(switches = acc.switches + flag))
        case flag :: Nil if flag.startsWith("--") =>
          Left(migrationError("migration.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: tail if allowedValueFlags.contains(flag) && value.startsWith("--") =>
          Left(migrationError("migration.missing-flag-value", s"Missing value for flag '$flag'"))
        case flag :: value :: tail if allowedValueFlags.contains(flag) =>
          if acc.values.contains(flag) then
            Left(migrationError("migration.duplicate-flag", s"Duplicate flag '$flag'"))
          else
            loop(tail, acc.copy(values = acc.values.updated(flag, value)))
        case flag :: _ if flag.startsWith("--") =>
          Left(migrationError("migration.unknown-flag", s"Unknown flag '$flag'"))
        case token :: _ =>
          Left(migrationError("migration.unexpected-argument", s"Unexpected argument '$token'"))

    loop(args, ParsedOptions(Map.empty, Set.empty))

  private def requiredOption(
      options: Map[String, String],
      key: String,
      command: String
  ): Either[VeriqenError, String] =
    options
      .get(key)
      .toRight(migrationError("migration.missing-required-flag", s"Missing required flag '$key' for $command"))

  private def validateCommonOptions(options: ParsedOptions): Either[VeriqenError, Unit] =
    for
      _ <- validateFormat(options.values.get("--format"))
      _ <- validateSchemaVersion(options.values.get("--schema-version"))
      _ <- validateToolchainVersion(options.values.get("--toolchain-version"))
    yield ()

  private def validateFormat(format: Option[String]): Either[VeriqenError, Unit] =
    format.getOrElse("json") match
      case "json" => Right(())
      case other =>
        Left(migrationError("migration.unsupported-format", s"Unsupported format '$other'; only json is available in bootstrap mode"))

  private def validateSchemaVersion(schemaVersion: Option[String]): Either[VeriqenError, Unit] =
    schemaVersion.getOrElse(SupportedSchemaVersion) match
      case SupportedSchemaVersion => Right(())
      case other =>
        Left(
          migrationError(
            "migration.unsupported-schema-version",
            s"Unsupported schema version '$other'; supported version is $SupportedSchemaVersion"
          )
        )

  private def validateToolchainVersion(version: Option[String]): Either[VeriqenError, Unit] =
    version.getOrElse(CurrentToolchainVersion) match
      case CurrentToolchainVersion => Right(())
      case other =>
        Left(
          migrationError(
            "migration.unsupported-toolchain-version",
            s"Unsupported toolchain version '$other'; bootstrap migration commands support $CurrentToolchainVersion only"
          )
        )

  private def resolveExistingPath(target: String): Either[VeriqenError, Path] =
    val path = Path.of(target).toAbsolutePath.normalize
    if Files.exists(path) then Right(path)
    else Left(migrationError("migration.path-not-found", s"Path '$target' does not exist"))

  private def optionalExistingPath(target: Option[String]): Either[VeriqenError, Option[Path]] =
    target match
      case Some(path) => resolveExistingPath(path).map(Some(_))
      case None => Right(None)

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)

  private final case class ParsedOptions(values: Map[String, String], switches: Set[String])
