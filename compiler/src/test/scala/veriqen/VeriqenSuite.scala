package veriqen

import java.nio.file.Path

class VeriqenSuite extends munit.FunSuite:
  private val repoRoot = Path.of(sys.props("user.dir"))
  private def ok(name: String): Path = repoRoot.resolve(s"tests/programs/ok/$name.veri")
  private def err(name: String): Path = repoRoot.resolve(s"tests/programs/error/$name.veri")

  test("pure program runs end-to-end") {
    val result = Main.dispatch(List("run", ok("pure_identity").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"pure_identity","result":"42","output":[]}""")
  }

  test("match over ADT works") {
    val result = Main.dispatch(List("run", ok("option_match").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"option_match","result":"42","output":[]}""")
  }

  test("effectful program records output") {
    val result = Main.dispatch(List("run", ok("io_main").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"io_main","result":"42","output":["42"]}""")
  }

  test("inspect entities exposes stable ids") {
    val result = Main.dispatch(List("inspect", ok("option_match").toString, "--stage", "entities", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("stage"))
    assert(json.contains("def::option_match::main"))
    assert(json.contains("ctor::option_match::Option::Some"))
  }

  test("inspect effects shows declared and inferred sets") {
    val result = Main.dispatch(List("inspect", ok("io_main").toString, "--stage", "effects", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("declared"))
    assert(json.contains("Io"))
  }

  test("type errors are machine-readable") {
    val result = Main.dispatch(List("check", err("bad_type").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unification-failed"))
    assert(error.contains("\"category\":\"type\""))
  }

  test("undeclared effects are rejected") {
    val result = Main.dispatch(List("check", err("bad_effect").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("effect.undeclared-effect"))
    assert(error.contains("\"category\":\"effect\""))
  }
