package veriqen

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.control.NonFatal

object SourceMigration:
  val LegacyEffectKeywordEntityId = "syntax::effect-clause-keyword"
  val CanonicalEffectKeywordEntityId = "syntax::effects-clause-keyword"
  val RenameEffectKeywordRuleId = "source.rename-effect-keyword"
  val RenameEffectKeywordActionId = "action::source::rename-effect-keyword"

  private val LegacyEffectClause = raw"\beffect(\s*\[)".r

  def legacyEffectKeywordFiles(targetPath: Path): Either[VeriqenError, List[Path]] =
    listVeriFiles(targetPath).flatMap { files =>
      files.foldLeft[Either[VeriqenError, List[Path]]](Right(Nil)) { (acc, file) =>
        for
          matched <- acc
          containsLegacy <- containsLegacyEffectKeyword(file)
        yield if containsLegacy then matched :+ file else matched
      }
    }

  def containsLegacyEffectKeyword(path: Path): Either[VeriqenError, Boolean] =
    read(path).map(text => LegacyEffectClause.findFirstIn(text).nonEmpty)

  def rewriteLegacyEffectKeyword(path: Path): Either[VeriqenError, Boolean] =
    read(path).flatMap { original =>
      val updated = LegacyEffectClause.replaceAllIn(original, m => s"effects${m.group(1)}")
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
            stream.iterator().asScala.filter(path => Files.isRegularFile(path) && path.getFileName.toString.endsWith(".veri")).toList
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
