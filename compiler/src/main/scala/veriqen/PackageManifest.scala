package veriqen

import java.nio.file.{Files, Path}
import scala.util.control.NonFatal

object PackageManifest:
  val FileName = "veriqen-package.json"
  private val SchemaVersion = "1"
  private val Kind = "package-manifest"

  final case class Dependency(
      name: String,
      pathText: String,
      versionRequirement: Option[String]
  ):
    def resolvedRoot(packageRoot: Path): Path =
      val path = Path.of(pathText)
      if path.isAbsolute then path.normalize
      else packageRoot.resolve(path).normalize

    def toJson: Json =
      Json.obj(
        "name" -> Json.str(name),
        "path" -> Json.str(pathText),
        "version_requirement" -> versionRequirement.map(Json.str).getOrElse(Json.nul)
      )

  final case class State(
      rootPath: Path,
      packageName: String,
      version: String,
      dependencies: List[Dependency]
  ):
    def manifestPath: Path = manifestPathForRoot(rootPath)

    def toJson: Json =
      Json.obj(
        "schema_version" -> Json.str(SchemaVersion),
        "kind" -> Json.str(Kind),
        "package_name" -> Json.str(packageName),
        "version" -> Json.str(version),
        "dependencies" -> Json.arr(dependencies.map(_.toJson)*)
      )

    def toInspectJson: Json =
      Json.obj(
        "workspace_root" -> Json.str(rootPath.toString),
        "manifest_path" -> Json.str(manifestPath.toString),
        "exists" -> Json.bool(Files.exists(manifestPath)),
        "package_name" -> Json.str(packageName),
        "version" -> Json.str(version),
        "dependency_count" -> Json.num(dependencies.length),
        "dependencies" -> Json.arr(
          dependencies.map { dependency =>
            Json.obj(
              "name" -> Json.str(dependency.name),
              "path" -> Json.str(dependency.pathText),
              "resolved_root" -> Json.str(dependency.resolvedRoot(rootPath).toString),
              "version_requirement" -> dependency.versionRequirement.map(Json.str).getOrElse(Json.nul)
            )
          }*
        )
      )

  final case class DependencyStatus(
      dependencyName: String,
      declaredPath: String,
      resolvedRoot: Path,
      versionRequirement: Option[String],
      packageManifestPath: Path,
      packageManifestExists: Boolean,
      resolvedPackageName: Option[String],
      resolvedPackageVersion: Option[String],
      workspaceManifestPath: Path,
      workspaceManifestExists: Boolean,
      workspaceToolchainVersion: Option[String],
      status: String,
      reason: String
  ):
    def readyForValidation: Boolean =
      status == "ready" || status == "staged"

    def toJson: Json =
      Json.obj(
        "dependency_name" -> Json.str(dependencyName),
        "declared_path" -> Json.str(declaredPath),
        "resolved_root" -> Json.str(resolvedRoot.toString),
        "version_requirement" -> versionRequirement.map(Json.str).getOrElse(Json.nul),
        "package_manifest_path" -> Json.str(packageManifestPath.toString),
        "package_manifest_exists" -> Json.bool(packageManifestExists),
        "resolved_package_name" -> resolvedPackageName.map(Json.str).getOrElse(Json.nul),
        "resolved_package_version" -> resolvedPackageVersion.map(Json.str).getOrElse(Json.nul),
        "workspace_manifest_path" -> Json.str(workspaceManifestPath.toString),
        "workspace_manifest_exists" -> Json.bool(workspaceManifestExists),
        "workspace_toolchain_version" -> workspaceToolchainVersion.map(Json.str).getOrElse(Json.nul),
        "status" -> Json.str(status),
        "ready_for_validation" -> Json.bool(readyForValidation),
        "reason" -> Json.str(reason)
      )

    def toBlockerJson: Json =
      Json.obj(
        "kind" -> Json.str("package-dependency"),
        "id" -> Json.str(s"dependency::$dependencyName"),
        "entity_id" -> Json.str("package::dependency-graph"),
        "reason" -> Json.str(reason),
        "detail" -> toJson
      )

  final case class GraphStatus(
      workspaceRoot: Path,
      targetVersion: String,
      mixedVersionPolicy: Option[String],
      packageState: Option[State],
      dependencies: List[DependencyStatus]
  ):
    def ready: Boolean =
      dependencies.forall(_.readyForValidation)

    def blockingDependencies: List[DependencyStatus] =
      dependencies.filterNot(_.readyForValidation)

    def stagedDependencies: List[DependencyStatus] =
      dependencies.filter(_.status == "staged")

    def toJson: Json =
      Json.obj(
        "workspace_root" -> Json.str(workspaceRoot.toString),
        "package_manifest_path" -> Json.str(manifestPathForRoot(workspaceRoot).toString),
        "package_manifest_exists" -> Json.bool(packageState.isDefined),
        "status" -> Json.str(
          if packageState.isEmpty then "unconfigured"
          else if ready then "ready"
          else "pending"
        ),
        "package_name" -> packageState.map(state => Json.str(state.packageName)).getOrElse(Json.nul),
        "package_version" -> packageState.map(state => Json.str(state.version)).getOrElse(Json.nul),
        "target_toolchain_version" -> Json.str(targetVersion),
        "mixed_version_policy" -> mixedVersionPolicy.map(Json.str).getOrElse(Json.nul),
        "dependency_count" -> Json.num(dependencies.length),
        "ready_dependency_count" -> Json.num(dependencies.count(_.status == "ready")),
        "staged_dependency_count" -> Json.num(stagedDependencies.length),
        "blocking_dependency_count" -> Json.num(blockingDependencies.length),
        "ready_for_validation" -> Json.bool(ready),
        "dependencies" -> Json.arr(dependencies.map(_.toJson)*)
      )

  def manifestPathForTarget(targetPath: Path): Path =
    manifestPathForRoot(workspaceRoot(targetPath))

  def manifestPathForRoot(rootPath: Path): Path =
    rootPath.toAbsolutePath.normalize.resolve(FileName)

  def loadForTarget(targetPath: Path): Either[VeriqenError, Option[State]] =
    loadForRoot(workspaceRoot(targetPath))

  def loadForRoot(rootPath: Path): Either[VeriqenError, Option[State]] =
    val normalizedRoot = rootPath.toAbsolutePath.normalize
    val manifestPath = manifestPathForRoot(normalizedRoot)
    if Files.exists(manifestPath) then loadExisting(normalizedRoot, manifestPath).map(Some(_))
    else Right(None)

  def graphStatus(
      targetPath: Path,
      targetVersion: String,
      workspaceManifest: WorkspaceManifest.State
  ): Either[VeriqenError, GraphStatus] =
    val root = workspaceRoot(targetPath)
    for
      packageState <- loadForRoot(root)
      dependencyStatuses <- dependencyStatusesFor(root, targetVersion, workspaceManifest, packageState)
    yield GraphStatus(
      workspaceRoot = root,
      targetVersion = targetVersion,
      mixedVersionPolicy = workspaceManifest.mixedVersionPolicy,
      packageState = packageState,
      dependencies = dependencyStatuses
    )

  def statusJson(targetPath: Path): Either[VeriqenError, Json] =
    for
      workspaceManifest <- WorkspaceManifest.loadForTarget(targetPath)
      effectiveTargetVersion = workspaceManifest.toolchainVersion.getOrElse(MigrationCli.CurrentToolchainVersion)
      status <- graphStatus(targetPath, effectiveTargetVersion, workspaceManifest)
    yield
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("package-status"),
        "toolchain_version" -> Json.str(MigrationCli.CurrentToolchainVersion),
        "target_path" -> Json.str(targetPath.toAbsolutePath.normalize.toString),
        "effective_target_version" -> Json.str(effectiveTargetVersion),
        "workspace" -> workspaceManifest.toInspectJson,
        "package_graph" -> status.toJson
      )

  private def dependencyStatusesFor(
      workspaceRoot: Path,
      targetVersion: String,
      workspaceManifest: WorkspaceManifest.State,
      packageState: Option[State]
  ): Either[VeriqenError, List[DependencyStatus]] =
    packageState match
      case None =>
        Right(Nil)
      case Some(state) =>
        state.dependencies.foldLeft[Either[VeriqenError, List[DependencyStatus]]](Right(Nil)) { (acc, dependency) =>
          for
            statuses <- acc
            status <- dependencyStatusFor(state.rootPath, targetVersion, workspaceManifest, dependency)
          yield statuses :+ status
        }

  private def dependencyStatusFor(
      packageRoot: Path,
      targetVersion: String,
      workspaceManifest: WorkspaceManifest.State,
      dependency: Dependency
  ): Either[VeriqenError, DependencyStatus] =
    val resolvedRoot = dependency.resolvedRoot(packageRoot)
    val packageManifestPath = manifestPathForRoot(resolvedRoot)
    val workspaceManifestPath = WorkspaceManifest.manifestPathForTarget(resolvedRoot)

    if !Files.exists(resolvedRoot) then
      Right(
        DependencyStatus(
          dependencyName = dependency.name,
          declaredPath = dependency.pathText,
          resolvedRoot = resolvedRoot,
          versionRequirement = dependency.versionRequirement,
          packageManifestPath = packageManifestPath,
          packageManifestExists = false,
          resolvedPackageName = None,
          resolvedPackageVersion = None,
          workspaceManifestPath = workspaceManifestPath,
          workspaceManifestExists = false,
          workspaceToolchainVersion = None,
          status = "missing-root",
          reason = s"Dependency '${dependency.name}' points to missing root '$resolvedRoot'."
        )
      )
    else
      for
        dependencyPackage <- loadForRoot(resolvedRoot)
        dependencyWorkspace <- WorkspaceManifest.loadForRoot(resolvedRoot)
      yield
        val packageManifestExists = dependencyPackage.isDefined
        val workspaceManifestExists = Files.exists(dependencyWorkspace.manifestPath)
        val stagedAllowed = workspaceManifest.mixedVersionPolicy.contains("allow")

        val (status, reason) =
          if !packageManifestExists then
            ("missing-package-manifest", s"Dependency '${dependency.name}' has no '$FileName' at '$resolvedRoot'.")
          else if dependencyPackage.exists(_.packageName != dependency.name) then
            (
              "name-mismatch",
              s"Dependency '${dependency.name}' resolved to package '${dependencyPackage.map(_.packageName).getOrElse("")}' at '$resolvedRoot'."
            )
          else if dependency.versionRequirement.exists(requirement => dependencyPackage.forall(_.version != requirement)) then
            (
              "version-mismatch",
              s"Dependency '${dependency.name}' requires version '${dependency.versionRequirement.get}', but resolved package version is '${dependencyPackage.flatMap(state => Some(state.version)).getOrElse("unknown")}'."
            )
          else if !workspaceManifestExists then
            ("missing-workspace-manifest", s"Dependency '${dependency.name}' has no '${WorkspaceManifest.FileName}' at '$resolvedRoot'.")
          else if dependencyWorkspace.toolchainVersion.contains(targetVersion) then
            ("ready", s"Dependency '${dependency.name}' is already on toolchain '$targetVersion'.")
          else if stagedAllowed && dependencyWorkspace.toolchainVersion.nonEmpty then
            (
              "staged",
              s"Dependency '${dependency.name}' remains on toolchain '${dependencyWorkspace.toolchainVersion.get}', but mixed_version_policy=allow permits staged rollout."
            )
          else
            (
              "pending-upgrade",
              s"Dependency '${dependency.name}' is on toolchain '${dependencyWorkspace.toolchainVersion.getOrElse("unknown")}', not target '$targetVersion'."
            )

        DependencyStatus(
          dependencyName = dependency.name,
          declaredPath = dependency.pathText,
          resolvedRoot = resolvedRoot,
          versionRequirement = dependency.versionRequirement,
          packageManifestPath = packageManifestPath,
          packageManifestExists = packageManifestExists,
          resolvedPackageName = dependencyPackage.map(_.packageName),
          resolvedPackageVersion = dependencyPackage.map(_.version),
          workspaceManifestPath = dependencyWorkspace.manifestPath,
          workspaceManifestExists = workspaceManifestExists,
          workspaceToolchainVersion = dependencyWorkspace.toolchainVersion,
          status = status,
          reason = reason
        )

  private def loadExisting(rootPath: Path, manifestPath: Path): Either[VeriqenError, State] =
    try
      for
        json <- JsonParser.parse(Files.readString(manifestPath))
        root <- asObject(json, "package manifest")
        _ <- expectString(root, "schema_version", SchemaVersion)
        _ <- expectString(root, "kind", Kind)
        packageName <- stringField(root, "package_name")
        version <- stringField(root, "version")
        dependencies <- dependenciesField(root)
      yield State(rootPath, packageName, version, dependencies)
    catch
      case NonFatal(error) =>
        Left(
          VeriqenError(
            "migration.package-manifest-read-failed",
            ErrorCategory.Migration,
            s"Failed to read package manifest '$manifestPath': ${error.getMessage}",
            None
          )
        )

  private def dependenciesField(root: Map[String, Json]): Either[VeriqenError, List[Dependency]] =
    arrayField(root, "dependencies").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[Dependency]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "package dependency")
          name <- stringField(obj, "name")
          pathText <- stringField(obj, "path")
          versionRequirement <- optionalStringField(obj, "version_requirement")
        yield items :+ Dependency(name, pathText, versionRequirement)
      }
    }

  private def workspaceRoot(targetPath: Path): Path =
    val normalized = targetPath.toAbsolutePath.normalize
    if Files.isDirectory(normalized) then normalized
    else Option(normalized.getParent).getOrElse(normalized)

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ =>
        Left(
          VeriqenError(
            "migration.package-manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Expected object for $context",
            None
          )
        )

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    stringField(root, key).flatMap { value =>
      if value == expected then Right(())
      else
        Left(
          VeriqenError(
            "migration.package-manifest-field-mismatch",
            ErrorCategory.Migration,
            s"Expected '$key' to equal '$expected', found '$value'",
            None
          )
        )
    }

  private def stringField(root: Map[String, Json], key: String): Either[VeriqenError, String] =
    root.get(key) match
      case Some(Json.JStr(value)) =>
        Right(value)
      case Some(_) =>
        Left(
          VeriqenError(
            "migration.package-manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Field '$key' must be a string in package manifest",
            None
          )
        )
      case None =>
        Left(
          VeriqenError(
            "migration.package-manifest-missing-field",
            ErrorCategory.Migration,
            s"Missing required field '$key' in package manifest",
            None
          )
        )

  private def optionalStringField(root: Map[String, Json], key: String): Either[VeriqenError, Option[String]] =
    root.get(key) match
      case None | Some(Json.JNull) =>
        Right(None)
      case Some(Json.JStr(value)) =>
        Right(Some(value))
      case Some(_) =>
        Left(
          VeriqenError(
            "migration.package-manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Field '$key' must be a string or null in package manifest",
            None
          )
        )

  private def arrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[Json]] =
    root.get(key) match
      case Some(Json.JArr(values)) =>
        Right(values)
      case Some(_) =>
        Left(
          VeriqenError(
            "migration.package-manifest-type-mismatch",
            ErrorCategory.Migration,
            s"Field '$key' must be an array in package manifest",
            None
          )
        )
      case None =>
        Left(
          VeriqenError(
            "migration.package-manifest-missing-field",
            ErrorCategory.Migration,
            s"Missing required field '$key' in package manifest",
            None
          )
        )
