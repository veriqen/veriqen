package veriqen

import java.nio.file.{Files, Path}
import scala.util.Using

object ReleaseArtifactLoader:
  final case class IndexedTransition(reference: String, transition: ReleaseRegistry.ReleaseTransition)

  final case class ReleaseIndexDocument(resources: List[String], indexedTransitions: List[IndexedTransition]):
    def transitionsByPair: Map[(String, String), ReleaseRegistry.ReleaseTransition] =
      indexedTransitions.map(item => (item.transition.fromVersion, item.transition.toVersion) -> item.transition).toMap

  def loadResource(resourcePath: String): Either[VeriqenError, ReleaseRegistry.ReleaseTransition] =
    readResource(resourcePath).flatMap(parseTransition)

  def loadIndex(resourcePath: String): Either[VeriqenError, Map[(String, String), ReleaseRegistry.ReleaseTransition]] =
    loadIndexDocument(resourcePath).map(_.transitionsByPair)

  def loadIndexDocument(resourcePath: String): Either[VeriqenError, ReleaseIndexDocument] =
    readResource(resourcePath).flatMap(source => parseIndex(source, reference => loadReference(None, reference)))

  def loadFile(path: Path): Either[VeriqenError, ReleaseRegistry.ReleaseTransition] =
    readFile(path).flatMap(parseTransition)

  def loadIndexFile(path: Path): Either[VeriqenError, Map[(String, String), ReleaseRegistry.ReleaseTransition]] =
    loadIndexFileDocument(path).map(_.transitionsByPair)

  def loadIndexFileDocument(path: Path): Either[VeriqenError, ReleaseIndexDocument] =
    for
      source <- readFile(path)
      index <- parseIndex(source, reference => loadReference(Some(path), reference))
    yield index

  private def parseIndex(
      source: String,
      loadTransition: String => Either[VeriqenError, ReleaseRegistry.ReleaseTransition]
  ): Either[VeriqenError, ReleaseIndexDocument] =
    for
      json <- JsonParser.parse(source)
      root <- asObject(json, "release artifact index root")
      _ <- expectString(root, "schema_version", "1")
      _ <- expectString(root, "kind", "release-index")
      resources <- stringArrayField(root, "resources")
      indexedTransitions <- resources.foldLeft[Either[VeriqenError, List[IndexedTransition]]](Right(Nil)) {
        case (Right(acc), resource) =>
          loadTransition(resource).flatMap { transition =>
            val key = (transition.fromVersion, transition.toVersion)
            if acc.exists(item => (item.transition.fromVersion, item.transition.toVersion) == key) then
              Left(
                migrationError(
                  "migration.release-artifact-duplicate-pair",
                  s"Duplicate release transition for ${transition.fromVersion} -> ${transition.toVersion}"
                )
              )
            else Right(acc :+ IndexedTransition(resource, transition))
          }
        case (left @ Left(_), _) =>
          left
      }
    yield ReleaseIndexDocument(resources, indexedTransitions)

  private def loadReference(indexPath: Option[Path], reference: String): Either[VeriqenError, ReleaseRegistry.ReleaseTransition] =
    if reference.startsWith("/") then loadResource(reference)
    else
      indexPath match
        case Some(path) =>
          val resolved = path.toAbsolutePath.normalize.getParent.resolve(reference).normalize
          loadFile(resolved)
        case None =>
          Left(
            migrationError(
              "migration.release-artifact-invalid-reference",
              s"Relative artifact reference '$reference' requires an index file path"
            )
          )

  private def readResource(resourcePath: String): Either[VeriqenError, String] =
    val normalized = if resourcePath.startsWith("/") then resourcePath.drop(1) else resourcePath
    Option(getClass.getClassLoader.getResourceAsStream(normalized))
      .toRight(
        migrationError(
          "migration.release-artifact-missing",
          s"Release artifact resource '$resourcePath' was not found"
        )
      )
      .flatMap { stream =>
        Using(stream)(scala.io.Source.fromInputStream(_).mkString).toEither.left.map(error =>
          migrationError(
            "migration.release-artifact-read-failed",
            s"Failed to read release artifact '$resourcePath': ${error.getMessage}"
          )
        )
      }

  private def readFile(path: Path): Either[VeriqenError, String] =
    if Files.exists(path) then
      Right(Files.readString(path))
    else
      Left(
        migrationError(
          "migration.release-artifact-missing",
          s"Release artifact file '$path' was not found"
        )
      )

  private def parseTransition(source: String): Either[VeriqenError, ReleaseRegistry.ReleaseTransition] =
    for
      json <- JsonParser.parse(source)
      root <- asObject(json, "release artifact root")
      _ <- expectString(root, "schema_version", "1")
      _ <- expectString(root, "kind", "release-transition")
      fromVersion <- stringField(root, "from_version")
      toVersion <- stringField(root, "to_version")
      performanceBaseline <- stringField(root, "performance_baseline")
      performanceProfile <- stringField(root, "performance_profile")
      changes <- changesField(root)
      actions <- actionsField(root)
      reviewSites <- reviewSitesField(root)
      validation <- validationField(root)
      transition = ReleaseRegistry.ReleaseTransition(
        fromVersion = fromVersion,
        toVersion = toVersion,
        performanceBaseline = performanceBaseline,
        performanceProfile = performanceProfile,
        changes = changes,
        actions = actions,
        reviewSites = reviewSites,
        validation = validation
      )
      validated <- validateTransition(transition)
    yield validated

  private def validateTransition(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, ReleaseRegistry.ReleaseTransition] =
    val changeByEntity = transition.changes.map(change => change.entityId -> change).toMap
    for
      _ <- ensureDistinctIds(
        transition.changes.map(_.entityId),
        "migration.release-artifact-duplicate-change-entity",
        duplicate => s"Duplicate semantic change entity '$duplicate' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
      )
      _ <- ensureDistinctIds(
        transition.actions.map(_.actionId),
        "migration.release-artifact-duplicate-action-id",
        duplicate => s"Duplicate action id '$duplicate' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
      )
      _ <- ensureDistinctIds(
        transition.reviewSites.map(_.siteId),
        "migration.release-artifact-duplicate-review-site-id",
        duplicate => s"Duplicate review site id '$duplicate' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
      )
      _ <- ensureReferencedEntitiesExist(
        transition.actions.map(_.entityId),
        transition.changes.map(_.entityId).toSet,
        "migration.release-artifact-unknown-action-entity",
        missing => s"Action refers to unknown semantic change entity '$missing' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
      )
      _ <- ensureReferencedEntitiesExist(
        transition.reviewSites.map(_.entityId),
        transition.changes.map(_.entityId).toSet,
        "migration.release-artifact-unknown-review-site-entity",
        missing => s"Review site refers to unknown semantic change entity '$missing' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
      )
      _ <- validateMaintainerSurfaceContracts(transition)
      _ <- validateRuntimeSurfaceEntityBindings(transition)
      _ <- validateChangeRequirements(transition)
      _ <- validateChangeCompatibilityContracts(transition)
      _ <- validateChangeMigrationSurfaceContracts(transition)
      _ <- validateActionContracts(transition, changeByEntity)
      _ <- validateAutomaticActionImplementations(transition)
      _ <- validateInteractiveActionImplementations(transition)
      _ <- validateReviewSiteImplementations(transition)
      _ <- validateRuntimeSurfaceMetadataContracts(transition)
      _ <- validateTopLevelValidationSurface(transition)
    yield transition

  private def changesField(root: Map[String, Json]): Either[VeriqenError, List[ReleaseRegistry.SemanticChange]] =
    arrayField(root, "changes").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[ReleaseRegistry.SemanticChange]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "semantic change")
          entityId <- stringField(obj, "entity_id")
          entityKind <- stringField(obj, "entity_kind")
          summary <- stringField(obj, "summary")
          compatibility <- compatibilityClass(obj)
          migrationAvailable <- booleanField(obj, "migration_available")
          replacementEntityIds <- stringArrayField(obj, "replacement_entity_ids")
          preservedInvariants <- stringArrayField(obj, "preserved_invariants")
          newObligations <- stringArrayField(obj, "new_obligations")
          ruleIds <- stringArrayField(obj, "rule_ids")
          validationRequirements <- stringArrayField(obj, "validation_requirements")
          preservationClaim <- preservationClaimField(obj)
          notes <- stringArrayField(obj, "notes")
        yield
          items :+ ReleaseRegistry.SemanticChange(
            entityId = entityId,
            entityKind = entityKind,
            summary = summary,
            compatibility = compatibility,
            migrationAvailable = migrationAvailable,
            replacementEntityIds = replacementEntityIds,
            preservedInvariants = preservedInvariants,
            newObligations = newObligations,
            ruleIds = ruleIds,
            validationRequirements = validationRequirements,
            preservationClaim = preservationClaim,
            notes = notes
          )
      }
    }

  private def actionsField(root: Map[String, Json]): Either[VeriqenError, List[ReleaseRegistry.ActionTemplate]] =
    arrayField(root, "actions").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[ReleaseRegistry.ActionTemplate]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "action")
          actionId <- stringField(obj, "action_id")
          entityId <- stringField(obj, "entity_id")
          ruleId <- stringField(obj, "rule_id")
          layer <- migrationLayer(obj)
          mode <- actionMode(obj)
          description <- stringField(obj, "description")
          validationTags <- stringArrayField(obj, "validation_tags")
        yield
          items :+ ReleaseRegistry.ActionTemplate(
            actionId = actionId,
            entityId = entityId,
            ruleId = ruleId,
            layer = layer,
            mode = mode,
            description = description,
            validationTags = validationTags
          )
      }
    }

  private def reviewSitesField(root: Map[String, Json]): Either[VeriqenError, List[ReleaseRegistry.ReviewSiteTemplate]] =
    arrayField(root, "review_sites").flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[ReleaseRegistry.ReviewSiteTemplate]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          obj <- asObject(value, "review site")
          siteId <- stringField(obj, "site_id")
          entityId <- stringField(obj, "entity_id")
          reason <- stringField(obj, "reason")
          candidates <- stringArrayField(obj, "candidates")
          notes <- stringArrayField(obj, "notes")
        yield
          items :+ ReleaseRegistry.ReviewSiteTemplate(
            siteId = siteId,
            entityId = entityId,
            reason = reason,
            candidates = candidates,
            notes = notes
          )
      }
    }

  private def validationField(root: Map[String, Json]): Either[VeriqenError, ReleaseRegistry.ValidationTemplate] =
    for
      value <- field(root, "validation")
      obj <- asObject(value, "validation")
      requiredValidations <- stringArrayField(obj, "required_validations")
      requiresTypecheck <- booleanField(obj, "requires_typecheck")
      requiredTests <- stringArrayField(obj, "required_tests")
      requiredBenchmarks <- stringArrayField(obj, "required_benchmarks")
      behaviorRegressions <- stringArrayField(obj, "behavior_regressions")
      packageGraphChecks <- stringArrayField(obj, "package_graph_checks")
    yield
      ReleaseRegistry.ValidationTemplate(
        requiredValidationIds = requiredValidations,
        requiresTypecheck = requiresTypecheck,
        requiredTests = requiredTests,
        requiredBenchmarks = requiredBenchmarks,
        behaviorRegressions = behaviorRegressions,
        packageGraphChecks = packageGraphChecks
      )

  private def compatibilityClass(root: Map[String, Json]): Either[VeriqenError, ReleaseRegistry.CompatibilityClass] =
    stringField(root, "compatibility").flatMap {
      case "transparent" => Right(ReleaseRegistry.CompatibilityClass.Transparent)
      case "source-compatible" => Right(ReleaseRegistry.CompatibilityClass.SourceCompatible)
      case "auto-migratable" => Right(ReleaseRegistry.CompatibilityClass.AutoMigratable)
      case "review-migratable" => Right(ReleaseRegistry.CompatibilityClass.ReviewMigratable)
      case "blocked" => Right(ReleaseRegistry.CompatibilityClass.Blocked)
      case other => Left(migrationError("migration.release-artifact-invalid-enum", s"Unknown compatibility '$other'"))
    }

  private def preservationClaimField(root: Map[String, Json]): Either[VeriqenError, ReleaseRegistry.PreservationClaim] =
    stringField(root, "preservation_claim").flatMap {
      case "syntactic-adaptation" => Right(ReleaseRegistry.PreservationClaim.SyntacticAdaptation)
      case "contract-preservation" => Right(ReleaseRegistry.PreservationClaim.ContractPreservation)
      case "behavioral-preservation" => Right(ReleaseRegistry.PreservationClaim.BehavioralPreservation)
      case "proof-backed-preservation" => Right(ReleaseRegistry.PreservationClaim.ProofBackedPreservation)
      case other => Left(migrationError("migration.release-artifact-invalid-enum", s"Unknown preservation claim '$other'"))
    }

  private def migrationLayer(root: Map[String, Json]): Either[VeriqenError, ReleaseRegistry.MigrationLayer] =
    stringField(root, "layer").flatMap {
      case "source" => Right(ReleaseRegistry.MigrationLayer.Source)
      case "surface-ast" => Right(ReleaseRegistry.MigrationLayer.SurfaceAst)
      case "typed-core" => Right(ReleaseRegistry.MigrationLayer.TypedCore)
      case "manifest" => Right(ReleaseRegistry.MigrationLayer.Manifest)
      case "release-metadata" => Right(ReleaseRegistry.MigrationLayer.ReleaseMetadata)
      case other => Left(migrationError("migration.release-artifact-invalid-enum", s"Unknown migration layer '$other'"))
    }

  private def actionMode(root: Map[String, Json]): Either[VeriqenError, ReleaseRegistry.ActionMode] =
    stringField(root, "mode").flatMap {
      case "automatic" => Right(ReleaseRegistry.ActionMode.Automatic)
      case "proposed" => Right(ReleaseRegistry.ActionMode.Proposed)
      case "blocked" => Right(ReleaseRegistry.ActionMode.Blocked)
      case other => Left(migrationError("migration.release-artifact-invalid-enum", s"Unknown action mode '$other'"))
    }

  private def field(root: Map[String, Json], key: String): Either[VeriqenError, Json] =
    root.get(key).toRight(migrationError("migration.release-artifact-missing-field", s"Missing required field '$key'"))

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    stringField(root, key).flatMap { value =>
      if value == expected then Right(())
      else Left(migrationError("migration.release-artifact-field-mismatch", s"Expected '$key' to equal '$expected', found '$value'"))
    }

  private def stringField(root: Map[String, Json], key: String): Either[VeriqenError, String] =
    field(root, key).flatMap {
      case Json.JStr(value) => Right(value)
      case _ => Left(migrationError("migration.release-artifact-type-mismatch", s"Field '$key' must be a string"))
    }

  private def booleanField(root: Map[String, Json], key: String): Either[VeriqenError, Boolean] =
    field(root, key).flatMap {
      case Json.JBool(value) => Right(value)
      case _ => Left(migrationError("migration.release-artifact-type-mismatch", s"Field '$key' must be a boolean"))
    }

  private def arrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[Json]] =
    field(root, key).flatMap {
      case Json.JArr(values) => Right(values)
      case _ => Left(migrationError("migration.release-artifact-type-mismatch", s"Field '$key' must be an array"))
    }

  private def stringArrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[String]] =
    arrayField(root, key).flatMap { values =>
      values.foldLeft[Either[VeriqenError, List[String]]](Right(Nil)) { (acc, value) =>
        for
          items <- acc
          string <- value match
            case Json.JStr(v) => Right(v)
            case _ => Left(migrationError("migration.release-artifact-type-mismatch", s"Field '$key' must contain only strings"))
        yield items :+ string
      }
    }

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ => Left(migrationError("migration.release-artifact-type-mismatch", s"Expected object for $context"))

  private def ensureDistinctIds(
      ids: List[String],
      code: String,
      message: String => String
  ): Either[VeriqenError, Unit] =
    ids.groupBy(identity).collectFirst { case (id, grouped) if grouped.lengthCompare(1) > 0 => id } match
      case Some(duplicate) => Left(migrationError(code, message(duplicate)))
      case None => Right(())

  private def ensureReferencedEntitiesExist(
      references: List[String],
      definedEntities: Set[String],
      code: String,
      message: String => String
  ): Either[VeriqenError, Unit] =
    references.find(reference => !definedEntities.contains(reference)) match
      case Some(missing) => Left(migrationError(code, message(missing)))
      case None => Right(())

  private def validateChangeRequirements(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.changes.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), change) =>
        MaintainerMetadata.validateValidationIds(change.validationRequirements.distinct.sorted).map(_ => ())
      case (left @ Left(_), _) =>
        left
    }

  private def validateMaintainerSurfaceContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.changes.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), change) =>
        for
          _ <- MaintainerMetadata.validateEntityIds(List(change.entityId)).left.map(_ =>
            migrationError(
              "migration.release-artifact-unknown-change-entity",
              s"Semantic change entity '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} is not declared by maintainer metadata"
            )
          )
          _ <- MaintainerMetadata.validateEntityIds(change.replacementEntityIds.distinct.sorted).left.map(_ =>
            migrationError(
              "migration.release-artifact-unknown-replacement-entity",
              s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} refers to unknown replacement entity ids ${change.replacementEntityIds.distinct.sorted.mkString("[", ", ", "]")} for semantic change '${change.entityId}'"
            )
          )
          _ <- MaintainerMetadata.validateInvariantIds(change.preservedInvariants.distinct.sorted).left.map(_ =>
            migrationError(
              "migration.release-artifact-unknown-preserved-invariant",
              s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} refers to unknown preserved invariants ${change.preservedInvariants.distinct.sorted.mkString("[", ", ", "]")} for semantic change '${change.entityId}'"
            )
          )
          _ <- validateCanonicalReplacementContract(transition, change)
        yield ()
      case (left @ Left(_), _) =>
        left
    }

  private def validateRuntimeSurfaceEntityBindings(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    for
      _ <- validateActionEntityBindings(transition)
      _ <- validateReviewSiteEntityBindings(transition)
    yield ()

  private def validateActionEntityBindings(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.actions.find { action =>
      MigrationRuntime.actionHandler(action.actionId).toOption.exists(_.entityId != action.entityId)
    } match
      case Some(action) =>
        val expected = MigrationRuntime.actionHandler(action.actionId).toOption.get.entityId
        Left(
          migrationError(
            "migration.release-artifact-runtime-surface-entity-mismatch",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} binds action '${action.actionId}' to entity '${action.entityId}', but bootstrap runtime expects '$expected'"
          )
        )
      case None =>
        Right(())

  private def validateReviewSiteEntityBindings(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.reviewSites.find { site =>
      MigrationRuntime.reviewSiteHandler(site.siteId).toOption.exists(_.entityId != site.entityId)
    } match
      case Some(site) =>
        val expected = MigrationRuntime.reviewSiteHandler(site.siteId).toOption.get.entityId
        Left(
          migrationError(
            "migration.release-artifact-runtime-surface-entity-mismatch",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} binds review site '${site.siteId}' to entity '${site.entityId}', but bootstrap runtime expects '$expected'"
          )
        )
      case None =>
        Right(())

  private def validateChangeCompatibilityContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.changes.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), change) =>
        val expectedMigrationAvailable =
          change.compatibility match
            case ReleaseRegistry.CompatibilityClass.AutoMigratable => true
            case ReleaseRegistry.CompatibilityClass.ReviewMigratable => true
            case ReleaseRegistry.CompatibilityClass.Blocked => false
            case _ => change.migrationAvailable
        if change.migrationAvailable == expectedMigrationAvailable then Right(())
        else
          Left(
            migrationError(
              "migration.release-artifact-migration-availability-mismatch",
              s"Semantic change entity '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} uses compatibility '${change.compatibility.wireValue}' but migration_available is ${change.migrationAvailable}"
            )
          )
      case (left @ Left(_), _) =>
        left
    }

  private def validateChangeMigrationSurfaceContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.changes.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), change) =>
        val entityActions = transition.actions.filter(_.entityId == change.entityId)
        val entityReviewSites = transition.reviewSites.filter(_.entityId == change.entityId)
        change.compatibility match
          case ReleaseRegistry.CompatibilityClass.AutoMigratable =>
            if entityActions.exists(_.mode == ReleaseRegistry.ActionMode.Automatic) then Right(())
            else
              Left(
                migrationError(
                  "migration.release-artifact-auto-migratable-without-automatic-action",
                  s"Semantic change entity '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} is auto-migratable but has no automatic action"
                )
              )
          case ReleaseRegistry.CompatibilityClass.ReviewMigratable =>
            if entityActions.exists(_.mode == ReleaseRegistry.ActionMode.Proposed) || entityReviewSites.nonEmpty then Right(())
            else
              Left(
                migrationError(
                  "migration.release-artifact-review-migratable-without-review-surface",
                  s"Semantic change entity '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} is review-migratable but exposes no proposed action or review site"
                )
              )
          case ReleaseRegistry.CompatibilityClass.Blocked =>
            if entityActions.exists(action => action.mode == ReleaseRegistry.ActionMode.Automatic || action.mode == ReleaseRegistry.ActionMode.Proposed) then
              Left(
                migrationError(
                  "migration.release-artifact-blocked-change-has-nonblocked-action",
                  s"Semantic change entity '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} is blocked but still declares automatic or proposed actions"
                )
              )
            else Right(())
          case _ =>
            Right(())
      case (left @ Left(_), _) =>
        left
    }

  private def validateActionContracts(
      transition: ReleaseRegistry.ReleaseTransition,
      changeByEntity: Map[String, ReleaseRegistry.SemanticChange]
  ): Either[VeriqenError, Unit] =
    transition.actions.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), action) =>
        val change = changeByEntity(action.entityId)
        for
          _ <-
            if change.ruleIds.contains(action.ruleId) then Right(())
            else
              Left(
                migrationError(
                  "migration.release-artifact-action-rule-mismatch",
                  s"Action '${action.actionId}' uses rule '${action.ruleId}' that is not declared for entity '${action.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
                )
              )
          _ <-
            action.validationTags.find(tag => !change.validationRequirements.contains(tag)) match
              case Some(tag) =>
                Left(
                  migrationError(
                    "migration.release-artifact-action-validation-mismatch",
                    s"Action '${action.actionId}' uses validation tag '$tag' that is not declared by semantic change entity '${action.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion}"
                  )
                )
              case None =>
                Right(())
        yield ()
      case (left @ Left(_), _) =>
        left
    }

  private def validateAutomaticActionImplementations(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.actions.find { action =>
      action.mode == ReleaseRegistry.ActionMode.Automatic &&
      MigrationRuntime
        .actionHandler(action.actionId)
        .toOption
        .forall(_.mode != ReleaseRegistry.ActionMode.Automatic)
    } match
      case Some(action) =>
        Left(
          migrationError(
            "migration.release-artifact-unknown-automatic-action",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares automatic action '${action.actionId}', but bootstrap runtime has no handler for it"
          )
        )
      case None =>
        Right(())

  private def validateInteractiveActionImplementations(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.actions.find { action =>
      action.mode != ReleaseRegistry.ActionMode.Automatic &&
      MigrationRuntime
        .actionHandler(action.actionId)
        .toOption
        .forall(_.mode == ReleaseRegistry.ActionMode.Automatic)
    } match
      case Some(action) =>
        Left(
          migrationError(
            "migration.release-artifact-unknown-interactive-action",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares non-automatic action '${action.actionId}', but bootstrap runtime has no resolution tracker for it"
          )
        )
      case None =>
        Right(())

  private def validateReviewSiteImplementations(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.reviewSites.find(site => MigrationRuntime.reviewSiteHandler(site.siteId).isLeft) match
      case Some(site) =>
        Left(
          migrationError(
            "migration.release-artifact-unknown-review-site",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares review site '${site.siteId}', but bootstrap runtime has no resolution tracker for it"
          )
        )
      case None =>
        Right(())

  private def validateRuntimeSurfaceMetadataContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    for
      _ <- validateActionLayerContracts(transition)
      _ <- validateActionRuleContracts(transition)
      _ <- validateReviewSiteCandidateContracts(transition)
    yield ()

  private def validateActionLayerContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.actions.find { action =>
      MigrationRuntime.actionHandler(action.actionId).toOption.exists(_.layer != action.layer)
    } match
      case Some(action) =>
        val expected = MigrationRuntime.actionHandler(action.actionId).toOption.get.layer
        Left(
          migrationError(
            "migration.release-artifact-runtime-surface-layer-mismatch",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} binds action '${action.actionId}' to layer '${action.layer.wireValue}', but bootstrap runtime expects '${expected.wireValue}'"
          )
        )
      case None =>
        Right(())

  private def validateActionRuleContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.actions.find { action =>
      MigrationRuntime.actionHandler(action.actionId).toOption.exists(_.ruleId != action.ruleId)
    } match
      case Some(action) =>
        val expected = MigrationRuntime.actionHandler(action.actionId).toOption.get.ruleId
        Left(
          migrationError(
            "migration.release-artifact-runtime-surface-rule-mismatch",
            s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} binds action '${action.actionId}' to rule '${action.ruleId}', but bootstrap runtime expects '$expected'"
          )
        )
      case None =>
        Right(())

  private def validateReviewSiteCandidateContracts(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    transition.reviewSites.foldLeft[Either[VeriqenError, Unit]](Right(())) {
      case (Right(_), site) =>
        for
          expectedCandidates <- MigrationRuntime.reviewSiteHandler(site.siteId).flatMap(_.expectedCandidates(transition.toVersion))
          _ <-
            if site.candidates.sorted == expectedCandidates.sorted then Right(())
            else
              Left(
                migrationError(
                  "migration.release-artifact-review-site-candidate-mismatch",
                  s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares review site '${site.siteId}' with candidates ${site.candidates.sorted.mkString("[", ", ", "]")}, but bootstrap runtime expects ${expectedCandidates.sorted.mkString("[", ", ", "]")}"
                )
              )
        yield ()
      case (left @ Left(_), _) =>
        left
    }

  private def validateCanonicalReplacementContract(
      transition: ReleaseRegistry.ReleaseTransition,
      change: ReleaseRegistry.SemanticChange
  ): Either[VeriqenError, Unit] =
    SourceMigration.rewriteHandlerForEntity(change.entityId) match
      case Some(handler) =>
        val expected = List(handler.canonicalEntityId)
        if change.replacementEntityIds.distinct.sorted == expected.sorted then Right(())
        else
          Left(
            migrationError(
              "migration.release-artifact-canonical-replacement-mismatch",
              s"Semantic change '${change.entityId}' in release artifact ${transition.fromVersion} -> ${transition.toVersion} must point to canonical replacement entities ${expected.mkString("[", ", ", "]")}, found ${change.replacementEntityIds.distinct.sorted.mkString("[", ", ", "]")}"
            )
          )
      case None =>
        Right(())

  private def validateTopLevelValidationSurface(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    for
      _ <- MaintainerMetadata.validateValidationIds(transition.validation.requiredValidationIds.distinct.sorted).map(_ => ())
      _ <- validateTypecheckValidationContract(transition)
      _ <- validatePackageGraphChecks(transition)
      _ <- ReleaseAcceptanceChecks.validateTestIds(transition.validation.requiredTests).map(_ => ())
      _ <- ReleaseAcceptanceChecks.validateBenchmarkIds(transition.validation.requiredBenchmarks).map(_ => ())
      _ <- ReleaseAcceptanceChecks.validateBehaviorRegressionIds(transition.validation.behaviorRegressions).map(_ => ())
    yield ()

  private def validateTypecheckValidationContract(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    val typecheckDeclared = transition.validation.requiredValidationIds.contains("typecheck")
    if transition.validation.requiresTypecheck == typecheckDeclared then Right(())
    else
      Left(
        migrationError(
          "migration.release-artifact-typecheck-validation-mismatch",
          s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} must keep validation.requires_typecheck aligned with whether 'typecheck' appears in validation.required_validations"
        )
      )

  private def validatePackageGraphChecks(
      transition: ReleaseRegistry.ReleaseTransition
  ): Either[VeriqenError, Unit] =
    for
      packageGraphValidationRecords <- MaintainerMetadata.validateValidationIds(transition.validation.packageGraphChecks.distinct.sorted)
      _ <-
        transition.validation.packageGraphChecks.find(check => MigrationRuntime.packageGraphCheckHandler(check).isLeft) match
          case Some(check) =>
            Left(
              migrationError(
                "migration.release-artifact-unknown-package-graph-check",
                s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares package_graph_check '$check', but bootstrap runtime has no handler for it"
              )
            )
          case None =>
            Right(())
      _ <-
        transition.validation.packageGraphChecks.find(check => !transition.validation.requiredValidationIds.contains(check)) match
          case Some(check) =>
            Left(
              migrationError(
                "migration.release-artifact-package-graph-check-not-required",
                s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} declares package_graph_check '$check' but does not include it in validation.required_validations"
              )
            )
          case None =>
            Right(())
      _ <-
        packageGraphValidationRecords.find(_.validationKind != "workspace-check") match
          case Some(record) =>
            Left(
              migrationError(
                "migration.release-artifact-package-graph-check-kind-mismatch",
                s"Release artifact ${transition.fromVersion} -> ${transition.toVersion} uses package_graph_check '${record.id}' with validation kind '${record.validationKind}', but package_graph_checks must reference concrete workspace checks"
              )
            )
          case None =>
            Right(())
    yield ()

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)
