package veriqen

import java.nio.file.Path

object ReleaseCli:
  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "release" :: "validate-artifact" :: file :: "--format" :: "json" :: Nil =>
        Some(validateArtifact(Path.of(file)))
      case "release" :: "validate-index" :: file :: "--format" :: "json" :: Nil =>
        Some(validateIndex(Path.of(file)))
      case _ =>
        None

  private def validateArtifact(path: Path): Either[VeriqenError, Json] =
    ReleaseArtifactLoader.loadFile(path).map { transition =>
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-artifact-validation"),
        "status" -> Json.str("ok"),
        "path" -> Json.str(path.toAbsolutePath.normalize.toString),
        "from_version" -> Json.str(transition.fromVersion),
        "to_version" -> Json.str(transition.toVersion),
        "change_count" -> Json.num(transition.changes.length),
        "action_count" -> Json.num(transition.actions.length),
        "review_site_count" -> Json.num(transition.reviewSites.length),
        "requires_typecheck" -> Json.bool(transition.validation.requiresTypecheck)
      )
    }

  private def validateIndex(path: Path): Either[VeriqenError, Json] =
    ReleaseArtifactLoader.loadIndexFile(path).map { transitions =>
      val pairs =
        transitions.values.toList
          .sortBy(transition => (transition.fromVersion, transition.toVersion))
          .map { transition =>
            Json.obj(
              "from_version" -> Json.str(transition.fromVersion),
              "to_version" -> Json.str(transition.toVersion),
              "change_count" -> Json.num(transition.changes.length),
              "action_count" -> Json.num(transition.actions.length)
            )
          }
      Json.obj(
        "schema_version" -> Json.str("1"),
        "kind" -> Json.str("release-index-validation"),
        "status" -> Json.str("ok"),
        "path" -> Json.str(path.toAbsolutePath.normalize.toString),
        "pair_count" -> Json.num(transitions.size),
        "pairs" -> Json.arr(pairs*)
      )
    }
