package veriqen

sealed trait Json:
  def render: String

object Json:
  case object JNull extends Json:
    def render: String = "null"

  final case class JBool(value: Boolean) extends Json:
    def render: String = if value then "true" else "false"

  final case class JNum(value: Long) extends Json:
    def render: String = value.toString

  final case class JStr(value: String) extends Json:
    def render: String = "\"" + escape(value) + "\""

  final case class JArr(values: List[Json]) extends Json:
    def render: String = values.map(_.render).mkString("[", ",", "]")

  final case class JObj(fields: List[(String, Json)]) extends Json:
    def render: String =
      fields
        .map { case (key, value) => JStr(key).render + ":" + value.render }
        .mkString("{", ",", "}")

  def obj(fields: (String, Json)*): Json = JObj(fields.toList)
  def arr(values: Json*): Json = JArr(values.toList)
  def str(value: String): Json = JStr(value)
  def num(value: Int): Json = JNum(value.toLong)
  def num(value: Long): Json = JNum(value)
  def bool(value: Boolean): Json = JBool(value)
  def nul: Json = JNull

  private def escape(value: String): String =
    value.flatMap {
      case '"'  => "\\\""
      case '\\' => "\\\\"
      case '\n' => "\\n"
      case '\r' => "\\r"
      case '\t' => "\\t"
      case c if c.isControl => f"\\u${c.toInt}%04x"
      case c => c.toString
    }
