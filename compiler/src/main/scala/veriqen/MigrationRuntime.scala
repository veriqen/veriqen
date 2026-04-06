package veriqen

import java.nio.file.Path

object MigrationRuntime:
  import ReleaseRegistry.{ActionMode, ActionTemplate, MigrationLayer, ReviewSiteTemplate}

  final case class AutomaticActionResult(
      manifest: WorkspaceManifest.State,
      changedFiles: List[String]
  )

  trait ActionHandler:
    def actionId: String
    def entityId: String
    def ruleId: String
    def layer: MigrationLayer
    def mode: ActionMode

    def files(targetPath: Path): Either[VeriqenError, List[String]]

    def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json]

    def isSatisfied(
        targetPath: Path,
        targetVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean]

    def applyAutomatic(
        plannedFiles: List[Path],
        targetPath: Path,
        targetVersion: String,
        current: AutomaticActionResult
    ): Either[VeriqenError, AutomaticActionResult] =
      Left(
        migrationError(
          "migration.unknown-automatic-action",
          s"Action '$actionId' is not an automatic migration handler"
        )
      )

  trait ReviewSiteHandler:
    def siteId: String
    def entityId: String

    def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json]

    def expectedCandidates(targetVersion: String): Either[VeriqenError, List[String]]

    def isSatisfied(targetVersion: String, manifest: WorkspaceManifest.State): Boolean

  trait PackageGraphCheckHandler:
    def validationId: String
    def entityId: String
    def isSatisfied(targetVersion: String, manifest: WorkspaceManifest.State): Boolean

  private object SetToolchainVersionAction extends ActionHandler:
    override val actionId = "action::workspace::set-toolchain-version"
    override val entityId = "workspace::toolchain-version-pin"
    override val ruleId = "workspace.set-toolchain-version"
    override val layer = MigrationLayer.Manifest
    override val mode = ActionMode.Automatic

    override def files(targetPath: Path): Either[VeriqenError, List[String]] =
      Right(List(WorkspaceManifest.manifestPathForTarget(targetPath).toString))

    override def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
      WorkspaceManifest.resolutionHint(entityId, targetVersion, targetPath)

    override def isSatisfied(
        targetPath: Path,
        targetVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean] =
      WorkspaceManifest.entitySatisfied(manifest, entityId, targetVersion)

    override def applyAutomatic(
        plannedFiles: List[Path],
        targetPath: Path,
        targetVersion: String,
        current: AutomaticActionResult
    ): Either[VeriqenError, AutomaticActionResult] =
      Right(current.copy(manifest = current.manifest.withToolchainVersion(targetVersion)))

  private object SetMixedVersionPolicyAction extends ActionHandler:
    override val actionId = "action::workspace::set-mixed-version-policy"
    override val entityId = "workspace::mixed-version-policy"
    override val ruleId = "workspace.set-mixed-version-policy"
    override val layer = MigrationLayer.Manifest
    override val mode = ActionMode.Blocked

    override def files(targetPath: Path): Either[VeriqenError, List[String]] =
      Right(List(WorkspaceManifest.manifestPathForTarget(targetPath).toString))

    override def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
      WorkspaceManifest.resolutionHint(entityId, targetVersion, targetPath)

    override def isSatisfied(
        targetPath: Path,
        targetVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean] =
      WorkspaceManifest.entitySatisfied(manifest, entityId, targetVersion)

  private object RewriteEffectKeywordAction extends ActionHandler:
    override val actionId = SyntaxPolicy.RenameEffectKeywordActionId
    override val entityId = SyntaxPolicy.LegacyEffectKeywordEntityId
    override val ruleId = SyntaxPolicy.RenameEffectKeywordRuleId
    override val layer = MigrationLayer.Source
    override val mode = ActionMode.Automatic

    override def files(targetPath: Path): Either[VeriqenError, List[String]] =
      SourceMigration.filesForAction(actionId, targetPath).map(_.map(_.toString))

    override def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
      SourceMigration.resolutionHint(entityId, targetPath)

    override def isSatisfied(
        targetPath: Path,
        targetVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean] =
      SourceMigration.filesForAction(actionId, targetPath).map(_.isEmpty)

    override def applyAutomatic(
        plannedFiles: List[Path],
        targetPath: Path,
        targetVersion: String,
        current: AutomaticActionResult
    ): Either[VeriqenError, AutomaticActionResult] =
      plannedFiles.foldLeft[Either[VeriqenError, List[String]]](Right(current.changedFiles)) { (acc, file) =>
        acc.flatMap { changedFiles =>
          SourceMigration.applyAction(actionId, file).map { rewritten =>
            if rewritten then changedFiles :+ file.toString else changedFiles
          }
        }
      }.map(changedFiles => current.copy(changedFiles = changedFiles))

  private object RewriteFunctionKeywordAction extends ActionHandler:
    override val actionId = SyntaxPolicy.RenameFunctionKeywordActionId
    override val entityId = SyntaxPolicy.LegacyFunctionKeywordEntityId
    override val ruleId = SyntaxPolicy.RenameFunctionKeywordRuleId
    override val layer = MigrationLayer.Source
    override val mode = ActionMode.Automatic

    override def files(targetPath: Path): Either[VeriqenError, List[String]] =
      SourceMigration.filesForAction(actionId, targetPath).map(_.map(_.toString))

    override def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
      SourceMigration.resolutionHint(entityId, targetPath)

    override def isSatisfied(
        targetPath: Path,
        targetVersion: String,
        manifest: WorkspaceManifest.State
    ): Either[VeriqenError, Boolean] =
      SourceMigration.filesForAction(actionId, targetPath).map(_.isEmpty)

    override def applyAutomatic(
        plannedFiles: List[Path],
        targetPath: Path,
        targetVersion: String,
        current: AutomaticActionResult
    ): Either[VeriqenError, AutomaticActionResult] =
      plannedFiles.foldLeft[Either[VeriqenError, List[String]]](Right(current.changedFiles)) { (acc, file) =>
        acc.flatMap { changedFiles =>
          SourceMigration.applyAction(actionId, file).map { rewritten =>
            if rewritten then changedFiles :+ file.toString else changedFiles
          }
        }
      }.map(changedFiles => current.copy(changedFiles = changedFiles))

  private object MigrationPolicyReviewSite extends ReviewSiteHandler:
    override val siteId = "review::workspace::migration-policy"
    override val entityId = "workspace::migration-policy"

    override def resolutionHint(targetVersion: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
      WorkspaceManifest.resolutionHint(entityId, targetVersion, targetPath)

    override def expectedCandidates(targetVersion: String): Either[VeriqenError, List[String]] =
      WorkspaceManifest.resolutionSpec(entityId, targetVersion).map(_.acceptedValues)

    override def isSatisfied(targetVersion: String, manifest: WorkspaceManifest.State): Boolean =
      WorkspaceManifest.entitySatisfied(manifest, entityId, targetVersion).getOrElse(false)

  private object WorkspaceMigrationPolicyCheck extends PackageGraphCheckHandler:
    override val validationId = "workspace-migration-policy"
    override val entityId = "workspace::migration-policy"

    override def isSatisfied(targetVersion: String, manifest: WorkspaceManifest.State): Boolean =
      val migrationPolicySatisfied = WorkspaceManifest.entitySatisfied(manifest, entityId, targetVersion).getOrElse(false)
      val packageGraphReady =
        PackageManifest
          .graphStatus(manifest.rootPath, targetVersion, manifest)
          .toOption
          .forall(_.ready)
      migrationPolicySatisfied && packageGraphReady

  private val actionRegistry: Map[String, ActionHandler] =
    List(
      SetToolchainVersionAction,
      SetMixedVersionPolicyAction,
      RewriteEffectKeywordAction,
      RewriteFunctionKeywordAction
    ).map(handler => handler.actionId -> handler).toMap

  private val reviewSiteRegistry: Map[String, ReviewSiteHandler] =
    List(MigrationPolicyReviewSite).map(handler => handler.siteId -> handler).toMap

  private val packageGraphCheckRegistry: Map[String, PackageGraphCheckHandler] =
    List(WorkspaceMigrationPolicyCheck).map(handler => handler.validationId -> handler).toMap

  def actionHandler(actionId: String): Either[VeriqenError, ActionHandler] =
    actionRegistry
      .get(actionId)
      .toRight(migrationError("migration.unknown-action-handler", s"Unknown migration action '$actionId'"))

  def reviewSiteHandler(siteId: String): Either[VeriqenError, ReviewSiteHandler] =
    reviewSiteRegistry
      .get(siteId)
      .toRight(migrationError("migration.unknown-review-site-handler", s"Unknown review site '$siteId'"))

  def packageGraphCheckHandler(validationId: String): Either[VeriqenError, PackageGraphCheckHandler] =
    packageGraphCheckRegistry
      .get(validationId)
      .toRight(migrationError("migration.unknown-package-graph-check", s"Unknown package graph check '$validationId'"))

  def hasSourceRewriteEntity(entityId: String): Boolean =
    SourceMigration.rewriteHandlerForEntity(entityId).nonEmpty

  def changeResolutionHint(
      entityId: String,
      targetVersion: String,
      targetPath: Option[Path]
  ): Either[VeriqenError, Json] =
    if entityId.startsWith("workspace::") then WorkspaceManifest.resolutionHint(entityId, targetVersion, targetPath)
    else if hasSourceRewriteEntity(entityId) then SourceMigration.resolutionHint(entityId, targetPath)
    else Right(Json.nul)

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)
