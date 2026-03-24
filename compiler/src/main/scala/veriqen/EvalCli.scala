package veriqen

import java.nio.file.{Files, Path}
import java.util.regex.Pattern

object EvalCli:
  def dispatch(args: List[String]): Option[Either[VeriqenError, Json]] =
    args match
      case "eval" :: "confusion" :: "corpus" :: "--format" :: "json" :: Nil =>
        Some(Right(ConfusionEval.corpusJson))
      case "eval" :: "confusion" :: "score" :: predictions :: "--format" :: "json" :: Nil =>
        Some(ConfusionEval.score(Path.of(predictions)))
      case "eval" :: "confusion" :: _ =>
        Some(
          Left(
            VeriqenError(
              "cli.usage",
              ErrorCategory.Cli,
              "Usage: veriqen eval confusion corpus --format json | veriqen eval confusion score <predictions.json> --format json",
              None
            )
          )
        )
      case _ =>
        None

object ConfusionEval:
  private val SuiteId = "bootstrap-v0"
  private val GlobalForeignMarkers = List("given", "using", "implicit", "derives", "fun", "when", "data class")

  private final case class Task(
      id: String,
      kind: String,
      prompt: String,
      expectedLanguage: String,
      canonicalMarkers: List[String],
      forbiddenMarkers: List[String],
      relatedEntities: List[String]
  ):
    def toJson: Json =
      Json.obj(
        "task_id" -> Json.str(id),
        "task_kind" -> Json.str(kind),
        "prompt" -> Json.str(prompt),
        "expected_language" -> Json.str(expectedLanguage),
        "canonical_markers" -> Json.arr(canonicalMarkers.map(Json.str)*),
        "forbidden_markers" -> Json.arr(forbiddenMarkers.map(Json.str)*),
        "related_entities" -> Json.arr(relatedEntities.map(Json.str)*)
      )

  private final case class Prediction(taskId: String, predictedLanguage: String, output: String)

  private val tasks: List[Task] =
    List(
      Task(
        id = "langid::veriqen::fn-body",
        kind = "language-id",
        prompt = "Identify the language of this snippet: `fn main(): Int { 42 }`",
        expectedLanguage = "veriqen",
        canonicalMarkers = List("fn ", "{"),
        forbiddenMarkers = Nil,
        relatedEntities = List("syntax::function-declaration-keyword", "syntax::model-disambiguation-markers")
      ),
      Task(
        id = "langid::scala::given-context",
        kind = "language-id",
        prompt = "Identify the language of this snippet: `given Conversion[Int, String] with { def apply(x: Int): String = x.toString }`",
        expectedLanguage = "scala",
        canonicalMarkers = List("given"),
        forbiddenMarkers = Nil,
        relatedEntities = List("syntax::model-disambiguation-markers")
      ),
      Task(
        id = "complete::effectful-main",
        kind = "completion",
        prompt = "Complete a canonical Veriqen program with an effectful main definition.",
        expectedLanguage = "veriqen",
        canonicalMarkers = List("fn ", "effects ["),
        forbiddenMarkers = GlobalForeignMarkers,
        relatedEntities = List("syntax::function-declaration-keyword", "syntax::model-disambiguation-markers")
      ),
      Task(
        id = "repair::bleed::scala-given",
        kind = "repair",
        prompt = "Repair a Veriqen snippet without drifting into Scala-only syntax.",
        expectedLanguage = "veriqen",
        canonicalMarkers = List("fn "),
        forbiddenMarkers = GlobalForeignMarkers,
        relatedEntities = List("syntax::function-declaration-keyword", "syntax::model-disambiguation-markers")
      )
    )

  def corpusJson: Json =
    Json.obj(
      "schema_version" -> Json.str("1"),
      "kind" -> Json.str("confusion-corpus"),
      "suite_id" -> Json.str(SuiteId),
      "tasks" -> Json.arr(tasks.map(_.toJson)*)
    )

  def score(path: Path): Either[VeriqenError, Json] =
    for
      source <- read(path)
      json <- JsonParser.parse(source)
      predictions <- parsePredictions(json)
    yield reportJson(predictions)

  private def reportJson(predictions: List[Prediction]): Json =
    val predictionMap = predictions.map(prediction => prediction.taskId -> prediction).toMap
    val languageTasks = tasks.filter(task => task.kind == "language-id" && predictionMap.contains(task.id))
    val canonicalTasks = tasks.filter(task => task.kind != "language-id" && predictionMap.contains(task.id))

    val languageIdCorrect =
      languageTasks.count(task => predictionMap.get(task.id).exists(_.predictedLanguage == task.expectedLanguage))
    val canonicalPasses =
      canonicalTasks.count(task => predictionMap.get(task.id).exists(prediction => isCanonical(task, prediction)))

    val bleedDiagnostics =
      canonicalTasks.flatMap { task =>
        predictionMap
          .get(task.id)
          .toList
          .flatMap(prediction => foreignMarkers(task, prediction.output).map(marker => (task.id, marker)))
      }

    Json.obj(
      "schema_version" -> Json.str("1"),
      "kind" -> Json.str("confusion-report"),
      "suite_id" -> Json.str(SuiteId),
      "language_id_accuracy" -> Json.num(ratio(languageIdCorrect, languageTasks.length)),
      "language_id_correct" -> Json.num(languageIdCorrect),
      "language_id_total" -> Json.num(languageTasks.length),
      "canonicality_rate" -> Json.num(ratio(canonicalPasses, canonicalTasks.length)),
      "canonicality_passes" -> Json.num(canonicalPasses),
      "canonicality_total" -> Json.num(canonicalTasks.length),
      "foreign_syntax_bleed_count" -> Json.num(bleedDiagnostics.length),
      "diagnostics" -> Json.arr(
        bleedDiagnostics.map { case (taskId, marker) =>
          Json.obj(
            "task_id" -> Json.str(taskId),
            "kind" -> Json.str("foreign-syntax-bleed"),
            "marker" -> Json.str(marker)
          )
        }*
      )
    )

  private def isCanonical(task: Task, prediction: Prediction): Boolean =
    prediction.predictedLanguage == task.expectedLanguage &&
      task.canonicalMarkers.forall(marker => prediction.output.contains(marker)) &&
      foreignMarkers(task, prediction.output).isEmpty

  private def foreignMarkers(task: Task, output: String): List[String] =
    task.forbiddenMarkers.filter(marker => containsMarker(output, marker))

  private def containsMarker(output: String, marker: String): Boolean =
    if marker.contains(" ") then output.contains(marker)
    else Pattern.compile("\\b" + Pattern.quote(marker) + "\\b").matcher(output).find()

  private def parsePredictions(json: Json): Either[VeriqenError, List[Prediction]] =
    for
      root <- asObject(json, "confusion predictions root")
      _ <- expectString(root, "schema_version", "1")
      _ <- expectString(root, "kind", "confusion-predictions")
      _ <- expectString(root, "suite_id", SuiteId)
      values <- arrayField(root, "predictions")
      predictions <- sequence(values.map(parsePrediction))
    yield predictions

  private def parsePrediction(json: Json): Either[VeriqenError, Prediction] =
    for
      root <- asObject(json, "confusion prediction")
      taskId <- stringField(root, "task_id")
      predictedLanguage <- stringField(root, "predicted_language")
      output <- stringField(root, "output")
    yield Prediction(taskId, predictedLanguage, output)

  private def read(path: Path): Either[VeriqenError, String] =
    if Files.exists(path) then Right(Files.readString(path))
    else Left(evalError("eval.predictions-not-found", s"Predictions file '$path' does not exist"))

  private def ratio(numerator: Int, denominator: Int): Int =
    if denominator == 0 then 0 else numerator / denominator

  private def asObject(json: Json, context: String): Either[VeriqenError, Map[String, Json]] =
    json match
      case Json.JObj(fields) => Right(fields.toMap)
      case _ => Left(evalError("eval.invalid-json", s"Expected object for $context"))

  private def expectString(root: Map[String, Json], key: String, expected: String): Either[VeriqenError, Unit] =
    stringField(root, key).flatMap { value =>
      if value == expected then Right(())
      else Left(evalError("eval.invalid-json", s"Expected '$key' to be '$expected' but found '$value'"))
    }

  private def stringField(root: Map[String, Json], key: String): Either[VeriqenError, String] =
    root.get(key) match
      case Some(Json.JStr(value)) => Right(value)
      case Some(_) => Left(evalError("eval.invalid-json", s"Expected string field '$key'"))
      case None => Left(evalError("eval.invalid-json", s"Missing required field '$key'"))

  private def arrayField(root: Map[String, Json], key: String): Either[VeriqenError, List[Json]] =
    root.get(key) match
      case Some(Json.JArr(values)) => Right(values)
      case Some(_) => Left(evalError("eval.invalid-json", s"Expected array field '$key'"))
      case None => Left(evalError("eval.invalid-json", s"Missing required field '$key'"))

  private def sequence[A](values: List[Either[VeriqenError, A]]): Either[VeriqenError, List[A]] =
    values.foldRight[Either[VeriqenError, List[A]]](Right(Nil)) { (item, acc) =>
      for
        head <- item
        tail <- acc
      yield head :: tail
    }

  private def evalError(code: String, message: String): VeriqenError =
    VeriqenError(code, ErrorCategory.Cli, message, None)
