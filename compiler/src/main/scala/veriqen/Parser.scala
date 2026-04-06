package veriqen

import TokenKind.*

object Parser:
  def parseModule(moduleName: String, source: String): Either[VeriqenError, Module] =
    for
      tokens <- Lexer.lex(source)
      parser = new Parser(tokens, moduleName)
      module <- parser.parseModule()
    yield module

  private final class Parser(tokens: List[Token], moduleName: String):
    private var index = 0

    def parseModule(): Either[VeriqenError, Module] =
      val start = current.span.start
      val uses = scala.collection.mutable.ListBuffer.empty[UseDecl]
      val items = scala.collection.mutable.ListBuffer.empty[TopLevel]
      skipSeparators()
      while at(Use) do
        parseUse() match
          case Left(error) => return Left(error)
          case Right(useDecl) => uses += useDecl
        skipSeparators()
      while !at(Eof) do
        parseTopLevel() match
          case Left(error) => return Left(error)
          case Right(item) => items += item
        skipSeparators()
      Right(Module(moduleName, uses.toList, items.toList, Span(start, current.span.end)))

    private def parseUse(): Either[VeriqenError, UseDecl] =
      val start = expect(Use)
      expectIdent("module name").map(name => UseDecl(name.lexeme, Span(start.span.start, name.span.end)))

    private def parseTopLevel(): Either[VeriqenError, TopLevel] =
      current.kind match
        case Enum => parseEnum()
        case Fn => parseDef()
        case Def =>
          Left(
            VeriqenError(
              SyntaxPolicy.LegacyFunctionKeywordDiagnosticCode,
              ErrorCategory.Parse,
              SyntaxPolicy.LegacyFunctionKeywordDiagnosticMessage,
              Some(current.span)
            )
          )
        case Val => parseTopVal()
        case _ =>
          Left(unexpected("top-level definition"))

    private def parseEnum(): Either[VeriqenError, EnumDef] =
      val start = expect(Enum)
      for
        name <- expectIdent("enum name")
        typeParams <- parseOptionalTypeParams()
        _ <- expectEither(LBrace, "enum body")
        _ = skipSeparators()
        cases <- parseRepeatedUntil("enum case", RBrace)(parseEnumCase)
        end <- expectEither(RBrace, "enum body end")
      yield EnumDef(name.lexeme, typeParams, cases, Span(start.span.start, end.span.end))

    private def parseEnumCase(): Either[VeriqenError, EnumCase] =
      val start = expect(Case)
      for
        name <- expectIdent("case name")
        fields <- if at(LParen) then parseCaseFields() else Right(Nil)
      yield EnumCase(name.lexeme, fields, Span(start.span.start, fields.lastOption.map(_.span.end).getOrElse(name.span.end)))

    private def parseCaseFields(): Either[VeriqenError, List[Field]] =
      expectEither(LParen, "case fields").flatMap { _ =>
        if at(RParen) then
          expectEither(RParen, "case fields end").map(_ => Nil)
        else
          for
            head <- parseCaseField()
            tail <- parseCommaSeparated(parseCaseField)
            _ <- expectEither(RParen, "case fields end")
          yield head :: tail
      }

    private def parseCaseField(): Either[VeriqenError, Field] =
      for
        name <- expectIdent("field name")
        _ <- expectEither(Colon, "field type separator")
        tpe <- parseTypeRef()
      yield Field(name.lexeme, tpe, Span(name.span.start, tpe.span.end))

    private def parseDef(): Either[VeriqenError, DefDef] =
      val start = expect(Fn)
      for
        name <- expectIdent("definition name")
        typeParams <- parseOptionalTypeParams()
        _ <- expectEither(LParen, "parameter list")
        params <- parseParams()
        _ <- expectEither(Colon, "return type separator")
        returnType <- parseTypeRef()
        effects <- parseOptionalEffects()
        _ = skipSeparators()
        body <- parseDefBody()
      yield DefDef(
        name.lexeme,
        typeParams,
        params,
        returnType,
        effects,
        body,
        Span(start.span.start, body.span.end)
      )

    private def parseDefBody(): Either[VeriqenError, Expr] =
      if at(LBrace) then parseBlock()
      else
        for
          _ <- expectEither(Equals, "definition body")
          _ = skipSeparators()
          body <- parseExpr()
        yield body

    private def parseParams(): Either[VeriqenError, List[Param]] =
      if at(RParen) then
        expectEither(RParen, "parameter list end").map(_ => Nil)
      else
        for
          head <- parseParam()
          tail <- parseCommaSeparated(parseParam)
          _ <- expectEither(RParen, "parameter list end")
        yield head :: tail

    private def parseParam(): Either[VeriqenError, Param] =
      for
        name <- expectIdent("parameter name")
        _ <- expectEither(Colon, "parameter type separator")
        tpe <- parseTypeRef()
      yield Param(name.lexeme, tpe, Span(name.span.start, tpe.span.end))

    private def parseTopVal(): Either[VeriqenError, TopValDef] =
      val start = expect(Val)
      for
        name <- expectIdent("top-level value name")
        _ <- expectEither(Colon, "top-level value type separator")
        tpe <- parseTypeRef()
        _ <- expectEither(Equals, "top-level value body")
        _ = skipSeparators()
        expr <- parseExpr()
      yield TopValDef(name.lexeme, tpe, expr, Span(start.span.start, expr.span.end))

    private def parseOptionalTypeParams(): Either[VeriqenError, List[String]] =
      if !at(LBracket) then Right(Nil)
      else
        expectEither(LBracket, "type parameter list").flatMap { _ =>
          if at(RBracket) then expectEither(RBracket, "type parameter list end").map(_ => Nil)
          else
            for
              head <- expectIdent("type parameter")
              tail <- parseCommaSeparated(() => expectIdent("type parameter"))
              _ <- expectEither(RBracket, "type parameter list end")
            yield (head :: tail).map(_.lexeme)
        }

    private def parseOptionalEffects(): Either[VeriqenError, List[String]] =
      if !at(Effects) then Right(Nil)
      else
        expect(Effects)
        expectEither(LBracket, "effect list").flatMap { _ =>
          if at(RBracket) then expectEither(RBracket, "effect list end").map(_ => Nil)
          else
            for
              head <- expectIdent("effect name")
              tail <- parseCommaSeparated(() => expectIdent("effect name"))
              _ <- expectEither(RBracket, "effect list end")
            yield (head :: tail).map(_.lexeme)
        }

    private def parseTypeRef(): Either[VeriqenError, TypeRef] =
      for
        name <- expectIdent("type name")
        args <- if at(LBracket) then parseTypeArgs() else Right(Nil)
      yield TypeRef(name.lexeme, args, Span(name.span.start, args.lastOption.map(_.span.end).getOrElse(name.span.end)))

    private def parseTypeArgs(): Either[VeriqenError, List[TypeRef]] =
      expectEither(LBracket, "type arguments").flatMap { _ =>
        for
          head <- parseTypeRef()
          tail <- parseCommaSeparated(parseTypeRef)
          _ <- expectEither(RBracket, "type arguments end")
        yield head :: tail
      }

    private def parseExpr(): Either[VeriqenError, Expr] =
      parseMatchExpr()

    private def parseMatchExpr(): Either[VeriqenError, Expr] =
      parseEquality().flatMap { base =>
        if at(Match) then
          val matchTok = expect(Match)
          for
            _ <- expectEither(LBrace, "match cases")
            _ = skipSeparators()
            cases <- parseRepeatedUntil("match case", RBrace)(parseMatchCase)
            end <- expectEither(RBrace, "match cases end")
          yield MatchExpr(base, cases, Span(base.span.start, end.span.end))
        else Right(base)
      }

    private def parseMatchCase(): Either[VeriqenError, MatchCase] =
      val start = expect(Case)
      for
        pattern <- parsePattern()
        _ <- expectEither(Arrow, "match arrow")
        body <- parseExpr()
      yield MatchCase(pattern, body, Span(start.span.start, body.span.end))

    private def parsePattern(): Either[VeriqenError, Pattern] =
      current.kind match
        case Underscore =>
          val tok = expect(Underscore)
          Right(WildcardPattern(tok.span))
        case IntLit =>
          val tok = expect(IntLit)
          Right(IntPattern(tok.lexeme.toInt, tok.span))
        case True =>
          val tok = expect(True)
          Right(BoolPattern(true, tok.span))
        case False =>
          val tok = expect(False)
          Right(BoolPattern(false, tok.span))
        case LParen =>
          val start = expect(LParen)
          expectEither(RParen, "unit pattern").map(end => UnitPattern(Span(start.span.start, end.span.end)))
        case Ident =>
          val ident = expect(Ident)
          if ident.lexeme.headOption.exists(_.isUpper) then
            if at(LParen) then
              for
                args <- parsePatternArgs()
              yield ConstructorPattern(ident.lexeme, args, Span(ident.span.start, args.lastOption.map(_.span.end).getOrElse(ident.span.end)))
            else Right(ConstructorPattern(ident.lexeme, Nil, ident.span))
          else Right(NamePattern(ident.lexeme, ident.span))
        case _ =>
          Left(unexpected("pattern"))

    private def parsePatternArgs(): Either[VeriqenError, List[Pattern]] =
      expectEither(LParen, "pattern arguments").flatMap { _ =>
        if at(RParen) then expectEither(RParen, "pattern arguments end").map(_ => Nil)
        else
          for
            head <- parsePattern()
            tail <- parseCommaSeparated(parsePattern)
            _ <- expectEither(RParen, "pattern arguments end")
          yield head :: tail
      }

    private def parseEquality(): Either[VeriqenError, Expr] =
      parseBinary(parseComparison, Set(DoubleEquals))

    private def parseComparison(): Either[VeriqenError, Expr] =
      parseBinary(parseAddition, Set(Less, LessEqual, Greater, GreaterEqual))

    private def parseAddition(): Either[VeriqenError, Expr] =
      parseBinary(parseMultiplication, Set(Plus, Minus))

    private def parseMultiplication(): Either[VeriqenError, Expr] =
      parseBinary(parsePostfix, Set(Star))

    private def parseBinary(next: () => Either[VeriqenError, Expr], operators: Set[TokenKind]): Either[VeriqenError, Expr] =
      next().flatMap { head =>
        parseBinaryRest(head, next, operators)
      }

    private def parseBinaryRest(
        left: Expr,
        next: () => Either[VeriqenError, Expr],
        operators: Set[TokenKind]
    ): Either[VeriqenError, Expr] =
      if operators.contains(current.kind) then
        val op = advanceToken()
        next().flatMap { right =>
          parseBinaryRest(
            BinaryExpr(op.lexeme, left, right, Span(left.span.start, right.span.end)),
            next,
            operators
          )
        }
      else Right(left)

    private def parsePostfix(): Either[VeriqenError, Expr] =
      parsePrimary().flatMap(parseCallSuffix)

    private def parseCallSuffix(base: Expr): Either[VeriqenError, Expr] =
      if at(LParen) then
        parseArgs().flatMap { args =>
          val call = CallExpr(base, args, Span(base.span.start, args.lastOption.map(_.span.end).getOrElse(base.span.end)))
          parseCallSuffix(call)
        }
      else Right(base)

    private def parseArgs(): Either[VeriqenError, List[Expr]] =
      expectEither(LParen, "argument list").flatMap { _ =>
        if at(RParen) then expectEither(RParen, "argument list end").map(_ => Nil)
        else
          for
            head <- parseExpr()
            tail <- parseCommaSeparated(parseExpr)
            _ <- expectEither(RParen, "argument list end")
          yield head :: tail
      }

    private def parsePrimary(): Either[VeriqenError, Expr] =
      current.kind match
        case If =>
          parseIfExpr()
        case Fn =>
          parseFnExpr()
        case IntLit =>
          val tok = expect(IntLit)
          Right(IntExpr(tok.lexeme.toInt, tok.span))
        case StringLit =>
          val tok = expect(StringLit)
          Right(StringExpr(tok.lexeme, tok.span))
        case True =>
          val tok = expect(True)
          Right(BoolExpr(true, tok.span))
        case False =>
          val tok = expect(False)
          Right(BoolExpr(false, tok.span))
        case Ident =>
          val tok = expect(Ident)
          Right(NameExpr(tok.lexeme, tok.span))
        case LParen =>
          val start = expect(LParen)
          if at(RParen) then
            val end = expect(RParen)
            Right(UnitExpr(Span(start.span.start, end.span.end)))
          else
            for
              expr <- parseExpr()
              _ <- expectEither(RParen, "closing parenthesis")
            yield expr
        case LBrace =>
          parseBlock()
        case _ =>
          Left(unexpected("expression"))

    private def parseIfExpr(): Either[VeriqenError, Expr] =
      val start = expect(If)
      for
        condition <- parseExpr()
        _ = skipSeparators()
        thenBranch <- parseRequiredBlock("then branch")
        _ = skipSeparators()
        _ <- expectEither(Else, "else branch")
        _ = skipSeparators()
        elseBranch <- parseElseBranch()
      yield IfExpr(condition, thenBranch, elseBranch, Span(start.span.start, elseBranch.span.end))

    private def parseFnExpr(): Either[VeriqenError, Expr] =
      val start = expect(Fn)
      for
        _ <- expectEither(LParen, "parameter list")
        params <- parseParams()
        _ <- expectEither(Colon, "return type separator")
        returnType <- parseTypeRef()
        effects <- parseOptionalEffects()
        _ = skipSeparators()
        body <- parseBlock()
      yield FnExpr(params, returnType, effects, body, Span(start.span.start, body.span.end))

    private def parseElseBranch(): Either[VeriqenError, Expr] =
      if at(If) then parseIfExpr()
      else parseRequiredBlock("else branch")

    private def parseRequiredBlock(label: String): Either[VeriqenError, Expr] =
      if at(LBrace) then parseBlock()
      else Left(unexpected(label))

    private def parseBlock(): Either[VeriqenError, Expr] =
      val start = expect(LBrace)
      skipSeparators()
      val statements = scala.collection.mutable.ListBuffer.empty[ValStmt]
      while at(Val) do
        parseValStmt() match
          case Left(error) => return Left(error)
          case Right(stmt) => statements += stmt
        requireSeparator("block value binding") match
          case Left(error) => return Left(error)
          case Right(_) => ()
        skipSeparators()
      for
        result <- parseExpr()
        _ = skipSeparators()
        end <- expectEither(RBrace, "block end")
      yield BlockExpr(statements.toList, result, Span(start.span.start, end.span.end))

    private def parseValStmt(): Either[VeriqenError, ValStmt] =
      val start = expect(Val)
      for
        name <- expectIdent("local value name")
        _ <- expectEither(Equals, "local value body")
        _ = skipSeparators()
        expr <- parseExpr()
      yield ValStmt(name.lexeme, expr, Span(start.span.start, expr.span.end))

    private def parseRepeatedUntil[A](label: String, end: TokenKind)(parser: () => Either[VeriqenError, A]): Either[VeriqenError, List[A]] =
      val values = scala.collection.mutable.ListBuffer.empty[A]
      while !at(end) && !at(Eof) do
        parser() match
          case Left(error) => return Left(error)
          case Right(value) => values += value
        skipSeparators()
      Right(values.toList)

    private def parseCommaSeparated[A](parser: () => Either[VeriqenError, A]): Either[VeriqenError, List[A]] =
      val values = scala.collection.mutable.ListBuffer.empty[A]
      while at(Comma) do
        expect(Comma)
        parser() match
          case Left(error) => return Left(error)
          case Right(value) => values += value
      Right(values.toList)

    private def requireSeparator(context: String): Either[VeriqenError, Unit] =
      current.kind match
        case Newline | Semicolon =>
          skipSeparators()
          Right(())
        case RBrace =>
          Right(())
        case _ =>
          Left(unexpected(s"separator after $context"))

    private def skipSeparators(): Unit =
      while at(Newline) || at(Semicolon) do
        advanceToken()

    private def expect(kind: TokenKind): Token =
      val token = current
      if token.kind == kind then
        index += 1
        token
      else throw new IllegalStateException(s"Internal parser misuse: expected $kind, found ${token.kind}")

    private def expectEither(kind: TokenKind, label: String): Either[VeriqenError, Token] =
      if at(kind) then Right(advanceToken())
      else Left(unexpected(label))

    private def expectIdent(label: String): Either[VeriqenError, Token] =
      if at(Ident) then Right(advanceToken()) else Left(unexpected(label))

    private def advanceToken(): Token =
      val token = current
      index += 1
      token

    private def at(kind: TokenKind): Boolean =
      current.kind == kind

    private def current: Token = tokens(index)

    private def unexpected(expected: String): VeriqenError =
      VeriqenError(
        "parse.unexpected-token",
        ErrorCategory.Parse,
        s"Expected $expected but found '${current.lexeme}'",
        Some(current.span)
      )
