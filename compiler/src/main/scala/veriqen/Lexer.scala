package veriqen

sealed trait TokenKind

object TokenKind:
  case object If extends TokenKind
  case object Else extends TokenKind
  case object Fn extends TokenKind
  case object Def extends TokenKind
  case object Use extends TokenKind
  case object Enum extends TokenKind
  case object Case extends TokenKind
  case object Val extends TokenKind
  case object Match extends TokenKind
  case object Effects extends TokenKind
  case object True extends TokenKind
  case object False extends TokenKind
  case object Ident extends TokenKind
  case object IntLit extends TokenKind
  case object StringLit extends TokenKind
  case object Underscore extends TokenKind
  case object LParen extends TokenKind
  case object RParen extends TokenKind
  case object LBrace extends TokenKind
  case object RBrace extends TokenKind
  case object LBracket extends TokenKind
  case object RBracket extends TokenKind
  case object Colon extends TokenKind
  case object Comma extends TokenKind
  case object Equals extends TokenKind
  case object Arrow extends TokenKind
  case object Plus extends TokenKind
  case object Minus extends TokenKind
  case object Star extends TokenKind
  case object Less extends TokenKind
  case object LessEqual extends TokenKind
  case object Greater extends TokenKind
  case object GreaterEqual extends TokenKind
  case object DoubleEquals extends TokenKind
  case object Semicolon extends TokenKind
  case object Newline extends TokenKind
  case object Eof extends TokenKind

final case class Token(kind: TokenKind, lexeme: String, span: Span)

object Lexer:
  def lex(source: String): Either[VeriqenError, List[Token]] =
    val state = State(source)
    state.lex()

  private final case class State(source: String):
    private var offset = 0
    private var line = 1
    private var column = 1
    private val length = source.length

    def lex(): Either[VeriqenError, List[Token]] =
      val tokens = scala.collection.mutable.ListBuffer.empty[Token]
      while offset < length do
        current match
          case c if c == ' ' || c == '\t' || c == '\r' =>
            advance()
          case '\n' =>
            val start = pos
            advance()
            tokens += Token(TokenKind.Newline, "\\n", Span(start, pos))
          case ';' =>
            tokens += single(TokenKind.Semicolon)
          case '(' =>
            tokens += single(TokenKind.LParen)
          case ')' =>
            tokens += single(TokenKind.RParen)
          case '{' =>
            tokens += single(TokenKind.LBrace)
          case '}' =>
            tokens += single(TokenKind.RBrace)
          case '[' =>
            tokens += single(TokenKind.LBracket)
          case ']' =>
            tokens += single(TokenKind.RBracket)
          case ':' =>
            tokens += single(TokenKind.Colon)
          case ',' =>
            tokens += single(TokenKind.Comma)
          case '_' =>
            tokens += single(TokenKind.Underscore)
          case '+' =>
            tokens += single(TokenKind.Plus)
          case '*' =>
            tokens += single(TokenKind.Star)
          case '<' =>
            val start = pos
            advance()
            if peek('=') then
              advance()
              tokens += Token(TokenKind.LessEqual, "<=", Span(start, pos))
            else
              tokens += Token(TokenKind.Less, "<", Span(start, pos))
          case '>' =>
            val start = pos
            advance()
            if peek('=') then
              advance()
              tokens += Token(TokenKind.GreaterEqual, ">=", Span(start, pos))
            else
              tokens += Token(TokenKind.Greater, ">", Span(start, pos))
          case '-' =>
            tokens += single(TokenKind.Minus)
          case '=' =>
            val start = pos
            advance()
            if peek('=') then
              advance()
              tokens += Token(TokenKind.DoubleEquals, "==", Span(start, pos))
            else if peek('>') then
              advance()
              tokens += Token(TokenKind.Arrow, "=>", Span(start, pos))
            else
              tokens += Token(TokenKind.Equals, "=", Span(start, pos))
          case '/' if peekNext('/') =>
            skipComment()
          case c if c.isDigit =>
            tokens += lexNumber()
          case '"' =>
            lexString() match
              case Left(error) => return Left(error)
              case Right(token) => tokens += token
          case c if isIdentStart(c) =>
            tokens += lexIdentifier()
          case other =>
            return Left(
              VeriqenError(
                "parse.unexpected-character",
                ErrorCategory.Parse,
                s"Unexpected character '$other'",
                Some(Span(pos, pos))
              )
            )
      tokens += Token(TokenKind.Eof, "<eof>", Span(pos, pos))
      Right(tokens.toList)

    private def current: Char = source.charAt(offset)
    private def pos: Position = Position(offset, line, column)

    private def advance(): Unit =
      if current == '\n' then
        offset += 1
        line += 1
        column = 1
      else
        offset += 1
        column += 1

    private def peek(expected: Char): Boolean =
      offset < length && source.charAt(offset) == expected

    private def peekNext(expected: Char): Boolean =
      offset + 1 < length && source.charAt(offset + 1) == expected

    private def single(kind: TokenKind): Token =
      val start = pos
      val ch = current.toString
      advance()
      Token(kind, ch, Span(start, pos))

    private def skipComment(): Unit =
      while offset < length && current != '\n' do advance()

    private def lexNumber(): Token =
      val start = pos
      val builder = new StringBuilder
      while offset < length && current.isDigit do
        builder.append(current)
        advance()
      Token(TokenKind.IntLit, builder.result(), Span(start, pos))

    private def lexString(): Either[VeriqenError, Token] =
      val start = pos
      val builder = new StringBuilder
      advance()
      while offset < length && current != '"' do
        current match
          case '\n' =>
            return Left(
              VeriqenError(
                "parse.unterminated-string",
                ErrorCategory.Parse,
                "String literals must be terminated on the same line",
                Some(Span(start, pos))
              )
            )
          case '\\' =>
            advance()
            if offset >= length then
              return Left(
                VeriqenError(
                  "parse.unterminated-string",
                  ErrorCategory.Parse,
                  "String literal ended while reading an escape sequence",
                  Some(Span(start, pos))
                )
              )
            current match
              case '"' =>
                builder.append('"')
                advance()
              case '\\' =>
                builder.append('\\')
                advance()
              case 'n' =>
                builder.append('\n')
                advance()
              case 't' =>
                builder.append('\t')
                advance()
              case other =>
                return Left(
                  VeriqenError(
                    "parse.invalid-string-escape",
                    ErrorCategory.Parse,
                    s"Unsupported string escape '\\$other'",
                    Some(Span(start, pos))
                  )
                )
          case ch =>
            builder.append(ch)
            advance()
      if offset >= length then
        Left(
          VeriqenError(
            "parse.unterminated-string",
            ErrorCategory.Parse,
            "String literal reached end of file before closing quote",
            Some(Span(start, pos))
          )
        )
      else
        advance()
        Right(Token(TokenKind.StringLit, builder.result(), Span(start, pos)))

    private def lexIdentifier(): Token =
      val start = pos
      val builder = new StringBuilder
      while offset < length && isIdentPart(current) do
        builder.append(current)
        advance()
      val text = builder.result()
      val kind = text match
        case "if" => TokenKind.If
        case "else" => TokenKind.Else
        case "fn" => TokenKind.Fn
        case "def" => TokenKind.Def
        case "use" => TokenKind.Use
        case "enum" => TokenKind.Enum
        case "case" => TokenKind.Case
        case "val" => TokenKind.Val
        case "match" => TokenKind.Match
        case "effects" => TokenKind.Effects
        case "true" => TokenKind.True
        case "false" => TokenKind.False
        case _ => TokenKind.Ident
      Token(kind, text, Span(start, pos))

    private def isIdentStart(c: Char): Boolean =
      c.isLetter || c == '$'

    private def isIdentPart(c: Char): Boolean =
      c.isLetterOrDigit || c == '_' || c == '$'
