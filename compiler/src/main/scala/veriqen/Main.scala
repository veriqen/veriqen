package veriqen

import java.nio.file.Path

object Main:
  def main(args: Array[String]): Unit =
    dispatch(args.toList) match
      case Left(error) =>
        Console.err.println(error.toJson.render)
        sys.exit(1)
      case Right(json) =>
        println(json.render)
        sys.exit(exitCodeFor(json))

  def dispatch(args: List[String]): Either[VeriqenError, Json] =
    BenchmarkCli.dispatch(args)
      .orElse(QueryCli.dispatch(args))
      .orElse(MigrationCli.dispatch(args))
      .orElse(EvalCli.dispatch(args))
      .orElse(ReleaseCli.dispatch(args))
      .getOrElse {
      args match
        case "inspect" :: "workspace" :: path :: "--format" :: "json" :: Nil =>
          Inspector.inspectWorkspace(Path.of(path))
        case "check" :: file :: Nil =>
          Driver.compile(Path.of(file)).map(compilation =>
            Json.obj(
              "status" -> Json.str("ok"),
              "module" -> Json.str(compilation.module.name),
              "defs" -> Json.arr(compilation.checked.typedDefs.map(td => Json.str(td.name))*),
              "vals" -> Json.arr(compilation.checked.typedVals.map(tv => Json.str(tv.name))*)
            )
          )
        case "run" :: file :: Nil =>
          Driver.compile(Path.of(file)).flatMap(compilation => Interpreter.run(compilation.checked, compilation.allChecked).map(_.toJson))
        case "inspect" :: file :: "--stage" :: stage :: "--format" :: "json" :: Nil =>
          Driver.compile(Path.of(file)).flatMap { compilation =>
            stage match
              case "ast" => Right(Inspector.inspectAst(compilation.module))
              case "modules" => Right(Inspector.inspectModules(compilation.module, compilation.allModules, compilation.modulePaths))
              case "core" => Right(Inspector.inspectCore(compilation.checked))
              case "entities" => Right(Inspector.inspectEntities(compilation.checked))
              case "effects" => Right(Inspector.inspectEffects(compilation.checked))
              case other =>
                Left(
                  VeriqenError(
                    "cli.invalid-stage",
                    ErrorCategory.Cli,
                    s"Unknown inspect stage '$other'",
                    None
                  )
                )
          }
        case _ =>
          Left(
            VeriqenError(
              "cli.usage",
              ErrorCategory.Cli,
              "Usage: veriqen check <file.veri> | veriqen run <file.veri> | veriqen inspect <file.veri> --stage <ast|modules|core|entities|effects> --format json | veriqen inspect workspace <path> --format json | veriqen benchmark envelope --format json | veriqen benchmark compare --baseline <report.json> --format json | veriqen benchmark gate --baseline <report.json> --profile <default|strict> --format json | veriqen query release-index --format json | veriqen query release-pair --from <version> --to <version> --format json | veriqen query release-gate <path> --from <version> --to <version> --format json | veriqen query package <path> --format json | veriqen query entity <entity-id> --format json | veriqen query pass-contract <pass-id> --format json | veriqen query validation <validation-id> --format json | veriqen query test <test-id> --format json | veriqen query benchmark <benchmark-id> --format json | veriqen query behavior-regression <behavior-regression-id> --format json | veriqen query invariant <invariant-id> --format json | veriqen query unsafe-boundary <boundary-id> --format json | veriqen query impact <entity-id> --from <version> --to <version> --format json [--target <path>] | veriqen compat diff --from <version> --to <version> --format json | veriqen migrate status <path> --from <version> --to <version> --format json | veriqen migrate plan <path> --from <version> --to <version> --format json | veriqen migrate explain <entity-id> --from <version> --to <version> --format json [--target <path>] | veriqen migrate apply <path> --plan <plan.json> --format json | veriqen migrate validate <path> --plan <plan.json> --format json [--strict] | veriqen eval confusion corpus --format json | veriqen eval confusion score <predictions.json> --format json | veriqen eval confusion gate <predictions.json> --profile <frontier|small> --format json | veriqen release validate-workspace <path> --from <version> --to <version> --format json | veriqen release validate-artifact <artifact.json> --format json | veriqen release validate-index <index.json> --format json",
              None
            )
          )
    }

  private def exitCodeFor(json: Json): Int =
    json match
      case Json.JObj(fields) =>
        val fieldMap = fields.toMap
        (fieldMap.get("kind"), fieldMap.get("status")) match
          case (Some(Json.JStr("confusion-gate-report")), Some(Json.JStr("failed"))) => 2
          case (Some(Json.JStr("performance-gate-report")), Some(Json.JStr("failed"))) => 3
          case (Some(Json.JStr("release-workspace-validation")), Some(Json.JStr("failed"))) => 4
          case _ => 0
      case _ =>
        0
