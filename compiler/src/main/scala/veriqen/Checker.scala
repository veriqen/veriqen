package veriqen

import scala.collection.mutable
import scala.util.boundary
import scala.util.boundary.break

object Checker:
  def check(module: Module): Either[VeriqenError, CheckedModule] =
    checkProgram(List(module)).flatMap(_.find(_.module.name == module.name).toRight {
      VeriqenError("type.module-not-checked", ErrorCategory.Type, s"Module '${module.name}' was not checked", None)
    })

  def checkProgram(modules: List[Module]): Either[VeriqenError, List[CheckedModule]] =
    for
      collected <- modules.foldLeft[Either[VeriqenError, List[CollectedModule]]](Right(Nil)) {
        case (Right(acc), module) => collectModule(module).map(acc :+ _)
        case (left @ Left(_), _) => left
      }
      envByModule = collected.map(item => item.module.name -> item.localEnv).toMap
      checked <- collected.foldLeft[Either[VeriqenError, List[CheckedModule]]](Right(Nil)) {
        case (Right(acc), collectedModule) =>
          for
            signatureEnv <- accessibleEnv(collectedModule.module, collectedModule.localEnv, envByModule)
            checker = new Checker(collectedModule.module.name, signatureEnv)
            typedVals <- checker.checkTopVals(collectedModule.module.vals)
            typedDefs <- checker.checkDefs(collectedModule.module.defs)
            entities = collectedModule.entities ++
              typedVals.map(tv => Entity("val", tv.name, tv.entityId, collectedModule.module.name, tv.tpe.render, Set.empty)) ++
              typedDefs.map(td =>
                Entity("def", td.name, td.entityId, collectedModule.module.name, td.returnType.render, td.declaredEffects)
              )
          yield acc :+ CheckedModule(collectedModule.module, typedDefs, typedVals, entities)
        case (left @ Left(_), _) => left
      }
    yield checked

  def resolveTypeRefStatic(typeRef: TypeRef, typeParams: Set[String]): Type =
    typeRef.name match
      case "Int" => IntType
      case "String" => StringType
      case "Bool" => BoolType
      case "Unit" => UnitType
      case name if typeParams.contains(name) => GenericType(name)
      case other => NamedType(other, typeRef.args.map(resolveTypeRefStatic(_, typeParams)))

  private final case class BuiltinSig(id: String, params: List[Type], result: Type, effects: Set[String])
  private final case class EnumInfo(name: String, typeParams: List[String], cases: Map[String, CtorSig])
  private final case class CtorSig(id: String, enumName: String, typeParams: List[String], fields: List[Type])
  private final case class DefSig(id: String, name: String, typeParams: List[String], params: List[Type], result: Type, effects: Set[String])
  private final case class ValSig(id: String, name: String, tpe: Type)
  private final case class SignatureEnv(
      enums: Map[String, EnumInfo],
      defs: Map[String, DefSig],
      vals: Map[String, ValSig],
      builtins: Map[String, BuiltinSig]
  )

  private final case class CollectedModule(module: Module, localEnv: SignatureEnv, entities: List[Entity])

  private final class Collector(moduleName: String):
    private val entityBuffer = mutable.ListBuffer.empty[Entity]

    def entities: List[Entity] = entityBuffer.toList

    def collect(module: Module): Either[VeriqenError, SignatureEnv] =
      boundary:
        val enumMap = mutable.LinkedHashMap.empty[String, EnumInfo]
        val defMap = mutable.LinkedHashMap.empty[String, DefSig]
        val valMap = mutable.LinkedHashMap.empty[String, ValSig]
        val termNames = mutable.LinkedHashSet.empty[String]

        def reserveTermName(kind: String, name: String, span: Span): Unit =
          if termNames.contains(name) then
            break(Left(duplicate(kind, name, span)))
          termNames += name

        for enumDef <- module.enums do
          if enumMap.contains(enumDef.name) then
            break(Left(duplicate("enum", enumDef.name, enumDef.span)))
          val ctorMap = mutable.LinkedHashMap.empty[String, CtorSig]
          entityBuffer += Entity("enum", enumDef.name, enumId(moduleName, enumDef.name), moduleName, enumDef.name, Set.empty)
          for enumCase <- enumDef.cases do
            reserveTermName("constructor", enumCase.name, enumCase.span)
            val fields = enumCase.fields.map(field => resolveTypeRefStatic(field.tpe, enumDef.typeParams.toSet))
            val ctor = CtorSig(ctorId(moduleName, enumDef.name, enumCase.name), enumDef.name, enumDef.typeParams, fields)
            ctorMap += enumCase.name -> ctor
            entityBuffer += Entity(
              "constructor",
              enumCase.name,
              ctor.id,
              moduleName,
              s"${enumDef.name}[${enumDef.typeParams.mkString(", ")}]",
              Set.empty
            )
          enumMap += enumDef.name -> EnumInfo(enumDef.name, enumDef.typeParams, ctorMap.toMap)

        for topVal <- module.vals do
          reserveTermName("top-level name", topVal.name, topVal.span)
          valMap += topVal.name -> ValSig(valId(moduleName, topVal.name), topVal.name, resolveTypeRefStatic(topVal.tpe, Set.empty))

        for defDef <- module.defs do
          reserveTermName("top-level name", defDef.name, defDef.span)
          val paramTypes = defDef.params.map(param => resolveTypeRefStatic(param.tpe, defDef.typeParams.toSet))
          val resultType = resolveTypeRefStatic(defDef.returnType, defDef.typeParams.toSet)
          defMap += defDef.name -> DefSig(
            defId(moduleName, defDef.name),
            defDef.name,
            defDef.typeParams,
            paramTypes,
            resultType,
            defDef.declaredEffects.toSet
          )

        Right(
          SignatureEnv(
            enumMap.toMap,
            defMap.toMap,
            valMap.toMap,
            builtins(moduleName)
          )
        )

    private def duplicate(kind: String, name: String, span: Span): VeriqenError =
      VeriqenError(
        "type.duplicate-definition",
        ErrorCategory.Type,
        s"Duplicate $kind '$name'",
        Some(span)
      )

  private def collectModule(module: Module): Either[VeriqenError, CollectedModule] =
    val collector = new Collector(module.name)
    collector.collect(module).map(localEnv => CollectedModule(module, localEnv, collector.entities))

  private def accessibleEnv(
      module: Module,
      localEnv: SignatureEnv,
      envByModule: Map[String, SignatureEnv]
  ): Either[VeriqenError, SignatureEnv] =
    module.uses.foldLeft[Either[VeriqenError, SignatureEnv]](Right(localEnv)) { (acc, useDecl) =>
      for
        current <- acc
        imported <- envByModule.get(useDecl.moduleName).toRight(
          VeriqenError(
            "module.import-not-found",
            ErrorCategory.Type,
            s"Imported module '${useDecl.moduleName}' was not loaded",
            Some(useDecl.span)
          )
        )
        _ <- ensureImportedTermsDisjoint(current, imported, useDecl)
        mergedEnums <- mergeNamedMap("enum", current.enums, imported.enums, useDecl)
      yield SignatureEnv(mergedEnums, current.defs ++ imported.defs, current.vals ++ imported.vals, current.builtins)
    }

  private def mergeNamedMap[A](
      kind: String,
      current: Map[String, A],
      imported: Map[String, A],
      useDecl: UseDecl
  ): Either[VeriqenError, Map[String, A]] =
    imported.keys.find(current.contains) match
      case Some(conflict) =>
        Left(
          VeriqenError(
            "type.ambiguous-import",
            ErrorCategory.Type,
            s"Importing module '${useDecl.moduleName}' introduces conflicting $kind '$conflict'",
            Some(useDecl.span)
          )
        )
      case None =>
        Right(current ++ imported)

  private def ensureImportedTermsDisjoint(
      current: SignatureEnv,
      imported: SignatureEnv,
      useDecl: UseDecl
  ): Either[VeriqenError, Unit] =
    val currentTerms = termNameKinds(current)
    val importedTerms = termNameKinds(imported)
    importedTerms.keys.find(currentTerms.contains) match
      case Some(conflict) =>
        Left(
          VeriqenError(
            "type.ambiguous-import",
            ErrorCategory.Type,
            s"Importing module '${useDecl.moduleName}' introduces conflicting term name '$conflict' (${currentTerms(conflict)} vs ${importedTerms(conflict)})",
            Some(useDecl.span)
          )
        )
      case None =>
        Right(())

  private def termNameKinds(signatures: SignatureEnv): Map[String, String] =
    val valTerms = signatures.vals.keysIterator.map(_ -> "top-level value")
    val defTerms = signatures.defs.keysIterator.map(_ -> "definition")
    val constructorTerms =
      signatures.enums.valuesIterator.flatMap(_.cases.keysIterator.map(_ -> "constructor"))
    (valTerms ++ defTerms ++ constructorTerms).toMap

  private final case class LocalBinding(tpe: Type, id: String)
  private final case class Env(
      moduleName: String,
      signatures: SignatureEnv,
      locals: Map[String, LocalBinding],
      currentTypeParams: Set[String]
  )

  private final case class InferResult(expr: TypedExpr, effects: Set[String], callees: Set[String])

  private final class TypeContext:
    private var nextId = 0
    private val subst = mutable.Map.empty[Int, Type]

    def freshVar(): Type =
      val id = nextId
      nextId += 1
      InferType(id)

    def applySubst(tpe: Type): Type =
      prune(tpe)

    def unify(left: Type, right: Type, span: Span): Either[VeriqenError, Unit] =
      val l = prune(left)
      val r = prune(right)
      (l, r) match
        case (InferType(id), other) => bind(id, other, span)
        case (other, InferType(id)) => bind(id, other, span)
        case (GenericType(a), GenericType(b)) if a == b => Right(())
        case (IntType, IntType) => Right(())
        case (StringType, StringType) => Right(())
        case (BoolType, BoolType) => Right(())
        case (UnitType, UnitType) => Right(())
        case (FunctionType(lp, lr, le), FunctionType(rp, rr, re)) if lp.length == rp.length && le == re =>
          unifyAll(lp.zip(rp) :+ (lr -> rr), span)
        case (NamedType(ln, la), NamedType(rn, ra)) if ln == rn && la.length == ra.length =>
          unifyAll(la.zip(ra), span)
        case _ =>
          Left(
            VeriqenError(
              "type.unification-failed",
              ErrorCategory.Type,
              s"Cannot unify ${l.render} with ${r.render}",
              Some(span)
            )
          )

    private def bind(id: Int, tpe: Type, span: Span): Either[VeriqenError, Unit] =
      val pruned = prune(tpe)
      if pruned == InferType(id) then Right(())
      else if occurs(id, pruned) then
        Left(
          VeriqenError(
            "type.occurs-check",
            ErrorCategory.Type,
            s"Infinite type involving ${pruned.render}",
            Some(span)
          )
        )
      else
        subst += id -> pruned
        Right(())

    private def occurs(id: Int, tpe: Type): Boolean =
      prune(tpe) match
        case InferType(other) => id == other
        case FunctionType(params, result, _) => params.exists(occurs(id, _)) || occurs(id, result)
        case NamedType(_, args) => args.exists(occurs(id, _))
        case _ => false

    private def unifyAll(pairs: List[(Type, Type)], span: Span): Either[VeriqenError, Unit] =
      pairs.foldLeft[Either[VeriqenError, Unit]](Right(())) {
        case (Right(_), (l, r)) => unify(l, r, span)
        case (left @ Left(_), _) => left
      }

    private def prune(tpe: Type): Type =
      tpe match
        case InferType(id) if subst.contains(id) =>
          val updated = prune(subst(id))
          subst.update(id, updated)
          updated
        case NamedType(name, args) =>
          NamedType(name, args.map(prune))
        case FunctionType(params, result, effects) =>
          FunctionType(params.map(prune), prune(result), effects)
        case other => other

  private final class Checker(moduleName: String, signatures: SignatureEnv):
    private val builtinsByName = signatures.builtins

    def checkTopVals(vals: List[TopValDef]): Either[VeriqenError, List[TypedTopVal]] =
      vals.foldLeft[Either[VeriqenError, List[TypedTopVal]]](Right(Nil)) {
        case (Right(acc), topVal) =>
          checkTopVal(topVal).map(acc :+ _)
        case (left @ Left(_), _) => left
      }

    def checkDefs(defs: List[DefDef]): Either[VeriqenError, List[TypedDef]] =
      defs.foldLeft[Either[VeriqenError, List[TypedDef]]](Right(Nil)) {
        case (Right(acc), defDef) =>
          checkDef(defDef).map(acc :+ _)
        case (left @ Left(_), _) => left
      }

    private def baseEnv(typeParams: Set[String]): Env =
      Env(moduleName, signatures, Map.empty, typeParams)

    private def checkTopVal(topVal: TopValDef): Either[VeriqenError, TypedTopVal] =
      val ctx = new TypeContext
      val env = baseEnv(Set.empty)
      for
        inferred <- inferExpr(env, topVal.expr, ctx)
        expected = resolveTypeRefStatic(topVal.tpe, Set.empty)
        _ <- ctx.unify(inferred.expr.tpe, expected, topVal.span)
        effects = inferred.effects
        _ <- ensureEffectsSubset(topVal.name, effects, Set.empty, topVal.span)
      yield TypedTopVal(topVal.name, valId(moduleName, topVal.name), ctx.applySubst(expected), normalizeExpr(inferred.expr, ctx))

    private def checkDef(defDef: DefDef): Either[VeriqenError, TypedDef] =
      val ctx = new TypeContext
      val paramTypes = defDef.params.map(param => resolveTypeRefStatic(param.tpe, defDef.typeParams.toSet))
      for
        locals <- bindLocalNames(Map.empty, defDef.params.zip(paramTypes).map { case (param, tpe) => (param.name, tpe, param.span) }, "Parameter")
        expectedReturn = resolveTypeRefStatic(defDef.returnType, defDef.typeParams.toSet)
        env = Env(moduleName, signatures, locals, defDef.typeParams.toSet)
        inferred <- inferExpr(env, defDef.body, ctx)
        _ <- ctx.unify(inferred.expr.tpe, expectedReturn, defDef.body.span)
        inferredEffects = inferred.effects
        _ <- ensureEffectsSubset(defDef.name, inferredEffects, defDef.declaredEffects.toSet, defDef.span)
      yield TypedDef(
        defDef.name,
        defId(moduleName, defDef.name),
        defDef.typeParams,
        defDef.params,
        ctx.applySubst(expectedReturn),
        defDef.declaredEffects.toSet,
        inferredEffects,
        normalizeExpr(inferred.expr, ctx),
        inferred.callees
      )

    private def ensureEffectsSubset(
        owner: String,
        inferred: Set[String],
        declared: Set[String],
        span: Span
    ): Either[VeriqenError, Unit] =
      val unexpected = inferred.diff(declared)
      if unexpected.isEmpty then Right(())
      else
        Left(
          VeriqenError(
            "effect.undeclared-effect",
            ErrorCategory.Effect,
            s"$owner uses undeclared effects: ${unexpected.toList.sorted.mkString(", ")}",
            Some(span)
          )
        )

    private def inferExpr(env: Env, expr: Expr, ctx: TypeContext): Either[VeriqenError, InferResult] =
      expr match
        case IntExpr(value, span) =>
          Right(InferResult(TypedInt(value, IntType, Set.empty, span), Set.empty, Set.empty))
        case StringExpr(value, span) =>
          Right(InferResult(TypedString(value, StringType, Set.empty, span), Set.empty, Set.empty))
        case BoolExpr(value, span) =>
          Right(InferResult(TypedBool(value, BoolType, Set.empty, span), Set.empty, Set.empty))
        case UnitExpr(span) =>
          Right(InferResult(TypedUnit(UnitType, Set.empty, span), Set.empty, Set.empty))
        case NameExpr(name, span) =>
          inferName(env, name, span, ctx)
        case FnExpr(params, returnType, declaredEffects, body, span) =>
          inferFn(env, params, returnType, declaredEffects, body, span, ctx)
        case CallExpr(target, args, span) =>
          inferCall(env, target, args, span, ctx)
        case BinaryExpr(op, left, right, span) =>
          inferBinary(env, op, left, right, span, ctx)
        case IfExpr(condition, thenBranch, elseBranch, span) =>
          inferIf(env, condition, thenBranch, elseBranch, span, ctx)
        case BlockExpr(statements, result, span) =>
          inferBlock(env, statements, result, span, ctx)
        case MatchExpr(scrutinee, cases, span) =>
          inferMatch(env, scrutinee, cases, span, ctx)

    private def inferName(env: Env, name: String, span: Span, ctx: TypeContext): Either[VeriqenError, InferResult] =
      env.locals.get(name) match
        case Some(local) =>
          Right(InferResult(TypedName(name, local.id, ctx.applySubst(local.tpe), Set.empty, span), Set.empty, Set.empty))
        case None =>
          env.signatures.vals.get(name) match
            case Some(topVal) =>
              Right(InferResult(TypedName(name, topVal.id, ctx.applySubst(topVal.tpe), Set.empty, span), Set.empty, Set.empty))
            case None =>
              env.signatures.defs.get(name) match
                case Some(sig) =>
                  inferNamedCallableValue(name, sig.id, sig.typeParams, sig.params, sig.result, sig.effects, span, ctx)
                case None =>
                  builtinsByName.get(name) match
                    case Some(sig) =>
                      inferNamedCallableValue(name, sig.id, Nil, sig.params, sig.result, sig.effects, span, ctx)
                    case None =>
                      findCtor(name) match
                        case Some(sig) if sig.fields.isEmpty =>
                          zeroArgCtor(env, name, span, ctx).getOrElse(unknownName(name, span))
                        case Some(sig) =>
                          inferNamedCallableValue(
                            name,
                            sig.id,
                            sig.typeParams,
                            sig.fields,
                            NamedType(sig.enumName, sig.typeParams.map(GenericType.apply)),
                            Set.empty,
                            span,
                            ctx
                          )
                        case None =>
                          unknownName(name, span)

    private def inferFn(
        env: Env,
        params: List[Param],
        returnType: TypeRef,
        declaredEffects: List[String],
        body: Expr,
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      val paramTypes = params.map(param => resolveTypeRefStatic(param.tpe, env.currentTypeParams))
      for
        localBindings <- bindLocalNames(
          env.locals,
          params.zip(paramTypes).map { case (param, tpe) => (param.name, tpe, param.span) },
          "Parameter"
        )
        expectedReturn = resolveTypeRefStatic(returnType, env.currentTypeParams)
        fnEnv = env.copy(locals = env.locals ++ localBindings)
        inferredBody <- inferExpr(fnEnv, body, ctx)
        _ <- ctx.unify(inferredBody.expr.tpe, expectedReturn, body.span)
        _ <- ensureEffectsSubset("fn literal", inferredBody.effects, declaredEffects.toSet, span)
      yield
        val finalType = FunctionType(paramTypes.map(ctx.applySubst), ctx.applySubst(expectedReturn), declaredEffects.toSet)
        InferResult(
          TypedFn(
            params,
            declaredEffects.toSet,
            inferredBody.effects,
            normalizeExpr(inferredBody.expr, ctx),
            finalType,
            Set.empty,
            span
          ),
          Set.empty,
          Set.empty
        )

    private def inferCall(
        env: Env,
        target: Expr,
        args: List[Expr],
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      for
        inferredTarget <- inferExpr(env, target, ctx)
        targetType = ctx.applySubst(inferredTarget.expr.tpe)
        functionType <- targetType match
          case functionType: FunctionType =>
            Right(functionType)
          case other =>
            Left(
              VeriqenError(
                "type.not-callable",
                ErrorCategory.Type,
                s"Expression of type ${other.render} is not callable",
                Some(target.span)
              )
            )
        result <- inferCallable(env, normalizeExpr(inferredTarget.expr, ctx), inferredTarget, functionType, args, span, ctx)
      yield result

    private def inferNamedCallableValue(
        name: String,
        targetId: String,
        typeParams: List[String],
        paramTypes: List[Type],
        resultType: Type,
        targetEffects: Set[String],
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      val mapping = typeParams.map(_ -> ctx.freshVar()).toMap
      val instantiatedParams = paramTypes.map(instantiate(_, mapping))
      val instantiatedResult = instantiate(resultType, mapping)
      val functionType = FunctionType(instantiatedParams, instantiatedResult, targetEffects)
      Right(InferResult(TypedName(name, targetId, ctx.applySubst(functionType), Set.empty, span), Set.empty, Set.empty))

    private def inferCallable(
        env: Env,
        normalizedTarget: TypedExpr,
        inferredTarget: InferResult,
        functionType: FunctionType,
        args: List[Expr],
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      if args.length != functionType.params.length then
        Left(
          VeriqenError(
            "type.arity-mismatch",
            ErrorCategory.Type,
            s"Callable expects ${functionType.params.length} arguments but got ${args.length}",
            Some(span)
          )
        )
      else
        inferArgs(env, args, ctx).flatMap { inferredArgs =>
          val argPairs = inferredArgs.map(_.expr.tpe).zip(functionType.params)
          argPairs.foldLeft[Either[VeriqenError, Unit]](Right(())) {
            case (Right(_), (actual, expected)) => ctx.unify(actual, expected, span)
            case (left @ Left(_), _) => left
          }.map { _ =>
            val normalizedArgs = inferredArgs.map(r => normalizeExpr(r.expr, ctx))
            val argEffects = inferredArgs.flatMap(_.effects).toSet
            val allEffects = inferredTarget.effects ++ argEffects ++ functionType.effects
            val targetId = normalizedTarget match
              case TypedName(_, resolvedId, _, _, _) => Some(resolvedId)
              case _ => None
            val allCallees = inferredTarget.callees ++ inferredArgs.flatMap(_.callees).toSet ++ targetId.toSet
            InferResult(
              TypedCall(normalizedTarget, targetId, normalizedArgs, ctx.applySubst(functionType.result), allEffects, span),
              allEffects,
              allCallees
            )
          }
        }

    private def inferArgs(env: Env, args: List[Expr], ctx: TypeContext): Either[VeriqenError, List[InferResult]] =
      args.foldLeft[Either[VeriqenError, List[InferResult]]](Right(Nil)) {
        case (Right(acc), expr) => inferExpr(env, expr, ctx).map(acc :+ _)
        case (left @ Left(_), _) => left
      }

    private def inferBinary(
        env: Env,
        op: String,
        left: Expr,
        right: Expr,
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      for
        l <- inferExpr(env, left, ctx)
        r <- inferExpr(env, right, ctx)
        resultType <- op match
          case "+" =>
            (ctx.applySubst(l.expr.tpe), ctx.applySubst(r.expr.tpe)) match
              case (IntType, IntType) =>
                Right(IntType)
              case (StringType, StringType) =>
                Right(StringType)
              case _ =>
                for
                  _ <- ctx.unify(l.expr.tpe, IntType, left.span)
                  _ <- ctx.unify(r.expr.tpe, IntType, right.span)
                yield IntType
          case "-" | "*" =>
            for
              _ <- ctx.unify(l.expr.tpe, IntType, left.span)
              _ <- ctx.unify(r.expr.tpe, IntType, right.span)
            yield IntType
          case "<" | "<=" | ">" | ">=" =>
            for
              _ <- ctx.unify(l.expr.tpe, IntType, left.span)
              _ <- ctx.unify(r.expr.tpe, IntType, right.span)
            yield BoolType
          case "==" =>
            for
              _ <- ctx.unify(l.expr.tpe, r.expr.tpe, span)
            yield BoolType
          case other =>
            Left(
              VeriqenError(
                "type.unsupported-operator",
                ErrorCategory.Type,
                s"Unsupported operator '$other'",
                Some(span)
              )
            )
      yield
        val effects = l.effects ++ r.effects
        InferResult(
          TypedBinary(op, normalizeExpr(l.expr, ctx), normalizeExpr(r.expr, ctx), ctx.applySubst(resultType), effects, span),
          effects,
          l.callees ++ r.callees
        )

    private def inferBlock(
        env: Env,
        statements: List[ValStmt],
        result: Expr,
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      boundary:
        val typedStatements = mutable.ListBuffer.empty[TypedValStmt]
        var currentEnv = env
        var blockEffects = Set.empty[String]
        var callees = Set.empty[String]
        for stmt <- statements do
          inferExpr(currentEnv, stmt.expr, ctx) match
            case Left(error) => break(Left(error))
            case Right(inferred) =>
              val finalType = ctx.applySubst(inferred.expr.tpe)
              bindLocalNames(currentEnv.locals, List((stmt.name, finalType, stmt.span)), "Local binding") match
                case Left(error) => break(Left(error))
                case Right(newBindings) =>
                  typedStatements += TypedValStmt(stmt.name, finalType, normalizeExpr(inferred.expr, ctx), stmt.span)
                  currentEnv = currentEnv.copy(locals = currentEnv.locals ++ newBindings)
                  blockEffects ++= inferred.effects
                  callees ++= inferred.callees
        inferExpr(currentEnv, result, ctx).map { inferredResult =>
          val effects = blockEffects ++ inferredResult.effects
          InferResult(
            TypedBlock(typedStatements.toList, normalizeExpr(inferredResult.expr, ctx), ctx.applySubst(inferredResult.expr.tpe), effects, span),
            effects,
            callees ++ inferredResult.callees
          )
        }

    private def inferIf(
        env: Env,
        condition: Expr,
        thenBranch: Expr,
        elseBranch: Expr,
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      for
        conditionResult <- inferExpr(env, condition, ctx)
        _ <- ctx.unify(conditionResult.expr.tpe, BoolType, condition.span)
        thenResult <- inferExpr(env, thenBranch, ctx)
        elseResult <- inferExpr(env, elseBranch, ctx)
        _ <- ctx.unify(thenResult.expr.tpe, elseResult.expr.tpe, elseBranch.span)
      yield
        val resultType = ctx.applySubst(thenResult.expr.tpe)
        val effects = conditionResult.effects ++ thenResult.effects ++ elseResult.effects
        InferResult(
          TypedIf(
            normalizeExpr(conditionResult.expr, ctx),
            normalizeExpr(thenResult.expr, ctx),
            normalizeExpr(elseResult.expr, ctx),
            resultType,
            effects,
            span
          ),
          effects,
          conditionResult.callees ++ thenResult.callees ++ elseResult.callees
        )

    private def inferMatch(
        env: Env,
        scrutinee: Expr,
        cases: List[MatchCase],
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, InferResult] =
      for
        scrutineeResult <- inferExpr(env, scrutinee, ctx)
        result <- inferMatchCases(env, scrutineeResult, cases, ctx)
        _ <- ensureExhaustiveMatch(scrutineeResult.expr.tpe, result.typedCases, span, ctx)
      yield
        val effects = scrutineeResult.effects ++ result.effects
        InferResult(
          TypedMatch(
            normalizeExpr(scrutineeResult.expr, ctx),
            result.typedCases,
            ctx.applySubst(result.resultType),
            effects,
            span
          ),
          effects,
          scrutineeResult.callees ++ result.callees
        )

    private final case class MatchCaseResult(
        typedCases: List[TypedMatchCase],
        resultType: Type,
        effects: Set[String],
        callees: Set[String]
    )

    private sealed trait GroundValue:
      def render: String

    private final case class GroundBool(value: Boolean) extends GroundValue:
      def render: String = if value then "true" else "false"

    private case object GroundUnit extends GroundValue:
      def render: String = "()"

    private final case class GroundConstructor(name: String, args: List[GroundValue]) extends GroundValue:
      def render: String =
        if args.isEmpty then name else s"$name(${args.map(_.render).mkString(", ")})"

    private def inferMatchCases(
        env: Env,
        scrutinee: InferResult,
        cases: List[MatchCase],
        ctx: TypeContext
    ): Either[VeriqenError, MatchCaseResult] =
      boundary:
        val typedCases = mutable.ListBuffer.empty[TypedMatchCase]
        var commonType: Option[Type] = None
        var effects = Set.empty[String]
        var callees = Set.empty[String]

        for matchCase <- cases do
          inferPattern(env, scrutinee.expr.tpe, matchCase.pattern, ctx) match
            case Left(error) => break(Left(error))
            case Right((typedPattern, bindings)) =>
              ensureReachableMatchCase(scrutinee.expr.tpe, typedCases.toList.map(_.pattern), typedPattern, matchCase.span, ctx) match
                case Left(error) => break(Left(error))
                case Right(_) => ()
              val extendedEnv = env.copy(locals = env.locals ++ bindings)
              inferExpr(extendedEnv, matchCase.body, ctx) match
                case Left(error) => break(Left(error))
                case Right(bodyResult) =>
                  commonType match
                    case Some(existing) =>
                      ctx.unify(existing, bodyResult.expr.tpe, matchCase.body.span) match
                        case Left(error) => break(Left(error))
                        case Right(_) => ()
                    case None =>
                      commonType = Some(bodyResult.expr.tpe)
                  typedCases += TypedMatchCase(typedPattern, normalizeExpr(bodyResult.expr, ctx), matchCase.span)
                  effects ++= bodyResult.effects
                  callees ++= bodyResult.callees

        Right(
          MatchCaseResult(
            typedCases.toList,
            ctx.applySubst(commonType.getOrElse(UnitType)),
            effects,
            callees
          )
        )

    private def ensureExhaustiveMatch(
        scrutineeType: Type,
        typedCases: List[TypedMatchCase],
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, Unit] =
      val normalizedType = ctx.applySubst(scrutineeType)
      val patterns = typedCases.map(_.pattern)
      val missing = missingTopLevelCases(normalizedType, patterns)
      if missing.isEmpty then Right(())
      else if requiresTopLevelCatchAll(normalizedType) then
        Left(
          VeriqenError(
            "type.non-exhaustive-match",
            ErrorCategory.Type,
            s"Non-exhaustive match on ${normalizedType.render}. This bootstrap checker requires a catch-all case for open-domain matches.",
            Some(span)
          )
        )
      else
        Left(
          VeriqenError(
            "type.non-exhaustive-match",
            ErrorCategory.Type,
            s"Non-exhaustive match. Missing cases: ${missing.mkString(", ")}",
            Some(span)
          )
        )

    private def ensureReachableMatchCase(
        scrutineeType: Type,
        priorPatterns: List[TypedPattern],
        currentPattern: TypedPattern,
        span: Span,
        ctx: TypeContext
    ): Either[VeriqenError, Unit] =
      val normalizedType = ctx.applySubst(scrutineeType)
      if isUnreachableMatchCase(normalizedType, priorPatterns, currentPattern) then
        Left(
          VeriqenError(
            "type.unreachable-match-case",
            ErrorCategory.Type,
            unreachableMatchCaseMessage(currentPattern),
            Some(span)
          )
        )
      else
        Right(())

    private def isUnreachableMatchCase(
        scrutineeType: Type,
        priorPatterns: List[TypedPattern],
        currentPattern: TypedPattern
    ): Boolean =
      finiteValues(scrutineeType) match
        case Some(values) =>
          val coveredByCurrent = values.filter(value => patternMatchesValue(currentPattern, value))
          coveredByCurrent.nonEmpty && coveredByCurrent.forall(value => priorPatterns.exists(patternMatchesValue(_, value)))
        case None =>
          if priorPatterns.exists(isTopLevelCatchAllPattern) then true
          else
            scrutineeType match
              case IntType =>
                currentPattern match
                  case TypedLiteralPattern("int", value, _) =>
                    intCoverage(priorPatterns).contains(value)
                  case _ =>
                    false
              case NamedType(enumName, _) =>
                val fullyCoveredConstructors = enumCoverage(priorPatterns)
                currentPattern match
                  case _: TypedWildcardPattern | _: TypedNamePattern =>
                    signatures.enums.get(enumName).exists(info => info.cases.keySet.subsetOf(fullyCoveredConstructors))
                  case TypedConstructorPattern(name, _, _) =>
                    fullyCoveredConstructors.contains(name)
                  case _ =>
                    false
              case _ =>
                false

    private def unreachableMatchCaseMessage(pattern: TypedPattern): String =
      s"Unreachable match case for pattern '${pattern.render}'; earlier cases already cover this pattern."

    private def intCoverage(patterns: List[TypedPattern]): Set[String] =
      patterns.collect {
        case TypedLiteralPattern("int", value, _) => value
      }.toSet

    private def enumCoverage(patterns: List[TypedPattern]): Set[String] =
      patterns.collect {
        case TypedConstructorPattern(name, args, _) if args.forall(isFieldIrrefutablePattern) => name
      }.toSet

    private def missingTopLevelCases(scrutineeType: Type, patterns: List[TypedPattern]): List[String] =
      finiteValues(scrutineeType) match
        case Some(values) =>
          values.filterNot(value => patterns.exists(patternMatchesValue(_, value))).map(_.render)
        case None =>
          if patterns.exists(isTopLevelCatchAllPattern) then Nil
          else
            scrutineeType match
              case NamedType(enumName, _) =>
                signatures.enums.get(enumName) match
                  case Some(enumInfo) =>
                    val coveredConstructors = enumCoverage(patterns)
                    enumInfo.cases.keys.toList.sorted.filterNot(coveredConstructors.contains)
                  case None =>
                    List("<catch-all>")
              case _ =>
                List("<catch-all>")

    private def requiresTopLevelCatchAll(scrutineeType: Type): Boolean =
      finiteValues(scrutineeType).isEmpty &&
        (scrutineeType match
          case NamedType(enumName, _) => signatures.enums.get(enumName).isEmpty
          case _ => true)

    private def isTopLevelCatchAllPattern(pattern: TypedPattern): Boolean =
      pattern match
        case _: TypedWildcardPattern => true
        case _: TypedNamePattern => true
        case _ => false

    private def isFieldIrrefutablePattern(pattern: TypedPattern): Boolean =
      pattern match
        case _: TypedWildcardPattern => true
        case _: TypedNamePattern => true
        case _ => false

    private def matchesBoolLiteral(pattern: TypedPattern, value: String): Boolean =
      pattern match
        case TypedLiteralPattern("bool", literal, _) if literal == value => true
        case _ => false

    private def matchesUnitLiteral(pattern: TypedPattern): Boolean =
      pattern match
        case TypedLiteralPattern("unit", _, _) => true
        case _ => false

    private def finiteValues(tpe: Type, seenEnums: Set[String] = Set.empty): Option[List[GroundValue]] =
      tpe match
        case BoolType =>
          Some(List(GroundBool(true), GroundBool(false)))
        case UnitType =>
          Some(List(GroundUnit))
        case NamedType(enumName, args) =>
          signatures.enums.get(enumName).flatMap { info =>
            if seenEnums.contains(enumName) then None
            else
              val mapping = info.typeParams.zip(args).toMap
              info.cases.toList.sortBy(_._1).foldLeft[Option[List[GroundValue]]](Some(Nil)) {
                case (Some(acc), (name, sig)) =>
                  val fieldDomains = sig.fields.map(field => finiteValues(instantiate(field, mapping), seenEnums + enumName))
                  if fieldDomains.forall(_.isDefined) then
                    val combinations = cartesianProduct(fieldDomains.flatten)
                    Some(acc ++ combinations.map(values => GroundConstructor(name, values)))
                  else None
                case (None, _) =>
                  None
              }
          }
        case _ =>
          None

    private def cartesianProduct(values: List[List[GroundValue]]): List[List[GroundValue]] =
      values match
        case Nil => List(Nil)
        case head :: tail =>
          for
            prefix <- head
            suffix <- cartesianProduct(tail)
          yield prefix :: suffix

    private def patternMatchesValue(pattern: TypedPattern, value: GroundValue): Boolean =
      pattern match
        case _: TypedWildcardPattern | _: TypedNamePattern =>
          true
        case TypedLiteralPattern("bool", literal, _) =>
          value match
            case GroundBool(boolValue) => literal == boolValue.toString
            case _ => false
        case TypedLiteralPattern("unit", _, _) =>
          value == GroundUnit
        case TypedConstructorPattern(name, args, _) =>
          value match
            case GroundConstructor(valueName, valueArgs) =>
              name == valueName &&
                args.length == valueArgs.length &&
                args.zip(valueArgs).forall { case (argPattern, argValue) => patternMatchesValue(argPattern, argValue) }
            case _ =>
              false
        case TypedLiteralPattern("int", literal, _) =>
          false
        case TypedLiteralPattern(_, _, _) =>
          false

    private def inferPattern(
        env: Env,
        scrutineeType: Type,
        pattern: Pattern,
        ctx: TypeContext
    ): Either[VeriqenError, (TypedPattern, Map[String, LocalBinding])] =
      pattern match
        case WildcardPattern(_) =>
          Right(TypedWildcardPattern(ctx.applySubst(scrutineeType)) -> Map.empty)
        case NamePattern(name, span) =>
          val finalType = ctx.applySubst(scrutineeType)
          bindLocalNames(env.locals, List((name, finalType, span)), "Pattern binding")
            .map(bindings => TypedNamePattern(name, finalType) -> bindings)
        case IntPattern(value, span) =>
          ctx.unify(scrutineeType, IntType, span).map(_ => TypedLiteralPattern("int", value.toString, IntType) -> Map.empty)
        case BoolPattern(value, span) =>
          ctx.unify(scrutineeType, BoolType, span).map(_ => TypedLiteralPattern("bool", value.toString, BoolType) -> Map.empty)
        case UnitPattern(span) =>
          ctx.unify(scrutineeType, UnitType, span).map(_ => TypedLiteralPattern("unit", "()", UnitType) -> Map.empty)
        case ConstructorPattern(name, args, span) =>
          findCtor(name) match
            case None =>
              Left(
                VeriqenError(
                  "type.unknown-constructor",
                  ErrorCategory.Type,
                  s"Unknown constructor '$name'",
                  Some(span)
                )
              )
            case Some(sig) =>
              if sig.fields.length != args.length then
                Left(
                  VeriqenError(
                    "type.pattern-arity-mismatch",
                    ErrorCategory.Type,
                    s"Constructor '$name' expects ${sig.fields.length} pattern arguments but got ${args.length}",
                    Some(span)
                  )
                )
              else
                val mapping = sig.typeParams.map(_ -> ctx.freshVar()).toMap
                val resultType = instantiate(NamedType(sig.enumName, sig.typeParams.map(GenericType.apply)), mapping)
                ctx.unify(scrutineeType, resultType, span).flatMap { _ =>
                  val bound = mutable.LinkedHashMap.empty[String, LocalBinding]
                  val typedArgs = mutable.ListBuffer.empty[TypedPattern]
                  val fieldTypes = sig.fields.map(instantiate(_, mapping))
                  args.zip(fieldTypes).foldLeft[Either[VeriqenError, Unit]](Right(())) {
                    case (Right(_), (argPattern, fieldType)) =>
                      inferPattern(env.copy(locals = env.locals ++ bound), fieldType, argPattern, ctx) match
                        case Left(error) => Left(error)
                        case Right((typedArg, bindings)) =>
                          typedArgs += typedArg
                          bound ++= bindings
                          Right(())
                    case (left @ Left(_), _) => left
                }.map(_ => TypedConstructorPattern(name, typedArgs.toList, ctx.applySubst(resultType)) -> bound.toMap)
                }

    private def bindLocalNames(
        existing: Map[String, LocalBinding],
        additions: List[(String, Type, Span)],
        bindingKind: String
    ): Either[VeriqenError, Map[String, LocalBinding]] =
      boundary:
        val newBindings = mutable.LinkedHashMap.empty[String, LocalBinding]
        var seen = existing.keySet
        for (name, tpe, span) <- additions do
          if seen.contains(name) then
            break(Left(bindingNameConflict(bindingKind, name, span)))
          seen += name
          newBindings += name -> LocalBinding(tpe, localId(moduleName, name, span))
        Right(newBindings.toMap)

    private def bindingNameConflict(bindingKind: String, name: String, span: Span): VeriqenError =
      VeriqenError(
        "type.binding-name-conflict",
        ErrorCategory.Type,
        s"$bindingKind '$name' conflicts with an existing local name in scope.",
        Some(span)
      )

    private def normalizeExpr(expr: TypedExpr, ctx: TypeContext): TypedExpr =
      expr match
        case TypedInt(value, tpe, effects, span) =>
          TypedInt(value, ctx.applySubst(tpe), effects, span)
        case TypedString(value, tpe, effects, span) =>
          TypedString(value, ctx.applySubst(tpe), effects, span)
        case TypedBool(value, tpe, effects, span) =>
          TypedBool(value, ctx.applySubst(tpe), effects, span)
        case TypedUnit(tpe, effects, span) =>
          TypedUnit(ctx.applySubst(tpe), effects, span)
        case TypedName(name, resolvedId, tpe, effects, span) =>
          TypedName(name, resolvedId, ctx.applySubst(tpe), effects, span)
        case TypedFn(params, declaredEffects, inferredEffects, body, tpe, effects, span) =>
          TypedFn(params, declaredEffects, inferredEffects, normalizeExpr(body, ctx), ctx.applySubst(tpe), effects, span)
        case TypedCall(target, targetId, args, tpe, effects, span) =>
          TypedCall(normalizeExpr(target, ctx), targetId, args.map(normalizeExpr(_, ctx)), ctx.applySubst(tpe), effects, span)
        case TypedBinary(op, left, right, tpe, effects, span) =>
          TypedBinary(op, normalizeExpr(left, ctx), normalizeExpr(right, ctx), ctx.applySubst(tpe), effects, span)
        case TypedIf(condition, thenBranch, elseBranch, tpe, effects, span) =>
          TypedIf(
            normalizeExpr(condition, ctx),
            normalizeExpr(thenBranch, ctx),
            normalizeExpr(elseBranch, ctx),
            ctx.applySubst(tpe),
            effects,
            span
          )
        case TypedBlock(statements, result, tpe, effects, span) =>
          TypedBlock(
            statements.map(stmt => stmt.copy(tpe = ctx.applySubst(stmt.tpe), expr = normalizeExpr(stmt.expr, ctx))),
            normalizeExpr(result, ctx),
            ctx.applySubst(tpe),
            effects,
            span
          )
        case TypedMatch(scrutinee, cases, tpe, effects, span) =>
          TypedMatch(
            normalizeExpr(scrutinee, ctx),
            cases.map(c => c.copy(body = normalizeExpr(c.body, ctx))),
            ctx.applySubst(tpe),
            effects,
            span
          )

    private def zeroArgCtor(env: Env, name: String, span: Span, ctx: TypeContext): Option[Either[VeriqenError, InferResult]] =
      findCtor(name).filter(_.fields.isEmpty).map { sig =>
        val mapping = sig.typeParams.map(_ -> ctx.freshVar()).toMap
        val result = instantiate(NamedType(sig.enumName, sig.typeParams.map(GenericType.apply)), mapping)
        Right(InferResult(TypedName(name, sig.id, ctx.applySubst(result), Set.empty, span), Set.empty, Set.empty))
      }

    private def unknownName(name: String, span: Span): Either[VeriqenError, InferResult] =
      Left(
        VeriqenError(
          "type.unknown-name",
          ErrorCategory.Type,
          s"Unknown name '$name'",
          Some(span)
        )
      )

    private def instantiate(tpe: Type, mapping: Map[String, Type]): Type =
      tpe match
        case GenericType(name) => mapping.getOrElse(name, tpe)
        case FunctionType(params, result, effects) =>
          FunctionType(params.map(instantiate(_, mapping)), instantiate(result, mapping), effects)
        case NamedType(name, args) => NamedType(name, args.map(instantiate(_, mapping)))
        case other => other

    private def findCtor(name: String): Option[CtorSig] =
      signatures.enums.valuesIterator.flatMap(_.cases.get(name)).toSeq.headOption

  private def builtins(moduleName: String): Map[String, BuiltinSig] =
    Map(
      "printInt" -> BuiltinSig("builtin::printInt", List(IntType), UnitType, Set("Io")),
      "printString" -> BuiltinSig("builtin::printString", List(StringType), UnitType, Set("Io"))
    )

  def moduleId(moduleName: String): String = s"module::$moduleName"
  def enumId(moduleName: String, name: String): String = s"enum::$moduleName::$name"
  def ctorId(moduleName: String, enumName: String, name: String): String = s"ctor::$moduleName::$enumName::$name"
  def defId(moduleName: String, name: String): String = s"def::$moduleName::$name"
  def valId(moduleName: String, name: String): String = s"val::$moduleName::$name"
  def localId(moduleName: String, name: String, span: Span): String =
    s"local::$moduleName::$name@${span.start.line}:${span.start.column}"
