package veriqen

object JsonParser:
  def parse(source: String): Either[VeriqenError, Json] =
    Parser(source).parse()

  private final case class Parser(source: String):
    private var index = 0

    def parse(): Either[VeriqenError, Json] =
      for
        value <- parseValue()
        _ <- consumeWhitespace()
        _ <-
          if index == source.length then Right(())
          else Left(error("json.trailing-content", "Unexpected trailing content"))
      yield value

    private def parseValue(): Either[VeriqenError, Json] =
      for
        _ <- consumeWhitespace()
        value <-
          currentChar match
            case Some('{') => parseObject()
            case Some('[') => parseArray()
            case Some('"') => parseString().map(Json.str)
            case Some('t') => parseLiteral("true", Json.bool(true))
            case Some('f') => parseLiteral("false", Json.bool(false))
            case Some('n') => parseLiteral("null", Json.nul)
            case Some(c) if c == '-' || c.isDigit => parseNumber().map(Json.num)
            case Some(c) => Left(error("json.unexpected-char", s"Unexpected character '$c'"))
            case None => Left(error("json.unexpected-eof", "Unexpected end of JSON input"))
      yield value

    private def parseObject(): Either[VeriqenError, Json] =
      for
        _ <- expect('{')
        _ <- consumeWhitespace()
        fields <-
          if currentChar.contains('}') then
            advance()
            Right(Nil)
          else
            parseObjectFields(Nil)
      yield Json.obj(fields*)

    private def parseObjectFields(acc: List[(String, Json)]): Either[VeriqenError, List[(String, Json)]] =
      for
        key <- parseString()
        _ <- consumeWhitespace()
        _ <- expect(':')
        value <- parseValue()
        _ <- consumeWhitespace()
        result <-
          currentChar match
            case Some(',') =>
              advance()
              consumeWhitespace().flatMap(_ => parseObjectFields(acc :+ (key -> value)))
            case Some('}') =>
              advance()
              Right(acc :+ (key -> value))
            case Some(c) =>
              Left(error("json.object-separator", s"Expected ',' or '}', found '$c'"))
            case None =>
              Left(error("json.unexpected-eof", "Unexpected end of JSON object"))
      yield result

    private def parseArray(): Either[VeriqenError, Json] =
      for
        _ <- expect('[')
        _ <- consumeWhitespace()
        values <-
          if currentChar.contains(']') then
            advance()
            Right(Nil)
          else
            parseArrayValues(Nil)
      yield Json.arr(values*)

    private def parseArrayValues(acc: List[Json]): Either[VeriqenError, List[Json]] =
      for
        value <- parseValue()
        _ <- consumeWhitespace()
        result <-
          currentChar match
            case Some(',') =>
              advance()
              consumeWhitespace().flatMap(_ => parseArrayValues(acc :+ value))
            case Some(']') =>
              advance()
              Right(acc :+ value)
            case Some(c) =>
              Left(error("json.array-separator", s"Expected ',' or ']', found '$c'"))
            case None =>
              Left(error("json.unexpected-eof", "Unexpected end of JSON array"))
      yield result

    private def parseString(): Either[VeriqenError, String] =
      expect('"').flatMap { _ =>
        val builder = new StringBuilder

        def loop(): Either[VeriqenError, String] =
          currentChar match
            case None =>
              Left(error("json.unexpected-eof", "Unexpected end of JSON string"))
            case Some('"') =>
              advance()
              Right(builder.toString)
            case Some('\\') =>
              advance()
              parseEscape().flatMap { escaped =>
                builder.append(escaped)
                loop()
              }
            case Some(c) if c.isControl =>
              Left(error("json.control-char", "Control character is not allowed in JSON string"))
            case Some(c) =>
              advance()
              builder.append(c)
              loop()

        loop()
      }

    private def parseEscape(): Either[VeriqenError, Char] =
      currentChar match
        case Some('"') =>
          advance()
          Right('"')
        case Some('\\') =>
          advance()
          Right('\\')
        case Some('/') =>
          advance()
          Right('/')
        case Some('b') =>
          advance()
          Right('\b')
        case Some('f') =>
          advance()
          Right('\f')
        case Some('n') =>
          advance()
          Right('\n')
        case Some('r') =>
          advance()
          Right('\r')
        case Some('t') =>
          advance()
          Right('\t')
        case Some('u') =>
          advance()
          parseUnicodeEscape()
        case Some(c) =>
          Left(error("json.bad-escape", s"Unsupported escape '\\$c'"))
        case None =>
          Left(error("json.unexpected-eof", "Unexpected end of escape sequence"))

    private def parseUnicodeEscape(): Either[VeriqenError, Char] =
      val start = index
      val end = start + 4
      if end <= source.length then
        val digits = source.substring(start, end)
        if digits.forall(isHexDigit) then
          index = end
          Right(Integer.parseInt(digits, 16).toChar)
        else
          Left(error("json.bad-unicode-escape", s"Invalid unicode escape '\\u$digits'"))
      else
        Left(error("json.unexpected-eof", "Unexpected end of unicode escape"))

    private def parseLiteral(expected: String, result: Json): Either[VeriqenError, Json] =
      if source.startsWith(expected, index) then
        index += expected.length
        Right(result)
      else
        Left(error("json.bad-literal", s"Expected '$expected'"))

    private def parseNumber(): Either[VeriqenError, Long] =
      val start = index
      if currentChar.contains('-') then advance()
      consumeDigits()
      val raw = source.substring(start, index)
      raw.toLongOption.toRight(error("json.bad-number", s"Invalid JSON number '$raw'"))

    private def consumeDigits(): Unit =
      while currentChar.exists(_.isDigit) do advance()

    private def expect(char: Char): Either[VeriqenError, Unit] =
      currentChar match
        case Some(c) if c == char =>
          advance()
          Right(())
        case Some(c) =>
          Left(error("json.unexpected-char", s"Expected '$char', found '$c'"))
        case None =>
          Left(error("json.unexpected-eof", s"Expected '$char'"))

    private def consumeWhitespace(): Either[VeriqenError, Unit] =
      while currentChar.exists(_.isWhitespace) do advance()
      Right(())

    private def currentChar: Option[Char] =
      if index < source.length then Some(source.charAt(index)) else None

    private def advance(): Unit =
      index += 1

    private def error(code: String, message: String): VeriqenError =
      VeriqenError(code, ErrorCategory.Migration, message, None)

    private def isHexDigit(c: Char): Boolean =
      c.isDigit || ('a' <= c && c <= 'f') || ('A' <= c && c <= 'F')
