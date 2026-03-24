package veriqen

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.Using

object WorkspaceValidation:
  final case class Result(status: String, reason: String, detail: Json)

  def typecheck(targetPath: Path): Either[VeriqenError, Result] =
    for
      sources <- sourceFiles(targetPath)
      result <- typecheckSources(sources)
    yield result

  private def typecheckSources(sources: List[Path]): Either[VeriqenError, Result] =
    sources match
      case Nil =>
        Right(
          Result(
            status = "failed",
            reason = "No `.veri` source files were found for workspace typecheck.",
            detail = Json.obj("file_count" -> Json.num(0), "checked_files" -> Json.arr())
          )
        )
      case files =>
        files.foldLeft[Either[VeriqenError, Unit]](Right(())) { (acc, file) =>
          acc.flatMap(_ => Driver.compile(file).map(_ => ()))
        } match
          case Right(_) =>
            Right(
              Result(
                status = "passed",
                reason = s"Typechecked ${files.length} `.veri` file(s) successfully.",
                detail = Json.obj(
                  "file_count" -> Json.num(files.length),
                  "checked_files" -> Json.arr(files.map(path => Json.str(path.toString))*)
                )
              )
            )
          case Left(error) =>
            Right(
              Result(
                status = "failed",
                reason = error.message,
                detail = Json.obj(
                  "diagnostic" -> error.toJson,
                  "file_count" -> Json.num(files.length),
                  "checked_files" -> Json.arr(files.map(path => Json.str(path.toString))*)
                )
              )
            )

  private def sourceFiles(targetPath: Path): Either[VeriqenError, List[Path]] =
    val normalized = targetPath.toAbsolutePath.normalize
    if Files.isDirectory(normalized) then
      try
        val files =
          Using.resource(Files.walk(normalized)) { stream =>
            stream.iterator().asScala
              .filter(path => Files.isRegularFile(path) && path.getFileName.toString.endsWith(".veri"))
              .map(_.toAbsolutePath.normalize)
              .toList
              .sortBy(_.toString)
          }
        Right(files)
      catch
        case error: Exception =>
          Left(
            VeriqenError(
              "validation.workspace-scan-failed",
              ErrorCategory.Maintainer,
              s"Failed to enumerate workspace sources under '$normalized': ${error.getMessage}",
              None
            )
          )
    else
      Right(List(normalized))
