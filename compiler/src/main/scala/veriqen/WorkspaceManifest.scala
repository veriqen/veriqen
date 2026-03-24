package veriqen

import java.nio.file.{Files, Path}
import scala.util.control.NonFatal

object WorkspaceManifest:
  val FileName = "veriqen-workspace.json"
  private val SchemaVersion = "1"
  private val Kind = "workspace-manifest"
  private val AllowedMigrationPolicies = Set("strict", "staged")
  private val AllowedMixedVersionPolicies = Set("forbid", "allow")

  final case class State(
      rootPath: Path,
      toolchainVersion: Option[String],
      migrationPolicy: Option[String],
      mixedVersionPolicy: Option[String]
  ):
    def manifestPath: Path = manifestPathForRoot(rootPath)

    def withToolchainVersion(version: String): State =
      copy(toolchainVersion = Some(version))

    def automaticActionSatisfied(actionId: String, targetVersion: String): Boolean =
      actionId match
        case "action::workspace::set-toolchain-version" =>
          toolchainVersion.contains(targetVersion)
        case _ =>
          false

    def manualActionSatisfied(actionId: String): Boolean =
      actionId match
        case "action::workspace::set-mixed-version-policy" =>
          mixedVersionPolicy.nonEmpty
        case _ =>
          false

    def reviewSiteSatisfied(siteId: String): Boolean =
      siteId match
        case "review::workspace::migration-policy" =>
          migrationPolicy.nonEmpty
        case _ =>
          false

    def packageGraphCheckSatisfied(check: String): Boolean =
      check match
        case "workspace-migration-policy" =>
          migrationPolicy.nonEmpty
        case _ =>
          false

    def toJson: Json =
      Json.obj(fields*)

    def toInspectJson: Json =
      Json.obj(
        "workspace_root" -> Json.str(rootPath.toString),
        "manifest_path" -> Json.str(manifestPath.toString),
        "exists" -> Json.bool(Files.exists(manifestPath)),
        "toolchain_version" -> toolchainVersion.map(Json.str).getOrElse(Json.nul),
        "migration_policy" -> migrationPolicy.map(Json.str).getOrElse(Json.nul),
        "mixed_version_policy" -> mixedVersionPolicy.map(Json.str).getOrElse(Json.nul)
      )

    private def fields: List[(String, Json)] =
      List(
        "schema_version" -> Json.str(SchemaVersion),
        "kind" -> Json.str(Kind),
        "toolchain_version" -> toolchainVersion.map(Json.str).getOrElse(Json.nul),
        "migration_policy" -> migrationPolicy.map(Json.str).getOrElse(Json.nul),
        "mixed_version_policy" -> mixedVersionPolicy.map(Json.str).getOrElse(Json.nul)
      )

  def manifestPathForTarget(targetPath: Path): Path =
    manifestPathForRoot(workspaceRoot(targetPath))

  def loadForTarget(targetPath: Path): Either[VeriqenError, State] =
    loadForRoot(workspaceRoot(targetPath))

  def loadForRoot(rootPath: Path): Either[VeriqenError, State] =
    val normalizedRoot = rootPath.toAbsolutePath.normalize
    val manifestPath = manifestPathForRoot(normalizedRoot)
    if Files.exists(manifestPath) then loadExisting(normalizedRoot, manifestPath)
    else Right(State(normalizedRoot, None, None, None))

  def write(state: State): Either[VeriqenError, State] =
    try
      Files.createDirectories(state.rootPath)
      Files.writeString(state.manifestPath, state.toJson.render)
      Right(state)
    catch
      case NonFatal(error) =>
        Left(
          VeriqenError(
            "migration.manifest-write-failed",
            ErrorCategory.Migration,
            s"Failed to write workspace manifest '${state.manifestPath}': ${error.getMessage}",
            None
          )
        )

  def resolutionHint(entityId: String, targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
    val currentState =
      targetPath match
        case Some(path) => loadForTarget(path).map(Some(_))
        case None => Right(None)

    currentState.flatMap { maybeState =>
      resolutionSpec(entityId, targetVersion).map { spec =>
        val currentValue = maybeState.flatMap(state => fieldValue(state, spec.field))
        Json.obj(
          "kind" -> Json.str("manifest-field"),
          "field" -> Json.str(spec.field),
          "manifest_path" -> maybeState.map(state => Json.str(state.manifestPath.toString)).getOrElse(Json.nul),
          "accepted_values" -> Json.arr(spec.acceptedValues.map(Json.str)*),
          "current_value" -> currentValue.map(Json.str).getOrElse(Json.nul),
          "status" -> Json.str(resolutionStatus(spec, currentValue, maybeState.isDefined)),
          "summary" -> Json.str(spec.summary)
        )
      }
    }

  private def loadExisting(rootPath: Path, manifestPath: Path): Either[VeriqenError, State] =
    try
      for
        json <- JsonParser.parse(Files.readString(manifestPath))
        root <- asObject(json, "workspace manifest")
        _ <- expectString(root, "schema_version", SchemaVersion)
        _ <- expectString(root, "kind", Kind)
        toolchainVersion <- optionalStringField(root, "toolchain_version")
        migrationPolicy <- optionalEnumField(root, "migration_policy", AllowedMigrationPolicies)
        mixedVersionPolicy <- optionalEnumField(root, "mixed_version_policy", AllowedMixedVersionPolicies)
      yield State(rootPath, toolchainVersion, migrationPolicy, mixedVersionPolicy)
    catch
      case NonFatal(error) =>
        Left(
          VeriqenError(
            "migration.manifest-read-failed",
            ErrorCategory.Migration,
            s"Failed to read workspace manifest '$manifestPath': ${error.getMessage}",
            None
          )
        )

  private def workspaceRoot(targetPath: Path): Path =
    val normalized = targetPath.toAbsolutePath.normalize
    if Files.isDirectory(normalized) then normalized
    else Option(normalized.getParent).getOrElse(normalized)

  private def manifestPathForRoot(rootPath: Path): Path =
    rootPath.resolve(FileName)

  private final case class ResolutionSpec(field: String, acceptedValues: List[String], summary: String)

  private def resolutionSpec(entityId: String, targetVersion: String): Either[VeriqenError, ResolutionSpec] =
    entityId match
      case "workspace::toolchain-version-pin" =>
        Right(
          ResolutionSpec(
            field = "toolchain_version",
            acceptedValues = List(targetVersion),
            summary = "Pin the workspace toolchain version to the target release."
          )
        )
      case "workspace::migration-policy" =>
        Right(
          ResolutionSpec(
            field = "migration_policy",
            acceptedValues = AllowedMigrationPolicies.toList.sorted,
            summary = "Choose the workspace migration review policy."
          )
        )
      case "workspace::mixed-version-policy" =>
        Right(
          ResolutionSpec(
            field = "mixed_version_policy",
            acceptedValues = AllowedMixedVersionPolicies.toList.sorted,
            summary = "Declare whether mixed-version workspaces are forbidden or explicitly allowed."
          )
        )
      case other =>
        Left(
          VeriqenError(
            "migration.unsupported-resolution-hint",
            ErrorCategory.Migration,
            s"No workspace resolution hint exists for entity '$other'",
            None
          )
        )

  private def resolutionStatus(
      spec: ResolutionSpec,
      currentValue: Option[String],
      hasTargetState: Boolean
  ): String =
    currentValue match
      case Some(value) if spec.acceptedValues.contains(value) => "satisfied"
      case Some(_) => "pending"
      case None if hasTargetState => "pending"
      case None => "unknown"

  private def fieldValue(state: State, field: String): Option[String] =
    field match
      case "toolchain_version" => state.toolchainVersion
      case "migration_policy" => state.migrationPolicy
      case "mixed_version_policy" => state.mixedVersionPolicy
      case _ => None

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ =>
        Left(
          VeriqenError(
            "migration.manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Expected object for $context",
            None
          )
        )

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    optionalStringField(root, key).flatMap {
      case Some(value) if value == expected =>
        Right(())
      case Some(value) =>
        Left(
          VeriqenError(
            "migration.manifest-field-mismatch",
            ErrorCategory.Migration,
            s"Expected '$key' to equal '$expected', found '$value'",
            None
          )
        )
      case None =>
        Left(
          VeriqenError(
            "migration.manifest-missing-field",
            ErrorCategory.Migration,
            s"Missing required field '$key' in workspace manifest",
            None
          )
        )
    }

  private def optionalStringField(root: Map[String, Json], key: String): Either[VeriqenError, Option[String]] =
    root.get(key) match
      case None | Some(Json.JNull) =>
        Right(None)
      case Some(Json.JStr(value)) =>
        Right(Some(value))
      case Some(_) =>
        Left(
          VeriqenError(
            "migration.manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Field '$key' must be a string or null in workspace manifest",
            None
          )
        )

  private def optionalEnumField(
      root: Map[String, Json],
      key: String,
      allowed: Set[String]
  ): Either[VeriqenError, Option[String]] =
    optionalStringField(root, key).flatMap {
      case Some(value) if allowed.contains(value) =>
        Right(Some(value))
      case Some(value) =>
        Left(
          VeriqenError(
            "migration.manifest-invalid-value",
            ErrorCategory.Migration,
            s"Field '$key' must be one of ${allowed.toList.sorted.mkString(", ")}, found '$value'",
            None
          )
        )
      case None =>
        Right(None)
    }
