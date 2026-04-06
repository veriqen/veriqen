package veriqen

final case class Position(offset: Int, line: Int, column: Int)

final case class Span(start: Position, end: Position):
  def toJson: Json =
    Json.obj(
      "start" -> Json.obj(
        "offset" -> Json.num(start.offset),
        "line" -> Json.num(start.line),
        "column" -> Json.num(start.column)
      ),
      "end" -> Json.obj(
        "offset" -> Json.num(end.offset),
        "line" -> Json.num(end.line),
        "column" -> Json.num(end.column)
      )
    )

object Span:
  val synthetic: Span = Span(Position(0, 1, 1), Position(0, 1, 1))

enum ErrorCategory:
  case Parse, Type, Effect, Runtime, Cli, Migration, Maintainer

final case class VeriqenError(
    code: String,
    category: ErrorCategory,
    message: String,
    span: Option[Span]
):
  def toJson: Json =
    Json.obj(
      "status" -> Json.str("error"),
      "error" -> Json.obj(
        "code" -> Json.str(code),
        "category" -> Json.str(category.toString.toLowerCase),
        "message" -> Json.str(message),
        "span" -> span.map(_.toJson).getOrElse(Json.nul)
      )
    )

sealed trait TopLevel:
  def name: String
  def span: Span

final case class UseDecl(moduleName: String, span: Span)

final case class Module(name: String, uses: List[UseDecl], items: List[TopLevel], span: Span):
  def enums: List[EnumDef] = items.collect { case e: EnumDef => e }
  def defs: List[DefDef] = items.collect { case d: DefDef => d }
  def vals: List[TopValDef] = items.collect { case v: TopValDef => v }

final case class EnumDef(
    name: String,
    typeParams: List[String],
    cases: List[EnumCase],
    span: Span
) extends TopLevel

final case class EnumCase(name: String, fields: List[Field], span: Span)

final case class Field(name: String, tpe: TypeRef, span: Span)

final case class DefDef(
    name: String,
    typeParams: List[String],
    params: List[Param],
    returnType: TypeRef,
    declaredEffects: List[String],
    body: Expr,
    span: Span
) extends TopLevel

final case class TopValDef(
    name: String,
    tpe: TypeRef,
    expr: Expr,
    span: Span
) extends TopLevel

final case class Param(name: String, tpe: TypeRef, span: Span)

final case class ValStmt(name: String, expr: Expr, span: Span)

final case class MatchCase(pattern: Pattern, body: Expr, span: Span)

sealed trait Pattern:
  def span: Span
  def render: String

final case class WildcardPattern(span: Span) extends Pattern:
  def render: String = "_"

final case class NamePattern(name: String, span: Span) extends Pattern:
  def render: String = name

final case class IntPattern(value: Int, span: Span) extends Pattern:
  def render: String = value.toString

final case class BoolPattern(value: Boolean, span: Span) extends Pattern:
  def render: String = if value then "true" else "false"

final case class UnitPattern(span: Span) extends Pattern:
  def render: String = "()"

final case class ConstructorPattern(name: String, args: List[Pattern], span: Span) extends Pattern:
  def render: String =
    if args.isEmpty then name else s"$name(${args.map(_.render).mkString(", ")})"

sealed trait Expr:
  def span: Span

final case class IntExpr(value: Int, span: Span) extends Expr
final case class StringExpr(value: String, span: Span) extends Expr
final case class BoolExpr(value: Boolean, span: Span) extends Expr
final case class UnitExpr(span: Span) extends Expr
final case class NameExpr(name: String, span: Span) extends Expr
final case class FnExpr(
    params: List[Param],
    returnType: TypeRef,
    declaredEffects: List[String],
    body: Expr,
    span: Span
) extends Expr
final case class CallExpr(target: Expr, args: List[Expr], span: Span) extends Expr
final case class BinaryExpr(op: String, left: Expr, right: Expr, span: Span) extends Expr
final case class IfExpr(condition: Expr, thenBranch: Expr, elseBranch: Expr, span: Span) extends Expr
final case class BlockExpr(statements: List[ValStmt], result: Expr, span: Span) extends Expr
final case class MatchExpr(scrutinee: Expr, cases: List[MatchCase], span: Span) extends Expr

final case class TypeRef(name: String, args: List[TypeRef], span: Span)

sealed trait Type:
  def render: String

case object IntType extends Type:
  def render: String = "Int"

case object StringType extends Type:
  def render: String = "String"

case object BoolType extends Type:
  def render: String = "Bool"

case object UnitType extends Type:
  def render: String = "Unit"

final case class FunctionType(params: List[Type], result: Type, effects: Set[String]) extends Type:
  def render: String =
    val paramsRendered = params.map(_.render).mkString(", ")
    val effectSuffix =
      if effects.isEmpty then ""
      else s" effects [${effects.toList.sorted.mkString(", ")}]"
    s"fn($paramsRendered): ${result.render}$effectSuffix"

final case class NamedType(name: String, args: List[Type]) extends Type:
  def render: String =
    if args.isEmpty then name
    else s"$name[${args.map(_.render).mkString(", ")}]"

final case class GenericType(name: String) extends Type:
  def render: String = name

final case class InferType(id: Int) extends Type:
  def render: String = s"?$id"

final case class TypeScheme(typeParams: List[String], params: List[Type], result: Type)

sealed trait TypedExpr:
  def tpe: Type
  def effects: Set[String]
  def span: Span
  def toJson: Json

final case class TypedInt(value: Int, tpe: Type, effects: Set[String], span: Span) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("int"),
      "value" -> Json.num(value),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedString(value: String, tpe: Type, effects: Set[String], span: Span) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("string"),
      "value" -> Json.str(value),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedBool(value: Boolean, tpe: Type, effects: Set[String], span: Span) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("bool"),
      "value" -> Json.bool(value),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedUnit(tpe: Type, effects: Set[String], span: Span) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("unit"),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedName(name: String, resolvedId: String, tpe: Type, effects: Set[String], span: Span)
    extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("name"),
      "name" -> Json.str(name),
      "resolvedId" -> Json.str(resolvedId),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedFn(
    params: List[Param],
    declaredEffects: Set[String],
    inferredEffects: Set[String],
    body: TypedExpr,
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    val renderedParams =
      tpe match
        case FunctionType(paramTypes, _, _) if paramTypes.length == params.length =>
          params.zip(paramTypes).map { case (param, paramType) =>
            Json.obj(
              "name" -> Json.str(param.name),
              "type" -> Json.str(paramType.render)
            )
          }
        case _ =>
          params.map(param =>
            Json.obj(
              "name" -> Json.str(param.name),
              "type" -> Json.str(Checker.resolveTypeRefStatic(param.tpe, Set.empty).render)
            )
          )
    Json.obj(
      "node" -> Json.str("fn"),
      "params" -> Json.arr(renderedParams*),
      "declaredEffects" -> Json.arr(declaredEffects.toList.sorted.map(Json.str)*),
      "inferredEffects" -> Json.arr(inferredEffects.toList.sorted.map(Json.str)*),
      "body" -> body.toJson,
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedCall(
    target: TypedExpr,
    targetId: Option[String],
    args: List[TypedExpr],
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("call"),
      "target" -> target.toJson,
      "targetId" -> targetId.map(Json.str).getOrElse(Json.nul),
      "args" -> Json.arr(args.map(_.toJson)*),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedBinary(
    op: String,
    left: TypedExpr,
    right: TypedExpr,
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("binary"),
      "op" -> Json.str(op),
      "left" -> left.toJson,
      "right" -> right.toJson,
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedIf(
    condition: TypedExpr,
    thenBranch: TypedExpr,
    elseBranch: TypedExpr,
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("if"),
      "condition" -> condition.toJson,
      "thenBranch" -> thenBranch.toJson,
      "elseBranch" -> elseBranch.toJson,
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedBlock(
    statements: List[TypedValStmt],
    result: TypedExpr,
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("block"),
      "statements" -> Json.arr(statements.map(_.toJson)*),
      "result" -> result.toJson,
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedMatch(
    scrutinee: TypedExpr,
    cases: List[TypedMatchCase],
    tpe: Type,
    effects: Set[String],
    span: Span
) extends TypedExpr:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("match"),
      "scrutinee" -> scrutinee.toJson,
      "cases" -> Json.arr(cases.map(_.toJson)*),
      "type" -> Json.str(tpe.render),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*),
      "span" -> span.toJson
    )

final case class TypedValStmt(name: String, tpe: Type, expr: TypedExpr, span: Span):
  def toJson: Json =
    Json.obj(
      "name" -> Json.str(name),
      "type" -> Json.str(tpe.render),
      "expr" -> expr.toJson,
      "span" -> span.toJson
    )

final case class TypedMatchCase(pattern: TypedPattern, body: TypedExpr, span: Span):
  def toJson: Json =
    Json.obj(
      "pattern" -> pattern.toJson,
      "body" -> body.toJson,
      "span" -> span.toJson
    )

sealed trait TypedPattern:
  def toJson: Json
  def render: String

final case class TypedWildcardPattern(tpe: Type) extends TypedPattern:
  def toJson: Json = Json.obj("node" -> Json.str("wildcard"), "type" -> Json.str(tpe.render))
  def render: String = "_"

final case class TypedNamePattern(name: String, tpe: Type) extends TypedPattern:
  def toJson: Json =
    Json.obj("node" -> Json.str("name"), "name" -> Json.str(name), "type" -> Json.str(tpe.render))
  def render: String = name

final case class TypedLiteralPattern(kind: String, value: String, tpe: Type) extends TypedPattern:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str(kind),
      "value" -> Json.str(value),
      "type" -> Json.str(tpe.render)
    )
  def render: String = value

final case class TypedConstructorPattern(name: String, args: List[TypedPattern], tpe: Type) extends TypedPattern:
  def toJson: Json =
    Json.obj(
      "node" -> Json.str("constructor"),
      "name" -> Json.str(name),
      "args" -> Json.arr(args.map(_.toJson)*),
      "type" -> Json.str(tpe.render)
    )
  def render: String =
    if args.isEmpty then name else s"$name(${args.map(_.render).mkString(", ")})"

final case class Entity(kind: String, name: String, id: String, module: String, summary: String, effects: Set[String]):
  def toJson: Json =
    Json.obj(
      "kind" -> Json.str(kind),
      "name" -> Json.str(name),
      "id" -> Json.str(id),
      "module" -> Json.str(module),
      "summary" -> Json.str(summary),
      "effects" -> Json.arr(effects.toList.sorted.map(Json.str)*)
    )

final case class TypedDef(
    name: String,
    entityId: String,
    typeParams: List[String],
    params: List[Param],
    returnType: Type,
    declaredEffects: Set[String],
    inferredEffects: Set[String],
    body: TypedExpr,
    callees: Set[String]
):
  def scheme: TypeScheme =
    TypeScheme(typeParams, params.map(p => Checker.resolveTypeRefStatic(p.tpe, typeParams.toSet)), returnType)

  def toJson: Json =
    Json.obj(
      "name" -> Json.str(name),
      "id" -> Json.str(entityId),
      "typeParams" -> Json.arr(typeParams.map(Json.str)*),
      "params" -> Json.arr(
        params.map(p =>
          Json.obj("name" -> Json.str(p.name), "type" -> Json.str(Checker.resolveTypeRefStatic(p.tpe, typeParams.toSet).render))
        )*
      ),
      "returnType" -> Json.str(returnType.render),
      "declaredEffects" -> Json.arr(declaredEffects.toList.sorted.map(Json.str)*),
      "inferredEffects" -> Json.arr(inferredEffects.toList.sorted.map(Json.str)*),
      "callees" -> Json.arr(callees.toList.sorted.map(Json.str)*),
      "body" -> body.toJson
    )

final case class TypedTopVal(name: String, entityId: String, tpe: Type, expr: TypedExpr):
  def toJson: Json =
    Json.obj(
      "name" -> Json.str(name),
      "id" -> Json.str(entityId),
      "type" -> Json.str(tpe.render),
      "expr" -> expr.toJson
    )

final case class CheckedModule(
    module: Module,
    typedDefs: List[TypedDef],
    typedVals: List[TypedTopVal],
    entities: List[Entity]
)

sealed trait Value:
  def render: String

final case class IntValue(value: Int) extends Value:
  def render: String = value.toString

final case class StringValue(value: String) extends Value:
  def render: String = value

final case class BoolValue(value: Boolean) extends Value:
  def render: String = if value then "true" else "false"

case object UnitValue extends Value:
  def render: String = "()"

final case class EnumValue(name: String, fields: List[Value]) extends Value:
  def render: String =
    if fields.isEmpty then name else s"$name(${fields.map(_.render).mkString(", ")})"

final case class DefValue(name: String, entityId: String, arity: Int) extends Value:
  def render: String = s"<fn $name>"

final case class BuiltinValue(name: String, entityId: String, arity: Int) extends Value:
  def render: String = s"<builtin $name>"

final case class ConstructorFnValue(name: String, entityId: String, arity: Int) extends Value:
  def render: String = s"<ctor $name>"

final case class ClosureValue(
    params: List[String],
    body: TypedExpr,
    captured: Map[String, Value],
    declaredEffects: Set[String]
) extends Value:
  def render: String = "<fn>"
