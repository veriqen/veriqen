package veriqen

import java.nio.file.Files
import java.nio.file.Path

class VeriqenSuite extends munit.FunSuite:
  private val repoRoot = Path.of(sys.props("user.dir"))
  private val currentVersion = MigrationCli.CurrentToolchainVersion
  private val previousVersion = ReleaseRegistry.BootstrapSeedVersion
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

  test("compat diff returns seeded semantic delta for bootstrap release metadata") {
    val result = Main.dispatch(List("compat", "diff", "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"semantic-delta\""))
    assert(json.contains("\"schema_version\":\"1\""))
    assert(json.contains("workspace::toolchain-version-pin"))
    assert(json.contains("\"auto_migratable\":1"))
    assert(json.contains("\"review_migratable\":1"))
    assert(json.contains("\"blocked\":1"))
  }

  test("migrate plan returns seeded actions and review sites for bootstrap release metadata") {
    val result = Main.dispatch(
      List("migrate", "plan", repoRoot.resolve("examples").toString, "--from", previousVersion, "--to", currentVersion, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-plan\""))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("review::workspace::migration-policy"))
    assert(json.contains("\"requires_typecheck\":true"))
    assert(json.contains("\"blocked_actions\":1"))
  }

  test("migration commands reject unsupported release pairs") {
    val result = Main.dispatch(List("compat", "diff", "--from", "0.0.0", "--to", currentVersion, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.unsupported-release-pair"))
    assert(error.contains("\"category\":\"migration\""))
  }

  test("compat diff returns empty delta for identical current release") {
    val result = Main.dispatch(List("compat", "diff", "--from", currentVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"changes\":[]"))
    assert(json.contains("\"blocked\":0"))
  }

  test("migrate explain returns entity compatibility details") {
    val result = Main.dispatch(
      List("migrate", "explain", "workspace::migration-policy", "--from", previousVersion, "--to", currentVersion, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity-compatibility\""))
    assert(json.contains("\"compatibility\":\"review-migratable\""))
    assert(json.contains("\"requires_manual_review\":true"))
  }

  test("migrate apply returns migration report from a generated plan") {
    val planFile = writePlanFile()
    val result = Main.dispatch(
      List("migrate", "apply", repoRoot.resolve("examples").toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"status\":\"partial\""))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("review::workspace::migration-policy"))
  }

  test("migrate validate returns validation report from a generated plan") {
    val planFile = writePlanFile()
    val result = Main.dispatch(
      List("migrate", "validate", repoRoot.resolve("examples").toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"typecheck_passed\":true"))
    assert(json.contains("\"package_graph_passed\":false"))
    assert(json.contains("\"status\":\"partial\""))
  }

  test("migrate validate strict fails remaining review sites") {
    val planFile = writePlanFile()
    val result = Main.dispatch(
      List("migrate", "validate", repoRoot.resolve("examples").toString, "--plan", planFile.toString, "--format", "json", "--strict")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("review-sites-remaining"))
  }

  private def writePlanFile(): Path =
    val planResult =
      Main.dispatch(
        List("migrate", "plan", repoRoot.resolve("examples").toString, "--from", previousVersion, "--to", currentVersion, "--format", "json")
      )
    assert(planResult.isRight)
    val path = Files.createTempFile("veriqen-plan-", ".json")
    Files.writeString(path, planResult.toOption.get.render)
    path.toFile.deleteOnExit()
    path
