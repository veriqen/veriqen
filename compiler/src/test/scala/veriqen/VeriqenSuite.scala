package veriqen

import java.nio.file.Files
import java.nio.file.Path
import scala.jdk.CollectionConverters.*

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
    assert(json.contains("\"workspace_state\""))
  }

  test("migrate status summarizes pending workspace obligations") {
    val workspace = createWorkspace()
    val result =
      Main.dispatch(List("migrate", "status", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-status\""))
    assert(json.contains("\"automatic_actions_pending\":1"))
    assert(json.contains("\"review_sites_pending\":1"))
    assert(json.contains("\"ready_for_strict_validation\":false"))
    assert(json.contains("\"status\":\"pending-manual\""))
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
    assert(json.contains("\"field\":\"migration_policy\""))
    assert(json.contains("\"status\":\"unknown\""))
  }

  test("migrate apply returns migration report from a generated plan") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    val result = Main.dispatch(
      List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"status\":\"partial\""))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("review::workspace::migration-policy"))
    val manifest = workspace.resolve(WorkspaceManifest.FileName)
    assert(Files.exists(manifest))
    val manifestJson = Files.readString(manifest)
    assert(manifestJson.contains(s""""toolchain_version":"$currentVersion""""))
  }

  test("migrate apply is a no-op when automatic actions were already applied") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)

    val result = Main.dispatch(
      List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"status\":\"noop\""))
    assert(json.contains("\"applied_actions\":[]"))
    assert(json.contains("migration.noop"))
  }

  test("migrate validate returns validation report from a generated plan") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)
    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"typecheck_passed\":true"))
    assert(json.contains("\"package_graph_passed\":false"))
    assert(json.contains("\"status\":\"partial\""))
    assert(json.contains("action::workspace::set-mixed-version-policy"))
  }

  test("migrate validate strict fails remaining review sites") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)
    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json", "--strict")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("review-sites-remaining"))
    assert(json.contains("manual-actions-remaining"))
  }

  test("migrate validate strict succeeds after manifest review fields are filled") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)

    val manifestResult =
      for
        manifest <- WorkspaceManifest.loadForTarget(workspace)
        written <- WorkspaceManifest.write(
          manifest.copy(
            migrationPolicy = Some("strict"),
            mixedVersionPolicy = Some("forbid")
          )
        )
      yield written

    assert(manifestResult.isRight)

    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json", "--strict")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"status\":\"validated\""))
    assert(json.contains("\"package_graph_passed\":true"))
    assert(json.contains("\"review_sites_remaining\":[]"))
    assert(json.contains("\"skipped_actions\":[]"))
  }

  test("inspect workspace exposes manifest state") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)

    val result = Main.dispatch(List("inspect", "workspace", workspace.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"stage\":\"workspace\""))
    assert(json.contains(s""""manifest_path":"${workspace.resolve(WorkspaceManifest.FileName)}""""))
    assert(json.contains(s""""toolchain_version":"$currentVersion""""))
  }

  test("migrate explain with target shows pending manifest resolution") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)

    val result = Main.dispatch(
      List(
        "migrate",
        "explain",
        "workspace::migration-policy",
        "--from",
        previousVersion,
        "--to",
        currentVersion,
        "--format",
        "json",
        "--target",
        workspace.toString
      )
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"field\":\"migration_policy\""))
    assert(json.contains("\"status\":\"pending\""))
    assert(json.contains(s""""manifest_path":"${workspace.resolve(WorkspaceManifest.FileName)}""""))
  }

  test("migrate status reflects resolved manifest obligations") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)
    val manifestResult =
      for
        manifest <- WorkspaceManifest.loadForTarget(workspace)
        written <- WorkspaceManifest.write(
          manifest.copy(
            migrationPolicy = Some("strict"),
            mixedVersionPolicy = Some("forbid")
          )
        )
      yield written
    assert(manifestResult.isRight)

    val result =
      Main.dispatch(List("migrate", "status", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"automatic_actions_pending\":0"))
    assert(json.contains("\"manual_actions_pending\":0"))
    assert(json.contains("\"review_sites_pending\":0"))
    assert(json.contains("\"ready_for_strict_validation\":true"))
    assert(json.contains("\"status\":\"resolved\""))
  }

  test("migrate validate rejects plan mismatch after unexpected manifest drift") {
    val workspace = createWorkspace()
    val planFile = writePlanFile(workspace)
    val manifestResult =
      WorkspaceManifest.write(
        WorkspaceManifest.State(
          workspace,
          toolchainVersion = Some("9.9.9-dev"),
          migrationPolicy = None,
          mixedVersionPolicy = None
        )
      )
    assert(manifestResult.isRight)

    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.plan-mismatch"))
    assert(error.contains("toolchain_version"))
  }

  private def writePlanFile(target: Path): Path =
    val planResult =
      Main.dispatch(
        List("migrate", "plan", target.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json")
      )
    assert(planResult.isRight)
    val path = Files.createTempFile("veriqen-plan-", ".json")
    Files.writeString(path, planResult.toOption.get.render)
    path.toFile.deleteOnExit()
    path

  private def createWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-workspace-")
    workspace.toFile.deleteOnExit()
    val source = ok("pure_identity")
    Files.writeString(workspace.resolve(source.getFileName), Files.readString(source))
    workspace
