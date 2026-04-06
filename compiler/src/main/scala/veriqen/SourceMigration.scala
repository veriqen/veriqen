package veriqen

import java.nio.file.{Files, Path}
import java.security.MessageDigest
import scala.jdk.CollectionConverters.*
import scala.util.control.NonFatal

object SourceMigration:
  val LegacyEffectKeywordEntityId = SyntaxPolicy.LegacyEffectKeywordEntityId
  val CanonicalEffectKeywordEntityId = SyntaxPolicy.CanonicalEffectKeywordEntityId
  val RenameEffectKeywordRuleId = SyntaxPolicy.RenameEffectKeywordRuleId
  val RenameEffectKeywordActionId = SyntaxPolicy.RenameEffectKeywordActionId

  val LegacyFunctionKeywordEntityId = SyntaxPolicy.LegacyFunctionKeywordEntityId
  val CanonicalFunctionKeywordEntityId = SyntaxPolicy.FunctionKeywordEntityId
  val RenameFunctionKeywordRuleId = SyntaxPolicy.RenameFunctionKeywordRuleId
  val RenameFunctionKeywordActionId = SyntaxPolicy.RenameFunctionKeywordActionId

  final case class SourceRewriteHandler(
      entityId: String,
      canonicalEntityId: String,
      ruleId: String,
      actionId: String,
      summary: String,
      detect: String => Boolean,
      rewrite: String => String
  )

  final case class RewriteMatch(
      entityId: String,
      actionId: String,
      present: Boolean
  ):
    def toJson: Json =
      Json.obj(
        "entity_id" -> Json.str(entityId),
        "action_id" -> Json.str(actionId),
        "present" -> Json.bool(present)
      )

  final case class SourceSnapshot(
      path: Path,
      contentHash: String,
      postActionHashes: Map[String, String],
      rewriteMatches: List[RewriteMatch]
  ):
    def toJson: Json =
      Json.obj(
        "path" -> Json.str(path.toString),
        "content_hash" -> Json.str(contentHash),
        "post_action_hashes" -> Json.arr(
          postActionHashes.toList.sortBy(_._1).map { case (actionId, contentHash) =>
            Json.obj(
              "action_id" -> Json.str(actionId),
              "content_hash" -> Json.str(contentHash)
            )
          }*
        ),
        "rewrite_matches" -> Json.arr(rewriteMatches.sortBy(_.entityId).map(_.toJson)*)
      )

    def accepts(hash: String): Boolean =
      hash == contentHash || postActionHashes.values.exists(_ == hash)

    def rewritePresent(entityId: String): Boolean =
      rewriteMatches.find(_.entityId == entityId).exists(_.present)

  private val LegacyEffectClause = raw"\beffect(\s*\[)".r
  private val LegacyFunctionKeyword = raw"\bdef(?=\s+[A-Za-z_][A-Za-z0-9_]*\s*(?:\[|\())".r

  private val rewriteHandlers =
    List(
      SourceRewriteHandler(
        entityId = LegacyEffectKeywordEntityId,
        canonicalEntityId = CanonicalEffectKeywordEntityId,
        ruleId = RenameEffectKeywordRuleId,
        actionId = RenameEffectKeywordActionId,
        summary = "Rewrite legacy `effect [` clauses to canonical `effects [` clauses.",
        detect = text => LegacyEffectClause.findFirstIn(text).nonEmpty,
        rewrite = text => LegacyEffectClause.replaceAllIn(text, m => s"${SyntaxPolicy.CanonicalEffectKeyword}${m.group(1)}")
      ),
      SourceRewriteHandler(
        entityId = LegacyFunctionKeywordEntityId,
        canonicalEntityId = CanonicalFunctionKeywordEntityId,
        ruleId = RenameFunctionKeywordRuleId,
        actionId = RenameFunctionKeywordActionId,
        summary = "Rewrite legacy `def` function declarations to canonical `fn` declarations.",
        detect = text => LegacyFunctionKeyword.findFirstIn(text).nonEmpty,
        rewrite = text => LegacyFunctionKeyword.replaceAllIn(text, SyntaxPolicy.CanonicalFunctionKeyword)
      )
    )

  private val rewriteHandlersByEntity = rewriteHandlers.map(handler => handler.entityId -> handler).toMap
  private val rewriteHandlersByAction = rewriteHandlers.map(handler => handler.actionId -> handler).toMap

  def rewriteHandlerForEntity(entityId: String): Option[SourceRewriteHandler] =
    rewriteHandlersByEntity.get(entityId)

  def rewriteHandlerForAction(actionId: String): Option[SourceRewriteHandler] =
    rewriteHandlersByAction.get(actionId)

  def sourceState(targetPath: Path): Either[VeriqenError, List[SourceSnapshot]] =
    listVeriFiles(targetPath).flatMap { files =>
      files.foldLeft[Either[VeriqenError, List[SourceSnapshot]]](Right(Nil)) { (acc, file) =>
        for
          snapshots <- acc
          snapshot <- sourceSnapshot(file)
        yield snapshots :+ snapshot
      }
    }

  def resolutionHint(entityId: String, targetPath: Option[Path]): Either[VeriqenError, Json] =
    rewriteHandlerForEntity(entityId)
      .toRight(
        migrationError(
          "migration.unsupported-source-resolution",
          s"No source resolution hint exists for entity '$entityId'"
        )
      )
      .flatMap { handler =>
        targetPath match
          case Some(path) =>
            sourceState(path).map { snapshots =>
              val matchedFiles = snapshots.filter(_.rewritePresent(handler.entityId)).map(_.path.toString)
              sourceRewriteHint(handler, matchedFiles, if matchedFiles.nonEmpty then "pending" else "satisfied")
            }
          case None =>
            Right(sourceRewriteHint(handler, Nil, "unknown"))
      }

  def filesForEntity(entityId: String, targetPath: Path): Either[VeriqenError, List[Path]] =
    sourceState(targetPath).map(_.filter(_.rewritePresent(entityId)).map(_.path))

  def filesForAction(actionId: String, targetPath: Path): Either[VeriqenError, List[Path]] =
    rewriteHandlerForAction(actionId)
      .toRight(
        migrationError(
          "migration.unknown-automatic-action",
          s"Unknown source rewrite action '$actionId'"
        )
      )
      .flatMap(handler => filesForEntity(handler.entityId, targetPath))

  def applyAction(actionId: String, path: Path): Either[VeriqenError, Boolean] =
    rewriteHandlerForAction(actionId)
      .toRight(
        migrationError(
          "migration.unknown-automatic-action",
          s"Unknown source rewrite action '$actionId'"
        )
      )
      .flatMap(handler => rewrite(handler, path))

  private def sourceSnapshot(path: Path): Either[VeriqenError, SourceSnapshot] =
    read(path).map { text =>
      val matches = rewriteHandlers.map(handler => RewriteMatch(handler.entityId, handler.actionId, handler.detect(text)))
      val postActionHashes =
        matches.collect {
          case RewriteMatch(_, actionId, true) =>
            actionId -> hash(rewriteHandlersByAction(actionId).rewrite(text))
        }.toMap

      SourceSnapshot(
        path = path.toAbsolutePath.normalize,
        contentHash = hash(text),
        postActionHashes = postActionHashes,
        rewriteMatches = matches
      )
    }

  private def sourceRewriteHint(handler: SourceRewriteHandler, matchedFiles: List[String], status: String): Json =
    Json.obj(
      "kind" -> Json.str("source-rewrite"),
      "entity_id" -> Json.str(handler.entityId),
      "canonical_entity_id" -> Json.str(handler.canonicalEntityId),
      "rule_id" -> Json.str(handler.ruleId),
      "action_id" -> Json.str(handler.actionId),
      "matched_files" -> Json.arr(matchedFiles.map(Json.str)*),
      "status" -> Json.str(status),
      "summary" -> Json.str(handler.summary)
    )

  private def rewrite(handler: SourceRewriteHandler, path: Path): Either[VeriqenError, Boolean] =
    read(path).flatMap { original =>
      val updated = handler.rewrite(original)
      if updated == original then Right(false)
      else
        try
          Files.writeString(path, updated)
          Right(true)
        catch
          case NonFatal(error) =>
            Left(
              migrationError(
                "migration.source-write-failed",
                s"Failed to write migrated source '$path': ${error.getMessage}"
              )
            )
    }

  private def listVeriFiles(targetPath: Path): Either[VeriqenError, List[Path]] =
    val normalized = targetPath.toAbsolutePath.normalize
    try
      if Files.isDirectory(normalized) then
        val stream = Files.walk(normalized)
        try
          Right(
            stream.iterator().asScala.filter(path => Files.isRegularFile(path) && path.getFileName.toString.endsWith(".veri")).toList.sortBy(_.toString)
          )
        finally stream.close()
      else if normalized.getFileName.toString.endsWith(".veri") then
        Right(List(normalized))
      else
        Right(Nil)
    catch
      case NonFatal(error) =>
        Left(
          migrationError(
            "migration.source-scan-failed",
            s"Failed to scan source files under '$normalized': ${error.getMessage}"
          )
        )

  private def hash(text: String): String =
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(text.getBytes("UTF-8"))
    bytes.map("%02x".format(_)).mkString

  private def read(path: Path): Either[VeriqenError, String] =
    try Right(Files.readString(path))
    catch
      case NonFatal(error) =>
        Left(
          migrationError(
            "migration.source-read-failed",
            s"Failed to read source file '$path': ${error.getMessage}"
          )
        )

  private def migrationError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Migration, message, None)
