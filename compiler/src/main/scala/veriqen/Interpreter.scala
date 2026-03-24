package veriqen

import scala.collection.mutable
import scala.util.boundary
import scala.util.boundary.break

final case class RunResult(module: String, result: Value, output: List[String]):
  def toJson: Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(module),
      "result" -> Json.str(result.render),
      "output" -> Json.arr(output.map(Json.str)*)
    )

object Interpreter:
  def run(module: CheckedModule, program: List[CheckedModule]): Either[VeriqenError, RunResult] =
    module.typedDefs.find(_.name == "main") match
      case None =>
        Left(
          VeriqenError(
            "runtime.missing-main",
            ErrorCategory.Runtime,
            "No zero-argument main definition found",
            None
          )
        )
      case Some(mainDef) if mainDef.params.nonEmpty =>
        Left(
          VeriqenError(
            "runtime.invalid-main",
            ErrorCategory.Runtime,
            "main must not take parameters in v0",
            None
          )
        )
      case Some(mainDef) =>
        val runtime = new Runtime(program)
        runtime.evalDef(mainDef.entityId, Nil).map(value => RunResult(module.module.name, value, runtime.output.toList))

  private final class Runtime(program: List[CheckedModule]):
    val output: mutable.ListBuffer[String] = mutable.ListBuffer.empty
    private val defs = program.flatMap(_.typedDefs).map(definition => definition.entityId -> definition).toMap
    private val vals = program.flatMap(_.typedVals).map(value => value.entityId -> value).toMap
    private val cachedVals = mutable.Map.empty[String, Value]

    def evalDef(id: String, args: List[Value]): Either[VeriqenError, Value] =
      defs.get(id) match
        case None =>
          Left(
            VeriqenError(
              "runtime.unknown-definition",
              ErrorCategory.Runtime,
              s"Unknown definition id '$id'",
              None
            )
          )
        case Some(definition) =>
          if definition.params.length != args.length then
            Left(
              VeriqenError(
                "runtime.arity-mismatch",
                ErrorCategory.Runtime,
                s"${definition.name} expected ${definition.params.length} arguments but got ${args.length}",
                None
              )
            )
          else
            val locals = definition.params.map(_.name).zip(args).toMap
            eval(definition.body, locals)

    def eval(expr: TypedExpr, locals: Map[String, Value]): Either[VeriqenError, Value] =
      expr match
        case TypedInt(value, _, _, _) => Right(IntValue(value))
        case TypedString(value, _, _, _) => Right(StringValue(value))
        case TypedBool(value, _, _, _) => Right(BoolValue(value))
        case TypedUnit(_, _, _) => Right(UnitValue)
        case TypedName(name, resolvedId, _, _, _) =>
          locals.get(name) match
            case Some(value) => Right(value)
            case None =>
              if resolvedId.startsWith("val::") then evalTopVal(resolvedId)
              else if resolvedId.startsWith("ctor::") then Right(EnumValue(name, Nil))
              else
                Left(
                  VeriqenError(
                    "runtime.unbound-name",
                    ErrorCategory.Runtime,
                    s"Unbound runtime name '$name'",
                    None
                  )
                )
        case TypedCall(target, targetId, args, _, _, _) =>
          evalArgs(args, locals).flatMap { evaluatedArgs =>
            if targetId == "builtin::printInt" then
              evaluatedArgs match
                case List(IntValue(value)) =>
                  output += value.toString
                  Right(UnitValue)
                case _ =>
                  Left(
                    VeriqenError(
                      "runtime.invalid-builtin",
                      ErrorCategory.Runtime,
                      "printInt expects one Int argument",
                      None
                    )
                  )
            else if targetId == "builtin::printString" then
              evaluatedArgs match
                case List(StringValue(value)) =>
                  output += value
                  Right(UnitValue)
                case _ =>
                  Left(
                    VeriqenError(
                      "runtime.invalid-builtin",
                      ErrorCategory.Runtime,
                      "printString expects one String argument",
                      None
                    )
                  )
            else if targetId.startsWith("ctor::") then
              Right(EnumValue(target, evaluatedArgs))
            else if targetId.startsWith("def::") then
              evalDef(targetId, evaluatedArgs)
            else
              Left(
                VeriqenError(
                  "runtime.unsupported-call",
                  ErrorCategory.Runtime,
                  s"Unsupported runtime call target '$targetId'",
                  None
                )
              )
          }
        case TypedBinary(op, left, right, _, _, _) =>
          for
            leftValue <- eval(left, locals)
            rightValue <- eval(right, locals)
            result <- evalBinary(op, leftValue, rightValue)
          yield result
        case TypedBlock(statements, result, _, _, _) =>
          evalBlock(statements, result, locals)
        case TypedMatch(scrutinee, cases, _, _, _) =>
          for
            scrutineeValue <- eval(scrutinee, locals)
            result <- evalMatch(scrutineeValue, cases, locals)
          yield result

    private def evalTopVal(id: String): Either[VeriqenError, Value] =
      cachedVals.get(id) match
        case Some(value) => Right(value)
        case None =>
          vals.get(id) match
            case None =>
              Left(
                VeriqenError(
                  "runtime.unknown-top-val",
                  ErrorCategory.Runtime,
                  s"Unknown top-level value '$id'",
                  None
                )
              )
            case Some(topVal) =>
              eval(topVal.expr, Map.empty).map { value =>
                cachedVals += id -> value
                value
              }

    private def evalArgs(args: List[TypedExpr], locals: Map[String, Value]): Either[VeriqenError, List[Value]] =
      args.foldLeft[Either[VeriqenError, List[Value]]](Right(Nil)) {
        case (Right(acc), expr) => eval(expr, locals).map(acc :+ _)
        case (left @ Left(_), _) => left
      }

    private def evalBinary(op: String, left: Value, right: Value): Either[VeriqenError, Value] =
      (op, left, right) match
        case ("+", IntValue(l), IntValue(r)) => Right(IntValue(l + r))
        case ("+", StringValue(l), StringValue(r)) => Right(StringValue(l + r))
        case ("-", IntValue(l), IntValue(r)) => Right(IntValue(l - r))
        case ("*", IntValue(l), IntValue(r)) => Right(IntValue(l * r))
        case ("==", l, r) => Right(BoolValue(valuesEqual(l, r)))
        case _ =>
          Left(
            VeriqenError(
              "runtime.invalid-binary",
              ErrorCategory.Runtime,
              s"Invalid operands for operator '$op'",
              None
            )
          )

    private def valuesEqual(left: Value, right: Value): Boolean =
      (left, right) match
        case (IntValue(l), IntValue(r)) => l == r
        case (StringValue(l), StringValue(r)) => l == r
        case (BoolValue(l), BoolValue(r)) => l == r
        case (UnitValue, UnitValue) => true
        case (EnumValue(ln, lf), EnumValue(rn, rf)) =>
          ln == rn && lf.length == rf.length && lf.zip(rf).forall((l, r) => valuesEqual(l, r))
        case _ => false

    private def evalBlock(
        statements: List[TypedValStmt],
        result: TypedExpr,
        locals: Map[String, Value]
    ): Either[VeriqenError, Value] =
      boundary:
        var current = locals
        for stmt <- statements do
          eval(stmt.expr, current) match
            case Left(error) => break(Left(error))
            case Right(value) =>
              current = current + (stmt.name -> value)
        eval(result, current)

    private def evalMatch(
        scrutinee: Value,
        cases: List[TypedMatchCase],
        locals: Map[String, Value]
    ): Either[VeriqenError, Value] =
      cases.iterator
        .map(candidate => patternBindings(candidate.pattern, scrutinee).map(bindings => candidate -> bindings))
        .collectFirst { case Some(found) => found } match
        case None =>
          Left(
            VeriqenError(
              "runtime.non-exhaustive-match",
              ErrorCategory.Runtime,
              s"No pattern matched value '${scrutinee.render}'",
              None
            )
          )
        case Some((selectedCase, selectedBindings)) =>
          eval(selectedCase.body, locals ++ selectedBindings)

    private def patternBindings(pattern: TypedPattern, value: Value): Option[Map[String, Value]] =
      (pattern, value) match
        case (_: TypedWildcardPattern, _) => Some(Map.empty)
        case (TypedNamePattern(name, _), v) => Some(Map(name -> v))
        case (TypedLiteralPattern("int", literal, _), IntValue(v)) if literal == v.toString => Some(Map.empty)
        case (TypedLiteralPattern("bool", literal, _), BoolValue(v)) if literal == v.toString => Some(Map.empty)
        case (TypedLiteralPattern("unit", _, _), UnitValue) => Some(Map.empty)
        case (TypedConstructorPattern(name, args, _), EnumValue(actualName, fields))
            if name == actualName && args.length == fields.length =>
          args.zip(fields).foldLeft[Option[Map[String, Value]]](Some(Map.empty)) {
            case (Some(acc), (argPattern, field)) =>
              patternBindings(argPattern, field).map(acc ++ _)
            case (None, _) => None
          }
        case _ => None
