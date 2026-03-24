package veriqen

import java.security.MessageDigest
import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.control.NonFatal

object SourceMigration:
  val LegacyEffectKeywordEntityId = "syntax::effect-clause-keyword"
  val CanonicalEffectKeywordEntityId = "syntax::effects-clause-keyword"
  val RenameEffectKeywordRuleId = "source.rename-effect-keyword"
  val RenameEffectKeywordActionId = "action::source::rename-effect-keyword"

  private val LegacyEffectClause = raw"\beffect(\s*\[)".r

  final case class SourceSnapshot(
      path: Path,
      contentHash: String,
      postActionHashes: Map[String, String],
      legacyEffectKeywordPresent: Boolean
  ):
    def toJson: Json =
      Json.obj(
        "path" -> Json.str(path.toString),
        "content_hash" -> Json.str(contentHash),
        "post_action_hashes" -> Json.arr(
          postActionHashes.toList.sortBy(_._1).map { case (actionId, hash) =>
            Json.obj(
              "action_id" -> Json.str(actionId),
              "content_hash" -> Json.str(hash)
            )
          }*
        ),
        "legacy_effect_keyword_present" -> Json.bool(legacyEffectKeywordPresent)
      )

    def accepts(hash: String): Boolean =
      hash == contentHash || postActionHashes.values.exists(_ == hash)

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
    entityId match
      case LegacyEffectKeywordEntityId =>
        targetPath match
          case Some(path) =>
            sourceState(path).map { snapshots =>
              val matchedFiles = snapshots.filter(_.legacyEffectKeywordPresent).map(_.path.toString)
              Json.obj(
                "kind" -> Json.str("source-rewrite"),
                "rule_id" -> Json.str(RenameEffectKeywordRuleId),
                "action_id" -> Json.str(RenameEffectKeywordActionId),
                "matched_files" -> Json.arr(matchedFiles.map(Json.str)*),
                "status" -> Json.str(if matchedFiles.nonEmpty then "pending" else "satisfied"),
                "summary" -> Json.str("Rewrite legacy `effect [` clauses to canonical `effects [` clauses.")
              )
            }
          case None =>
            Right(
              Json.obj(
                "kind" -> Json.str("source-rewrite"),
                "rule_id" -> Json.str(RenameEffectKeywordRuleId),
                "action_id" -> Json.str(RenameEffectKeywordActionId),
                "matched_files" -> Json.arr(),
                "status" -> Json.str("unknown"),
                "summary" -> Json.str("Rewrite legacy `effect [` clauses to canonical `effects [` clauses.")
              )
            )
      case other =>
        Left(
          migrationError(
            "migration.unsupported-source-resolution",
            s"No source resolution hint exists for entity '$other'"
          )
        )

  def legacyEffectKeywordFiles(targetPath: Path): Either[VeriqenError, List[Path]] =
    sourceState(targetPath).map(_.filter(_.legacyEffectKeywordPresent).map(_.path))

  def containsLegacyEffectKeyword(path: Path): Either[VeriqenError, Boolean] =
    read(path).map(text => detectLegacyEffectKeyword(text))

  def rewriteLegacyEffectKeyword(path: Path): Either[VeriqenError, Boolean] =
    read(path).flatMap { original =>
      val updated = canonicalizeLegacyEffectKeyword(original)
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

  private def sourceSnapshot(path: Path): Either[VeriqenError, SourceSnapshot] =
    read(path).map { text =>
      val legacy = detectLegacyEffectKeyword(text)
      val postActionHashes =
        if legacy then Map(RenameEffectKeywordActionId -> hash(canonicalizeLegacyEffectKeyword(text)))
        else Map.empty[String, String]

      SourceSnapshot(
        path = path.toAbsolutePath.normalize,
        contentHash = hash(text),
        postActionHashes = postActionHashes,
        legacyEffectKeywordPresent = legacy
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

  private def canonicalizeLegacyEffectKeyword(text: String): String =
    LegacyEffectClause.replaceAllIn(text, m => s"effects${m.group(1)}")

  private def detectLegacyEffectKeyword(text: String): Boolean =
    LegacyEffectClause.findFirstIn(text).nonEmpty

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
