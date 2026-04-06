package veriqen

object Inspector:
  def inspectWorkspace(targetPath: java.nio.file.Path): Either[VeriqenError, Json] =
    WorkspaceManifest.loadForTarget(targetPath).flatMap { manifest =>
      val effectiveTargetVersion = manifest.toolchainVersion.getOrElse(MigrationCli.CurrentToolchainVersion)
      PackageManifest.graphStatus(targetPath, effectiveTargetVersion, manifest).map { packageGraph =>
      Json.obj(
        "status" -> Json.str("ok"),
        "stage" -> Json.str("workspace"),
        "data" -> Json.obj(
          "workspace" -> manifest.toInspectJson,
          "package_graph" -> packageGraph.toJson
        )
      )
      }
    }

  def inspectAst(module: Module): Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(module.name),
      "stage" -> Json.str("ast"),
      "data" -> moduleToJson(module)
    )

  def inspectModules(rootModule: Module, allModules: List[Module], modulePaths: Map[String, java.nio.file.Path]): Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(rootModule.name),
      "stage" -> Json.str("modules"),
      "data" -> Json.obj(
        "root" -> Json.str(rootModule.name),
        "modules" -> Json.arr(
          allModules.sortBy(_.name).map { module =>
            Json.obj(
              "name" -> Json.str(module.name),
              "path" -> Json.str(modulePaths.get(module.name).map(_.toString).getOrElse("")),
              "uses" -> Json.arr(module.uses.map(useDecl => Json.str(useDecl.moduleName))*)
            )
          }*
        )
      )
    )

  def inspectCore(checked: CheckedModule): Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(checked.module.name),
      "stage" -> Json.str("core"),
      "data" -> Json.obj(
        "defs" -> Json.arr(checked.typedDefs.map(_.toJson)*),
        "vals" -> Json.arr(checked.typedVals.map(_.toJson)*)
      )
    )

  def inspectEntities(checked: CheckedModule): Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(checked.module.name),
      "stage" -> Json.str("entities"),
      "data" -> Json.arr(checked.entities.sortBy(_.id).map(_.toJson)*)
    )

  def inspectEffects(checked: CheckedModule): Json =
    Json.obj(
      "status" -> Json.str("ok"),
      "module" -> Json.str(checked.module.name),
      "stage" -> Json.str("effects"),
      "data" -> Json.arr(
        checked.typedDefs.map { definition =>
          Json.obj(
            "name" -> Json.str(definition.name),
            "id" -> Json.str(definition.entityId),
            "declared" -> Json.arr(definition.declaredEffects.toList.sorted.map(Json.str)*),
            "inferred" -> Json.arr(definition.inferredEffects.toList.sorted.map(Json.str)*),
            "callees" -> Json.arr(definition.callees.toList.sorted.map(Json.str)*)
          )
        }*
      )
    )

  private def moduleToJson(module: Module): Json =
    Json.obj(
      "name" -> Json.str(module.name),
      "uses" -> Json.arr(module.uses.map(useToJson)*),
      "items" -> Json.arr(module.items.map(topLevelToJson)*)
    )

  private def useToJson(useDecl: UseDecl): Json =
    Json.obj(
      "node" -> Json.str("use"),
      "module" -> Json.str(useDecl.moduleName),
      "span" -> useDecl.span.toJson
    )

  private def topLevelToJson(item: TopLevel): Json =
    item match
      case enumDef: EnumDef =>
        Json.obj(
          "node" -> Json.str("enum"),
          "name" -> Json.str(enumDef.name),
          "typeParams" -> Json.arr(enumDef.typeParams.map(Json.str)*),
          "cases" -> Json.arr(enumDef.cases.map(enumCaseToJson)*),
          "span" -> enumDef.span.toJson
        )
      case defDef: DefDef =>
        Json.obj(
          "node" -> Json.str("fn"),
          "name" -> Json.str(defDef.name),
          "typeParams" -> Json.arr(defDef.typeParams.map(Json.str)*),
          "params" -> Json.arr(
            defDef.params.map(param =>
              Json.obj(
                "name" -> Json.str(param.name),
                "type" -> typeRefToJson(param.tpe)
              )
            )*
          ),
          "returnType" -> typeRefToJson(defDef.returnType),
          "effects" -> Json.arr(defDef.declaredEffects.map(Json.str)*),
          "body" -> exprToJson(defDef.body),
          "span" -> defDef.span.toJson
        )
      case topVal: TopValDef =>
        Json.obj(
          "node" -> Json.str("val"),
          "name" -> Json.str(topVal.name),
          "type" -> typeRefToJson(topVal.tpe),
          "expr" -> exprToJson(topVal.expr),
          "span" -> topVal.span.toJson
        )

  private def enumCaseToJson(enumCase: EnumCase): Json =
    Json.obj(
      "name" -> Json.str(enumCase.name),
      "fields" -> Json.arr(
        enumCase.fields.map(field =>
          Json.obj(
            "name" -> Json.str(field.name),
            "type" -> typeRefToJson(field.tpe)
          )
        )*
      ),
      "span" -> enumCase.span.toJson
    )

  private def typeRefToJson(typeRef: TypeRef): Json =
    Json.obj(
      "name" -> Json.str(typeRef.name),
      "args" -> Json.arr(typeRef.args.map(typeRefToJson)*),
      "span" -> typeRef.span.toJson
    )

  private def exprToJson(expr: Expr): Json =
    expr match
      case IntExpr(value, span) =>
        Json.obj("node" -> Json.str("int"), "value" -> Json.num(value), "span" -> span.toJson)
      case StringExpr(value, span) =>
        Json.obj("node" -> Json.str("string"), "value" -> Json.str(value), "span" -> span.toJson)
      case BoolExpr(value, span) =>
        Json.obj("node" -> Json.str("bool"), "value" -> Json.bool(value), "span" -> span.toJson)
      case UnitExpr(span) =>
        Json.obj("node" -> Json.str("unit"), "span" -> span.toJson)
      case NameExpr(name, span) =>
        Json.obj("node" -> Json.str("name"), "name" -> Json.str(name), "span" -> span.toJson)
      case FnExpr(params, returnType, declaredEffects, body, span) =>
        Json.obj(
          "node" -> Json.str("fn-literal"),
          "params" -> Json.arr(
            params.map(param =>
              Json.obj(
                "name" -> Json.str(param.name),
                "type" -> typeRefToJson(param.tpe)
              )
            )*
          ),
          "returnType" -> typeRefToJson(returnType),
          "effects" -> Json.arr(declaredEffects.map(Json.str)*),
          "body" -> exprToJson(body),
          "span" -> span.toJson
        )
      case CallExpr(target, args, span) =>
        Json.obj(
          "node" -> Json.str("call"),
          "target" -> exprToJson(target),
          "args" -> Json.arr(args.map(exprToJson)*),
          "span" -> span.toJson
        )
      case BinaryExpr(op, left, right, span) =>
        Json.obj(
          "node" -> Json.str("binary"),
          "op" -> Json.str(op),
          "left" -> exprToJson(left),
          "right" -> exprToJson(right),
          "span" -> span.toJson
        )
      case IfExpr(condition, thenBranch, elseBranch, span) =>
        Json.obj(
          "node" -> Json.str("if"),
          "condition" -> exprToJson(condition),
          "thenBranch" -> exprToJson(thenBranch),
          "elseBranch" -> exprToJson(elseBranch),
          "span" -> span.toJson
        )
      case BlockExpr(statements, result, span) =>
        Json.obj(
          "node" -> Json.str("block"),
          "statements" -> Json.arr(
            statements.map(stmt =>
              Json.obj(
                "name" -> Json.str(stmt.name),
                "expr" -> exprToJson(stmt.expr),
                "span" -> stmt.span.toJson
              )
            )*
          ),
          "result" -> exprToJson(result),
          "span" -> span.toJson
        )
      case MatchExpr(scrutinee, cases, span) =>
        Json.obj(
          "node" -> Json.str("match"),
          "scrutinee" -> exprToJson(scrutinee),
          "cases" -> Json.arr(
            cases.map(c =>
              Json.obj(
                "pattern" -> patternToJson(c.pattern),
                "body" -> exprToJson(c.body),
                "span" -> c.span.toJson
              )
            )*
          ),
          "span" -> span.toJson
        )

  private def patternToJson(pattern: Pattern): Json =
    pattern match
      case WildcardPattern(span) =>
        Json.obj("node" -> Json.str("wildcard"), "render" -> Json.str(pattern.render), "span" -> span.toJson)
      case NamePattern(name, span) =>
        Json.obj("node" -> Json.str("name"), "name" -> Json.str(name), "render" -> Json.str(pattern.render), "span" -> span.toJson)
      case IntPattern(value, span) =>
        Json.obj("node" -> Json.str("int"), "value" -> Json.num(value), "render" -> Json.str(pattern.render), "span" -> span.toJson)
      case BoolPattern(value, span) =>
        Json.obj("node" -> Json.str("bool"), "value" -> Json.bool(value), "render" -> Json.str(pattern.render), "span" -> span.toJson)
      case UnitPattern(span) =>
        Json.obj("node" -> Json.str("unit"), "render" -> Json.str(pattern.render), "span" -> span.toJson)
      case ConstructorPattern(name, args, span) =>
        Json.obj(
          "node" -> Json.str("constructor"),
          "name" -> Json.str(name),
          "render" -> Json.str(pattern.render),
          "args" -> Json.arr(args.map(patternToJson)*),
          "span" -> span.toJson
        )
