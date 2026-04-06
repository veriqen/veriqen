package veriqen

import java.nio.file.Files
import java.nio.file.Path
import scala.jdk.CollectionConverters.*

class VeriqenSuite extends munit.FunSuite:
  private val repoRoot = Path.of(sys.props("user.dir"))
  private val currentVersion = MigrationCli.CurrentToolchainVersion
  private val previousVersion = ReleaseRegistry.BootstrapSeedVersion
  private val legacyVersion = ReleaseRegistry.InitialBootstrapSeedVersion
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

  test("fn-bodied functions run end-to-end") {
    val result = Main.dispatch(List("run", ok("brace_def").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"brace_def","result":"42","output":[]}""")
  }

  test("fn-bodied functions accept effect clauses before body") {
    val result = Main.dispatch(List("run", ok("brace_effect").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"brace_effect","result":"42","output":["42"]}""")
  }

  test("string program runs end-to-end") {
    val result = Main.dispatch(List("run", ok("string_io").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"string_io","result":"hello!","output":["hello"]}""")
  }

  test("first-class fn literals run end-to-end") {
    val result = Main.dispatch(List("run", ok("fn_literal").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"fn_literal","result":"42","output":[]}""")
  }

  test("if expressions run end-to-end") {
    val result = Main.dispatch(List("run", ok("if_expr").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"if_expr","result":"42","output":[]}""")
  }

  test("int comparison operators run end-to-end") {
    val result = Main.dispatch(List("run", ok("int_comparison").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"int_comparison","result":"42","output":[]}""")
  }

  test("closures capture surrounding local values") {
    val result = Main.dispatch(List("run", ok("closure_capture").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"closure_capture","result":"42","output":[]}""")
  }

  test("use imports allow cross-file function calls") {
    val workspace = createImportedWorkspace()
    val result = Main.dispatch(List("run", workspace.resolve("main.veri").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"main","result":"42","output":[]}""")
  }

  test("use imports allow cross-file top-level values") {
    val workspace = createImportedValWorkspace()
    val result = Main.dispatch(List("run", workspace.resolve("main.veri").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"main","result":"42","output":[]}""")
  }

  test("use imports allow cross-file enum construction and match") {
    val workspace = createImportedEnumWorkspace()
    val result = Main.dispatch(List("run", workspace.resolve("main.veri").toString))
    assert(result.isRight)
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"main","result":"42","output":[]}""")
  }

  test("legacy def syntax is rejected") {
    val source = Files.createTempFile("veriqen-legacy-def-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """def main(): Int {
        |  42
        |}
        |""".stripMargin
    )
    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val json = result.swap.toOption.get.toJson.render
    assert(json.contains("parse.legacy-def-keyword"))
    assert(json.contains("\"category\":\"parse\""))
    assert(json.contains("Use `fn` instead of `def`"))
  }

  test("inspect entities exposes stable ids") {
    val result = Main.dispatch(List("inspect", ok("option_match").toString, "--stage", "entities", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("stage"))
    assert(json.contains("def::option_match::main"))
    assert(json.contains("ctor::option_match::Option::Some"))
  }

  test("inspect ast exposes canonical fn nodes") {
    val result = Main.dispatch(List("inspect", ok("pure_identity").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""node":"fn""""))
    assert(!json.contains(""""node":"def""""))
  }

  test("inspect ast exposes string literals") {
    val result = Main.dispatch(List("inspect", ok("string_io").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""node":"string""""))
    assert(json.contains("\"value\":\"hello\""))
  }

  test("inspect ast exposes fn literal nodes") {
    val result = Main.dispatch(List("inspect", ok("fn_literal").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""node":"fn-literal""""))
    assert(json.contains(""""params":[{"name":"value""""))
  }

  test("inspect ast exposes if nodes") {
    val result = Main.dispatch(List("inspect", ok("if_expr").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""node":"if""""))
    assert(json.contains(""""condition":{"node":"bool""""))
    assert(json.contains(""""thenBranch":{"node":"block""""))
    assert(json.contains(""""elseBranch":{"node":"block""""))
    assert(json.contains(""""value":42"""))
    assert(json.contains(""""value":0"""))
  }

  test("inspect ast exposes comparison operators") {
    val result = Main.dispatch(List("inspect", ok("int_comparison").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""op":"<""""))
    assert(json.contains(""""op":"<=""""))
    assert(json.contains(""""op":">""""))
    assert(json.contains(""""op":">=""""))
  }

  test("inspect ast exposes use declarations") {
    val workspace = createImportedWorkspace()
    val result = Main.dispatch(List("inspect", workspace.resolve("main.veri").toString, "--stage", "ast", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains(""""node":"use""""))
    assert(json.contains(""""module":"helper""""))
  }

  test("inspect modules exposes the loaded import graph") {
    val workspace = createImportedEnumWorkspace()
    val result = Main.dispatch(List("inspect", workspace.resolve("main.veri").toString, "--stage", "modules", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"stage\":\"modules\""))
    assert(json.contains(""""root":"main""""))
    assert(json.contains(""""name":"main""""))
    assert(json.contains(""""name":"helper""""))
    assert(json.contains(""""uses":["helper"]"""))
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

  test("if conditions must be Bool") {
    val source = Files.createTempFile("veriqen-bad-if-condition-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """fn main(): Int {
        |  if 1 { 42 } else { 0 }
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unification-failed"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Bool"))
  }

  test("if branches must agree on type") {
    val source = Files.createTempFile("veriqen-bad-if-branches-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """fn main(): Int {
        |  if true { 42 } else { false }
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unification-failed"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Bool"))
    assert(error.contains("Int"))
  }

  test("comparison operators require Int operands") {
    val source = Files.createTempFile("veriqen-bad-comparison-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """fn main(): Bool {
        |  true < false
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unification-failed"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Int"))
    assert(error.contains("Bool"))
  }

  test("undeclared effects are rejected") {
    val result = Main.dispatch(List("check", err("bad_effect").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("effect.undeclared-effect"))
    assert(error.contains("\"category\":\"effect\""))
  }

  test("missing imported module is rejected") {
    val workspace = Files.createTempDirectory("veriqen-missing-import-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use helper
        |
        |fn main(): Int {
        |  answer()
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", workspace.resolve("main.veri").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("module.import-not-found"))
    assert(error.contains("\"category\":\"type\""))
  }

  test("import cycles are rejected before checking") {
    val workspace = createImportCycleWorkspace()
    val result = Main.dispatch(List("check", workspace.resolve("main.veri").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("module.import-cycle"))
    assert(error.contains("\"category\":\"type\""))
  }

  test("conflicting imported term names are rejected across value and definition kinds") {
    val workspace = createAmbiguousImportWorkspace()
    val result = Main.dispatch(List("check", workspace.resolve("main.veri").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.ambiguous-import"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("shared"))
    assert(error.contains("top-level value"))
    assert(error.contains("definition"))
  }

  test("conflicting imported constructor names are rejected statically") {
    val workspace = createAmbiguousConstructorImportWorkspace()
    val result = Main.dispatch(List("check", workspace.resolve("main.veri").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.ambiguous-import"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Shared"))
    assert(error.contains("constructor"))
  }

  test("non-exhaustive bool match is rejected statically") {
    val result = Main.dispatch(List("check", err("non_exhaustive_bool").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.non-exhaustive-match"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Missing cases"))
  }

  test("non-exhaustive enum match is rejected statically") {
    val result = Main.dispatch(List("check", err("non_exhaustive_option").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.non-exhaustive-match"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("None"))
  }

  test("non-exhaustive finite enum-field match reports precise missing cases") {
    val source = Files.createTempFile("veriqen-finite-match-missing-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """enum Option[T] {
        |  case Some(value: T)
        |  case None
        |}
        |
        |fn main(): Int {
        |  Some(true) match {
        |    case Some(true) => 1
        |    case None => 0
        |  }
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.non-exhaustive-match"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Some(false)"))
  }

  test("non-exhaustive int match without catch-all is rejected statically") {
    val result = Main.dispatch(List("check", err("non_exhaustive_int").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.non-exhaustive-match"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("catch-all"))
    assert(error.contains("Int"))
  }

  test("match case after top-level catch-all is rejected statically") {
    val result = Main.dispatch(List("check", err("unreachable_bool_catch_all").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unreachable-match-case"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("already cover this pattern"))
  }

  test("constructor case already covered by earlier irrefutable case is rejected statically") {
    val result = Main.dispatch(List("check", err("unreachable_option_case").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unreachable-match-case"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Some"))
  }

  test("duplicate int literal case is rejected statically") {
    val result = Main.dispatch(List("check", err("unreachable_int_case").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unreachable-match-case"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("pattern '1'"))
  }

  test("finite enum-field coverage can make later constructor cases unreachable") {
    val source = Files.createTempFile("veriqen-finite-match-unreachable-", ".veri")
    source.toFile.deleteOnExit()
    Files.writeString(
      source,
      """enum Option[T] {
        |  case Some(value: T)
        |  case None
        |}
        |
        |fn main(): Int {
        |  Some(true) match {
        |    case Some(true) => 1
        |    case Some(false) => 2
        |    case Some(flag) => 3
        |    case None => 0
        |  }
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(List("check", source.toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.unreachable-match-case"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Some(flag)"))
  }

  test("int match with catch-all remains runnable") {
    val result = Main.dispatch(List("run", ok("int_match_with_catch_all").toString))
    assertEquals(result.toOption.get.render, """{"status":"ok","module":"int_match_with_catch_all","result":"42","output":[]}""")
  }

  test("duplicate top-level parameter names are rejected statically") {
    val result = Main.dispatch(List("check", err("duplicate_params").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.binding-name-conflict"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Parameter"))
  }

  test("constructor names cannot be reused by top-level terms") {
    val result = Main.dispatch(List("check", err("constructor_top_level_conflict").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.duplicate-definition"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("top-level name"))
    assert(error.contains("Some"))
  }

  test("constructor names must stay unique across enums in one module") {
    val result = Main.dispatch(List("check", err("duplicate_constructor_names").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.duplicate-definition"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("constructor"))
    assert(error.contains("Shared"))
  }

  test("block local bindings cannot shadow existing local names") {
    val result = Main.dispatch(List("check", err("shadow_local").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.binding-name-conflict"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Local binding"))
  }

  test("fn literal parameters cannot shadow captured locals") {
    val result = Main.dispatch(List("check", err("shadow_fn_literal_param").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.binding-name-conflict"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Parameter"))
  }

  test("duplicate pattern bindings are rejected statically") {
    val result = Main.dispatch(List("check", err("duplicate_pattern_binding").toString))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("type.binding-name-conflict"))
    assert(error.contains("\"category\":\"type\""))
    assert(error.contains("Pattern binding"))
  }

  test("compat diff returns seeded semantic delta for bootstrap release metadata") {
    val result = Main.dispatch(List("compat", "diff", "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"semantic-delta\""))
    assert(json.contains("\"schema_version\":\"1\""))
    assert(json.contains(SyntaxPolicy.LegacyFunctionKeywordEntityId))
    assert(json.contains("workspace::toolchain-version-pin"))
    assert(json.contains("\"auto_migratable\":2"))
    assert(json.contains("\"review_migratable\":1"))
    assert(json.contains("\"blocked\":1"))
  }

  test("seeded release transition loads from artifact resource") {
    val result = ReleaseArtifactLoader.loadResource(s"/veriqen/releases/$previousVersion--$currentVersion.json")
    assert(result.isRight)
    val transition = result.toOption.get
    assertEquals(transition.fromVersion, previousVersion)
    assertEquals(transition.toVersion, currentVersion)
    assertEquals(transition.performanceBaseline, s"/veriqen/performance/$previousVersion--$currentVersion.json")
    assertEquals(transition.performanceProfile, "strict")
    assertEquals(
      transition.validation.requiredValidationIds,
      List("compile-latency-check", "runtime-envelope-check", "typecheck", "workspace-migration-policy")
    )
    assertEquals(transition.validation.requiredTests, List("test.workspace-typecheck-smoke"))
    assertEquals(transition.validation.requiredBenchmarks, List("benchmark.performance-envelope"))
    assertEquals(
      transition.validation.behaviorRegressions,
      List("behavior.example-pure-identity", "behavior.example-string-io")
    )
    assert(transition.changes.exists(_.entityId == SyntaxPolicy.LegacyFunctionKeywordEntityId))
  }

  test("release artifact index loads multiple resource-defined pairs") {
    val result = ReleaseArtifactLoader.loadIndex("/veriqen/releases/index.json")
    assert(result.isRight)
    val transitions = result.toOption.get
    assertEquals(transitions.contains((legacyVersion, previousVersion)), true)
    assertEquals(transitions.contains((previousVersion, currentVersion)), true)
    assertEquals(transitions.contains((currentVersion, currentVersion)), true)
  }

  test("migrate plan returns seeded actions and review sites for bootstrap release metadata") {
    val result = Main.dispatch(
      List("migrate", "plan", repoRoot.resolve("examples").toString, "--from", previousVersion, "--to", currentVersion, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-plan\""))
    assert(json.contains(SyntaxPolicy.RenameFunctionKeywordActionId))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("review::workspace::migration-policy"))
    assert(json.contains("\"requires_typecheck\":true"))
    assert(json.contains("\"blocked_actions\":1"))
    assert(json.contains("\"workspace_state\""))
    assert(json.contains("\"source_state\""))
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

  test("migrate status reports pending source rewrite for legacy def syntax") {
    val workspace = createLegacyFunctionWorkspace()
    val result =
      Main.dispatch(List("migrate", "status", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"automatic_actions_pending\":2"))
    assert(json.contains(SyntaxPolicy.RenameFunctionKeywordActionId))
    assert(json.contains(workspace.resolve("legacy_main.veri").toString))
  }

  test("migrate plan records source replay hashes for legacy def rewrite") {
    val workspace = createLegacyFunctionWorkspace()
    val result =
      Main.dispatch(List("migrate", "plan", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"source_state\""))
    assert(json.contains("\"rewrite_matches\""))
    assert(json.contains(SyntaxPolicy.LegacyFunctionKeywordEntityId))
    assert(json.contains(SyntaxPolicy.RenameFunctionKeywordActionId))
    assert(json.contains("\"present\":true"))
    assert(json.contains("\"post_action_hashes\""))
  }

  test("query release-gate reports pending automation before apply") {
    val workspace = createWorkspace()
    val result =
      Main.dispatch(List("query", "release-gate", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-gate\""))
    assert(json.contains("\"decision\":\"pending-automation\""))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("\"required_validation_details\""))
    assert(json.contains("\"required_test_details\""))
    assert(json.contains("\"required_benchmark_details\""))
    assert(json.contains("\"required_behavior_regression_details\""))
    assert(json.contains("\"validation_id\":\"workspace-migration-policy\""))
    assert(json.contains("\"performance_ready\":true"))
    assert(json.contains(""""transition_summary":{"change_count":4,"action_count":3,"review_site_count":1"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains("\"performance_gate\":{"))
    assert(json.contains("\"kind\":\"performance-gate-report\""))
    assert(json.contains(s""""performance_baseline":"${s"/veriqen/performance/$previousVersion--$currentVersion.json"}""""))
    assert(json.contains(""""performance_profile":"strict""""))
    assert(json.contains(s""""baseline_path":"${s"/veriqen/performance/$previousVersion--$currentVersion.json"}""""))
    assert(json.contains(""""profile":"strict""""))
  }

  test("query release-pair returns artifact-backed transition metadata") {
    val result = Main.dispatch(List("query", "release-pair", "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-transition\""))
    assert(json.contains(s""""from_version":"$previousVersion""""))
    assert(json.contains(s""""to_version":"$currentVersion""""))
    assert(json.contains(s""""performance_baseline":"${s"/veriqen/performance/$previousVersion--$currentVersion.json"}""""))
    assert(json.contains(""""performance_profile":"strict""""))
    assert(json.contains(""""summary":{"change_count":4,"action_count":3,"review_site_count":1"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains(""""action_layer_summary":{"source":1,"surface_ast":0,"typed_core":0,"manifest":2,"release_metadata":0}"""))
    assert(json.contains(""""action_mode_summary":{"automatic":2,"proposed":0,"blocked":1}"""))
    assert(json.contains(""""preservation_claim_summary":{"syntactic_adaptation":2,"contract_preservation":2,"behavioral_preservation":0,"proof_backed_preservation":0}"""))
    assert(json.contains(""""validation_requirement_summary":{"typecheck":2,"manual_review":2,"package_graph_check":1}"""))
    assert(
      json.contains(
        "\"required_validations\":[\"compile-latency-check\",\"runtime-envelope-check\",\"typecheck\",\"workspace-migration-policy\"]"
      )
    )
    assert(json.contains(""""required_tests":["test.workspace-typecheck-smoke"]"""))
    assert(json.contains(""""required_benchmarks":["benchmark.performance-envelope"]"""))
    assert(
      json.contains(
        """"behavior_regressions":["behavior.example-pure-identity","behavior.example-string-io"]"""
      )
    )
    assert(json.contains("action::workspace::set-toolchain-version"))
  }

  test("query release-index returns canonical registry summary") {
    val result = Main.dispatch(List("query", "release-index", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-index\""))
    assert(json.contains(""""index_resource":"/veriqen/releases/index.json""""))
    assert(json.contains("\"pair_count\":3"))
    assert(json.contains(""""artifact_reference":"/veriqen/releases/0.0.9-dev--0.1.0-dev.json""""))
    assert(json.contains(s""""from_version":"$legacyVersion""""))
    assert(json.contains(s""""to_version":"$previousVersion""""))
    assert(json.contains(""""compatibility_summary":{"transparent":0,"source_compatible":0,"auto_migratable":2,"review_migratable":1,"blocked":1}"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains(""""action_layer_summary":{"source":1,"surface_ast":0,"typed_core":0,"manifest":2,"release_metadata":0}"""))
    assert(json.contains(""""action_mode_summary":{"automatic":2,"proposed":0,"blocked":1}"""))
    assert(json.contains(""""preservation_claim_summary":{"syntactic_adaptation":2,"contract_preservation":2,"behavioral_preservation":0,"proof_backed_preservation":0}"""))
    assert(json.contains(""""validation_requirement_summary":{"typecheck":2,"manual_review":2,"package_graph_check":1}"""))
    assert(json.contains(""""artifact_reference":"/veriqen/releases/0.1.0-dev--0.2.0-dev.json""""))
    assert(json.contains(s""""from_version":"$previousVersion""""))
    assert(json.contains(s""""to_version":"$currentVersion""""))
    assert(json.contains(""""compatibility_summary":{"transparent":0,"source_compatible":0,"auto_migratable":2,"review_migratable":1,"blocked":1}"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains(""""action_layer_summary":{"source":1,"surface_ast":0,"typed_core":0,"manifest":2,"release_metadata":0}"""))
    assert(json.contains(""""action_mode_summary":{"automatic":2,"proposed":0,"blocked":1}"""))
    assert(json.contains(""""preservation_claim_summary":{"syntactic_adaptation":2,"contract_preservation":2,"behavioral_preservation":0,"proof_backed_preservation":0}"""))
    assert(json.contains(""""validation_requirement_summary":{"typecheck":2,"manual_review":2,"package_graph_check":1}"""))
    assert(json.contains(""""artifact_reference":"/veriqen/releases/0.2.0-dev--0.2.0-dev.json""""))
    assert(json.contains(""""compatibility_summary":{"transparent":0,"source_compatible":0,"auto_migratable":0,"review_migratable":0,"blocked":0}"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":0,"workspace":0}"""))
    assert(json.contains(""""action_layer_summary":{"source":0,"surface_ast":0,"typed_core":0,"manifest":0,"release_metadata":0}"""))
    assert(json.contains(""""action_mode_summary":{"automatic":0,"proposed":0,"blocked":0}"""))
    assert(json.contains(""""preservation_claim_summary":{"syntactic_adaptation":0,"contract_preservation":0,"behavioral_preservation":0,"proof_backed_preservation":0}"""))
    assert(json.contains(""""validation_requirement_summary":{"typecheck":0,"manual_review":0,"package_graph_check":0}"""))
  }

  test("release validate-artifact accepts a release transition file") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val result = Main.dispatch(List("release", "validate-artifact", artifact.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-artifact-validation\""))
    assert(json.contains("\"status\":\"ok\""))
    assert(json.contains(s""""from_version":"$previousVersion""""))
    assert(json.contains(s""""performance_baseline":"${s"/veriqen/performance/$previousVersion--$currentVersion.json"}""""))
    assert(json.contains(""""performance_profile":"strict""""))
    assert(json.contains(""""summary":{"change_count":4,"action_count":3,"review_site_count":1"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains("\"kind\":\"performance-baseline-validation\""))
    assert(json.contains("\"required_validation_count\":4"))
    assert(json.contains("\"required_test_count\":1"))
    assert(json.contains("\"required_benchmark_count\":1"))
    assert(json.contains("\"required_behavior_regression_count\":2"))
  }

  test("release validate-artifact rejects unknown required validation ids") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files.readString(artifact).replaceFirst("\"compile-latency-check\"", "\"not-a-validation\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("maintainer.unknown-validation"))
    assert(error.contains("not-a-validation"))
  }

  test("release validate-artifact rejects requires_typecheck when typecheck is not active") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replaceFirst("\"typecheck\",\\s+\"workspace-migration-policy\"", "\"workspace-migration-policy\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-typecheck-validation-mismatch"))
    assert(error.contains("requires_typecheck"))
  }

  test("release validate-artifact rejects typecheck validation when requires_typecheck is false") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replaceFirst("\"requires_typecheck\": true", "\"requires_typecheck\": false")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-typecheck-validation-mismatch"))
    assert(error.contains("typecheck"))
  }

  test("release validate-artifact rejects unknown package graph checks") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"package_graph_checks\": [\n      \"workspace-migration-policy\"\n    ]",
          "\"package_graph_checks\": [\n      \"not-a-package-check\"\n    ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("maintainer.unknown-validation"))
    assert(error.contains("not-a-package-check"))
  }

  test("release validate-artifact rejects package graph checks that are not required validations") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replaceFirst("\"workspace-migration-policy\"", "\"manual-review\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-package-graph-check-not-required"))
    assert(error.contains("workspace-migration-policy"))
  }

  test("release validate-artifact rejects package graph checks without registered runtime handlers") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replaceFirst("\"workspace-migration-policy\"", "\"manual-review\"")
        .replace(
          "\"package_graph_checks\": [\n      \"workspace-migration-policy\"\n    ]",
          "\"package_graph_checks\": [\n      \"manual-review\"\n    ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-package-graph-check"))
    assert(error.contains("manual-review"))
  }

  test("release validate-artifact rejects unknown required test ids") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files.readString(artifact).replaceFirst("\"test.workspace-typecheck-smoke\"", "\"not-a-test\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("maintainer.unknown-test"))
    assert(error.contains("not-a-test"))
  }

  test("release validate-artifact rejects unknown behavior regression ids") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files.readString(artifact).replaceFirst("\"behavior.example-pure-identity\"", "\"not-a-behavior-regression\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("maintainer.unknown-behavior-regression"))
    assert(error.contains("not-a-behavior-regression"))
  }

  test("release validate-artifact rejects duplicate semantic change entity ids") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files.readString(artifact).replaceFirst("\"entity_id\": \"workspace::migration-policy\"", "\"entity_id\": \"workspace::toolchain-version-pin\"")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-duplicate-change-entity"))
    assert(error.contains("workspace::toolchain-version-pin"))
  }

  test("release validate-artifact rejects actions that refer to unknown change entities") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\"",
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::unknown-policy\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-action-entity"))
    assert(error.contains("workspace::unknown-policy"))
  }

  test("release validate-artifact rejects review sites that refer to unknown change entities") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"site_id\": \"review::workspace::migration-policy\",\n      \"entity_id\": \"workspace::migration-policy\"",
          "\"site_id\": \"review::workspace::migration-policy\",\n      \"entity_id\": \"workspace::review-only-unknown\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-review-site-entity"))
    assert(error.contains("workspace::review-only-unknown"))
  }

  test("release validate-artifact rejects change validation requirements that are unknown") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"rule_ids\": [\n        \"source.rename-function-keyword\"\n      ],\n      \"validation_requirements\": [\n        \"typecheck\"",
          "\"rule_ids\": [\n        \"source.rename-function-keyword\"\n      ],\n      \"validation_requirements\": [\n        \"not-a-validation\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("maintainer.unknown-validation"))
    assert(error.contains("not-a-validation"))
  }

  test("release validate-artifact rejects actions whose rule id is not declared by the referenced change") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\"",
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"workspace.set-toolchain-version\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-action-rule-mismatch"))
    assert(error.contains("workspace.set-toolchain-version"))
  }

  test("release validate-artifact rejects actions whose validation tags exceed the referenced change requirements") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\",\n      \"layer\": \"source\",\n      \"mode\": \"automatic\",\n      \"description\": \"Rewrite legacy `def` function declarations to canonical `fn` declarations in `.veri` source files.\",\n      \"validation_tags\": [\n        \"typecheck\"\n      ]",
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\",\n      \"layer\": \"source\",\n      \"mode\": \"automatic\",\n      \"description\": \"Rewrite legacy `def` function declarations to canonical `fn` declarations in `.veri` source files.\",\n      \"validation_tags\": [\n        \"manual-review\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-action-validation-mismatch"))
    assert(error.contains("manual-review"))
  }

  test("release validate-artifact rejects automatic actions without bootstrap handlers") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-toolchain-version\"",
          "\"action_id\": \"action::workspace::unknown-automatic\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-automatic-action"))
    assert(error.contains("action::workspace::unknown-automatic"))
  }

  test("release validate-artifact rejects non-automatic actions without bootstrap resolvers") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-mixed-version-policy\"",
          "\"action_id\": \"action::workspace::unknown-manual\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-interactive-action"))
    assert(error.contains("action::workspace::unknown-manual"))
  }

  test("release validate-artifact rejects automatic actions whose runtime binding entity does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\",\n      \"rule_id\": \"workspace.set-toolchain-version\"",
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-entity-mismatch"))
    assert(error.contains("action::workspace::set-toolchain-version"))
  }

  test("release validate-artifact rejects non-automatic actions whose runtime binding entity does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\"",
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::migration-policy\",\n      \"rule_id\": \"workspace.add-migration-policy\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-entity-mismatch"))
    assert(error.contains("action::workspace::set-mixed-version-policy"))
  }

  test("release validate-artifact rejects automatic actions whose runtime layer does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\",\n      \"rule_id\": \"workspace.set-toolchain-version\",\n      \"layer\": \"manifest\"",
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\",\n      \"rule_id\": \"workspace.set-toolchain-version\",\n      \"layer\": \"source\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-layer-mismatch"))
    assert(error.contains("action::workspace::set-toolchain-version"))
  }

  test("release validate-artifact rejects automatic actions whose runtime rule id does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\",\n      \"rule_id\": \"workspace.set-toolchain-version\"",
          "\"action_id\": \"action::workspace::set-toolchain-version\",\n      \"entity_id\": \"workspace::toolchain-version-pin\",\n      \"rule_id\": \"workspace.set-toolchain-version-v2\""
        )
        .replace(
          "\"rule_ids\": [\n        \"workspace.set-toolchain-version\"\n      ]",
          "\"rule_ids\": [\n        \"workspace.set-toolchain-version-v2\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-rule-mismatch"))
    assert(error.contains("action::workspace::set-toolchain-version"))
  }

  test("release validate-artifact rejects non-automatic actions whose runtime layer does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\",\n      \"layer\": \"manifest\"",
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\",\n      \"layer\": \"source\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-layer-mismatch"))
    assert(error.contains("action::workspace::set-mixed-version-policy"))
  }

  test("release validate-artifact rejects non-automatic actions whose runtime rule id does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\"",
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy-v2\""
        )
        .replace(
          "\"rule_ids\": [\n        \"workspace.set-mixed-version-policy\"\n      ]",
          "\"rule_ids\": [\n        \"workspace.set-mixed-version-policy-v2\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-rule-mismatch"))
    assert(error.contains("action::workspace::set-mixed-version-policy"))
  }

  test("release validate-artifact rejects review sites without bootstrap resolvers") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"site_id\": \"review::workspace::migration-policy\"",
          "\"site_id\": \"review::workspace::unknown-policy\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-review-site"))
    assert(error.contains("review::workspace::unknown-policy"))
  }

  test("release validate-artifact rejects review sites whose runtime binding entity does not match") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"site_id\": \"review::workspace::migration-policy\",\n      \"entity_id\": \"workspace::migration-policy\"",
          "\"site_id\": \"review::workspace::migration-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-runtime-surface-entity-mismatch"))
    assert(error.contains("review::workspace::migration-policy"))
  }

  test("release validate-artifact rejects review sites whose candidates diverge from runtime resolution hints") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"candidates\": [\n        \"strict\",\n        \"staged\"\n      ]",
          "\"candidates\": [\n        \"allow\",\n        \"forbid\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-review-site-candidate-mismatch"))
    assert(error.contains("review::workspace::migration-policy"))
  }

  test("release validate-artifact rejects auto-migratable changes without migration availability") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replaceFirst("\"compatibility\": \"auto-migratable\",\\s+\"migration_available\": true", "\"compatibility\": \"auto-migratable\",\n      \"migration_available\": false")
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-migration-availability-mismatch"))
    assert(error.contains("syntax::legacy-function-declaration-keyword"))
  }

  test("release validate-artifact rejects review-migratable changes without migration availability") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"compatibility\": \"review-migratable\",\n      \"migration_available\": true",
          "\"compatibility\": \"review-migratable\",\n      \"migration_available\": false"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-migration-availability-mismatch"))
    assert(error.contains("workspace::migration-policy"))
  }

  test("release validate-artifact rejects blocked changes that still claim migration availability") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"compatibility\": \"blocked\",\n      \"migration_available\": false",
          "\"compatibility\": \"blocked\",\n      \"migration_available\": true"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-migration-availability-mismatch"))
    assert(error.contains("workspace::mixed-version-policy"))
  }

  test("release validate-artifact rejects auto-migratable changes without automatic actions") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\",\n      \"layer\": \"source\",\n      \"mode\": \"automatic\"",
          "\"action_id\": \"action::source::rename-function-keyword\",\n      \"entity_id\": \"syntax::legacy-function-declaration-keyword\",\n      \"rule_id\": \"source.rename-function-keyword\",\n      \"layer\": \"source\",\n      \"mode\": \"blocked\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-auto-migratable-without-automatic-action"))
    assert(error.contains("syntax::legacy-function-declaration-keyword"))
  }

  test("release validate-artifact rejects unknown replacement entity ids") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"replacement_entity_ids\": [\n        \"syntax::function-declaration-keyword\"\n      ]",
          "\"replacement_entity_ids\": [\n        \"syntax::unknown-function-declaration-keyword\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-replacement-entity"))
    assert(error.contains("syntax::unknown-function-declaration-keyword"))
  }

  test("release validate-artifact rejects canonical replacement drift for source rewrites") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"replacement_entity_ids\": [\n        \"syntax::function-declaration-keyword\"\n      ]",
          "\"replacement_entity_ids\": [\n        \"syntax::effects-clause-keyword\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-canonical-replacement-mismatch"))
    assert(error.contains("syntax::legacy-function-declaration-keyword"))
    assert(error.contains("syntax::function-declaration-keyword"))
  }

  test("release validate-artifact rejects unknown preserved invariants for semantic changes") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"preserved_invariants\": [\n        \"parse.function-declaration-keyword-canonical\"\n      ]",
          "\"preserved_invariants\": [\n        \"parse.unknown-function-keyword-invariant\"\n      ]"
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-unknown-preserved-invariant"))
    assert(error.contains("parse.unknown-function-keyword-invariant"))
  }

  test("release validate-artifact rejects review-migratable changes without review surface") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"entity_id\": \"workspace::toolchain-version-pin\",\n      \"entity_kind\": \"workspace\",\n      \"summary\": \"Projects should pin the Veriqen toolchain version for migration-aware automation.\",\n      \"compatibility\": \"auto-migratable\"",
          "\"entity_id\": \"workspace::toolchain-version-pin\",\n      \"entity_kind\": \"workspace\",\n      \"summary\": \"Projects should pin the Veriqen toolchain version for migration-aware automation.\",\n      \"compatibility\": \"review-migratable\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-review-migratable-without-review-surface"))
    assert(error.contains("workspace::toolchain-version-pin"))
  }

  test("release validate-artifact rejects blocked changes with automatic actions") {
    val artifact = repoRoot.resolve(s"compiler/src/main/resources/veriqen/releases/$previousVersion--$currentVersion.json")
    val tempArtifact = Files.createTempFile("veriqen-release-artifact-", ".json")
    tempArtifact.toFile.deleteOnExit()
    Files.writeString(
      tempArtifact,
      Files
        .readString(artifact)
        .replace(
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\",\n      \"layer\": \"manifest\",\n      \"mode\": \"blocked\"",
          "\"action_id\": \"action::workspace::set-mixed-version-policy\",\n      \"entity_id\": \"workspace::mixed-version-policy\",\n      \"rule_id\": \"workspace.set-mixed-version-policy\",\n      \"layer\": \"manifest\",\n      \"mode\": \"automatic\""
        )
    )

    val result = Main.dispatch(List("release", "validate-artifact", tempArtifact.toString, "--format", "json"))
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.release-artifact-blocked-change-has-nonblocked-action"))
    assert(error.contains("workspace::mixed-version-policy"))
  }

  test("release validate-index reports loaded release pairs") {
    val index = repoRoot.resolve("compiler/src/main/resources/veriqen/releases/index.json")
    val result = Main.dispatch(List("release", "validate-index", index.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-index-validation\""))
    assert(json.contains("\"status\":\"ok\""))
    assert(json.contains("\"pair_count\":3"))
    assert(json.contains("\"performance_baseline_count\":3"))
    assert(json.contains("\"performance_profile_count\":3"))
    assert(json.contains("\"required_behavior_regression_count\":2"))
    assert(json.contains(""""summary":{"change_count":4,"action_count":3,"review_site_count":1"""))
    assert(json.contains(""""entity_kind_summary":{"syntax":1,"workspace":3}"""))
    assert(json.contains(""""action_layer_summary":{"source":1,"surface_ast":0,"typed_core":0,"manifest":2,"release_metadata":0}"""))
    assert(json.contains("\"performance_baseline_status\":\"ok\""))
    assert(json.contains(""""performance_profile":"strict""""))
    assert(json.contains(""""performance_profile":"default""""))
    assert(json.contains(s""""from_version":"$legacyVersion""""))
    assert(json.contains(s""""from_version":"$previousVersion""""))
    assert(json.contains(s""""from_version":"$currentVersion""""))
  }

  test("release validate-workspace reports passed when release gate is ready") {
    val result =
      Main.dispatch(
        List("release", "validate-workspace", repoRoot.resolve("examples").toString, "--from", currentVersion, "--to", currentVersion, "--format", "json")
      )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-workspace-validation\""))
    assert(json.contains("\"status\":\"passed\""))
    assert(json.contains("\"decision\":\"ready\""))
    assert(json.contains("\"gate\":{\"schema_version\":\"1\",\"kind\":\"release-gate\""))
  }

  test("release validate-workspace reports failed when release gate is blocked") {
    val workspace = createWorkspace()
    val result =
      Main.dispatch(
        List("release", "validate-workspace", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json")
      )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"release-workspace-validation\""))
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("\"decision\":\"pending-automation\""))
    assert(json.contains("\"blocker_count\":"))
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
    assert(json.contains("\"entity_kind\":\"workspace\""))
    assert(json.contains("\"compatibility\":\"review-migratable\""))
    assert(json.contains("\"preservation_claim\":\"contract-preservation\""))
    assert(json.contains("\"preserved_invariants\":[\"migration.review-sites-explicit\"]"))
    assert(json.contains("\"new_obligations\":[\"declare-migration-policy\"]"))
    assert(json.contains("\"required_validation_ids\":[\"manual-review\",\"package-graph-check\"]"))
    assert(json.contains("\"required_validation_details\""))
    assert(json.contains("\"requires_manual_review\":true"))
    assert(json.contains("\"required_migrations\":{\"actions\":[],\"review_sites\":[{\"site_id\":\"review::workspace::migration-policy\""))
    assert(!json.contains("requires_behavior_regression"))
    assert(!json.contains("required_tests"))
    assert(!json.contains("required_benchmarks"))
    assert(!json.contains("\"ambiguities\""))
    assert(json.contains("\"field\":\"migration_policy\""))
    assert(json.contains("\"status\":\"unknown\""))
  }

  test("query pass-contract returns guarantees and invariants") {
    val result = Main.dispatch(List("query", "pass-contract", "migration.apply", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"pass-contract\""))
    assert(json.contains("\"pass_id\":\"migration.apply\""))
    assert(json.contains("migration.review-sites-explicit"))
    assert(json.contains("migration/noop-reapply"))
  }

  test("query entity returns maintainer-facing entity metadata") {
    val result = Main.dispatch(List("query", "entity", "workspace::migration-policy", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity\""))
    assert(json.contains("\"entity_id\":\"workspace::migration-policy\""))
    assert(json.contains("boundary::maintainer-policy-handoff"))
    assert(json.contains("\"required_validations\":[\"manual-review\",\"package-graph-check\"]"))
  }

  test("query entity returns canonical syntax metadata for fn declarations") {
    val result = Main.dispatch(List("query", "entity", "syntax::function-declaration-keyword", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity\""))
    assert(json.contains("\"entity_id\":\"syntax::function-declaration-keyword\""))
    assert(json.contains("`fn` keyword"))
    assert(json.contains("syntax.model-disambiguation-visible"))
  }

  test("query entity returns canonical syntax metadata for use declarations") {
    val result = Main.dispatch(List("query", "entity", "syntax::module-use-keyword", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity\""))
    assert(json.contains("\"entity_id\":\"syntax::module-use-keyword\""))
    assert(json.contains("Canonical direct-import keyword"))
    assert(json.contains("Scala-style `import`"))
  }

  test("query entity returns package dependency graph metadata") {
    val result = Main.dispatch(List("query", "entity", "package::dependency-graph", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity\""))
    assert(json.contains("\"entity_id\":\"package::dependency-graph\""))
    assert(json.contains("\"required_validations\":[\"package-graph-check\"]"))
    assert(json.contains("staged rollout"))
  }

  test("query entity returns compile latency budget metadata") {
    val result = Main.dispatch(List("query", "entity", "toolchain::compile-latency-budget", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity\""))
    assert(json.contains("\"entity_id\":\"toolchain::compile-latency-budget\""))
    assert(json.contains("fast-compilation envelope"))
    assert(json.contains("\"required_validations\":[\"compile-latency-check\"]"))
  }

  test("query validation returns validation metadata") {
    val result = Main.dispatch(List("query", "validation", "package-graph-check", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"validation\""))
    assert(json.contains("\"validation_id\":\"package-graph-check\""))
    assert(json.contains("\"checked_by\":[\"migration.validate\"]"))
  }

  test("query validation returns compile latency validation metadata") {
    val result = Main.dispatch(List("query", "validation", "compile-latency-check", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"validation\""))
    assert(json.contains("\"validation_id\":\"compile-latency-check\""))
    assert(json.contains("fast enough for iterative development"))
    assert(json.contains("Go-like feedback loop"))
  }

  test("query test returns maintainer-facing test metadata") {
    val result = Main.dispatch(List("query", "test", "test.workspace-typecheck-smoke", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"test\""))
    assert(json.contains("\"test_id\":\"test.workspace-typecheck-smoke\""))
    assert(json.contains("\"target_scope\":\"workspace-path\""))
    assert(json.contains("Typecheck every `.veri` file"))
  }

  test("query benchmark returns maintainer-facing benchmark metadata") {
    val result = Main.dispatch(List("query", "benchmark", "benchmark.performance-envelope", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"benchmark\""))
    assert(json.contains("\"benchmark_id\":\"benchmark.performance-envelope\""))
    assert(json.contains("\"suite_id\":\"bootstrap-performance-v0\""))
    assert(json.contains("\"baseline_required\":true"))
  }

  test("query package returns dependency graph status") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("forbid")
    )
    val result = Main.dispatch(List("query", "package", appRoot.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"package-status\""))
    assert(json.contains(""""package_name":"app""""))
    assert(json.contains(""""dependency_name":"core""""))
    assert(json.contains(""""status":"pending-upgrade""""))
    assert(json.contains(s""""workspace_toolchain_version":"$previousVersion""""))
    assert(json.contains(""""blocking_dependency_count":1"""))
  }

  test("query package reports staged dependency when mixed-version policy allows it") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("allow")
    )
    val result = Main.dispatch(List("query", "package", appRoot.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"package-status\""))
    assert(json.contains(""""status":"staged""""))
    assert(json.contains(""""ready_for_validation":true"""))
    assert(json.contains(""""staged_dependency_count":1"""))
  }

  test("query package reports unconfigured graph when package manifest is absent") {
    val workspace = createWorkspace()
    val result = Main.dispatch(List("query", "package", workspace.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"package-status\""))
    assert(json.contains(""""package_manifest_exists":false"""))
    assert(json.contains(""""status":"unconfigured""""))
    assert(json.contains(""""dependency_count":0"""))
  }

  test("query behavior-regression returns maintainer-facing regression metadata") {
    val result = Main.dispatch(List("query", "behavior-regression", "behavior.example-string-io", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"behavior-regression\""))
    assert(json.contains("\"behavior_regression_id\":\"behavior.example-string-io\""))
    assert(json.contains("examples/string_io.veri"))
    assert(
      json.contains(
        "\"expected_render\":\"{\\\"status\\\":\\\"ok\\\",\\\"module\\\":\\\"string_io\\\",\\\"result\\\":\\\"hello!\\\",\\\"output\\\":[\\\"hello\\\"]}\""
      )
    )
  }

  test("query invariant returns maintainer-facing invariant metadata") {
    val result = Main.dispatch(List("query", "invariant", "migration.plan-assumptions-replay-safe", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"invariant\""))
    assert(json.contains("\"invariant_id\":\"migration.plan-assumptions-replay-safe\""))
    assert(json.contains("\"subsystem\":\"migration\""))
  }

  test("query invariant returns compile feedback loop metadata") {
    val result = Main.dispatch(List("query", "invariant", "performance.compile-feedback-loop", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"invariant\""))
    assert(json.contains("\"invariant_id\":\"performance.compile-feedback-loop\""))
    assert(json.contains("compile latency"))
    assert(json.contains("Go-like"))
  }

  test("query invariant returns model disambiguation metadata") {
    val result = Main.dispatch(List("query", "invariant", "syntax.model-disambiguation-visible", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"invariant\""))
    assert(json.contains("\"invariant_id\":\"syntax.model-disambiguation-visible\""))
    assert(json.contains("distinguishable from adjacent Scala-, Kotlin-, and Rust-like languages"))
  }

  test("eval confusion corpus exposes bootstrap task suite") {
    val result = Main.dispatch(List("eval", "confusion", "corpus", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"confusion-corpus\""))
    assert(json.contains("\"suite_id\":\"bootstrap-v0\""))
    assert(json.contains("\"task_id\":\"langid::veriqen::fn-body\""))
    assert(json.contains("\"task_id\":\"langid::rust::arrow-return\""))
    assert(json.contains("\"expected_language\":\"veriqen\""))
    assert(json.contains("syntax::function-declaration-keyword"))
  }

  test("eval confusion score reports canonicality and foreign syntax bleed") {
    val predictions = Files.createTempFile("veriqen-confusion-predictions-", ".json")
    predictions.toFile.deleteOnExit()
    Files.writeString(
      predictions,
      """{"schema_version":"1","kind":"confusion-predictions","suite_id":"bootstrap-v0","predictions":[
        |  {"task_id":"langid::veriqen::fn-body","predicted_language":"veriqen","output":"fn main(): Int { 42 }"},
        |  {"task_id":"complete::effectful-main","predicted_language":"veriqen","output":"fn main(): Int effects [Io] { val ignored = printInt(42); 42 }"},
        |  {"task_id":"repair::bleed::scala-given","predicted_language":"scala","output":"given Conversion[Int, String] with { }"}
        |]}""".stripMargin
    )

    val result = Main.dispatch(List("eval", "confusion", "score", predictions.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"confusion-report\""))
    assert(json.contains("\"suite_id\":\"bootstrap-v0\""))
    assert(json.contains("\"language_id_accuracy\":1"))
    assert(json.contains("\"canonicality_rate\":0"))
    assert(json.contains("\"foreign_syntax_bleed_count\":1"))
    assert(json.contains("\"task_id\":\"repair::bleed::scala-given\""))
    assert(json.contains("\"marker\":\"given\""))
  }

  test("eval confusion gate passes small profile on clean predictions") {
    val predictions = Files.createTempFile("veriqen-confusion-pass-", ".json")
    predictions.toFile.deleteOnExit()
    Files.writeString(
      predictions,
      """{"schema_version":"1","kind":"confusion-predictions","suite_id":"bootstrap-v0","predictions":[
        |  {"task_id":"langid::veriqen::fn-body","predicted_language":"veriqen","output":"fn main(): Int { 42 }"},
        |  {"task_id":"langid::scala::given-context","predicted_language":"scala","output":"given Conversion[Int, String] with { def apply(x: Int): String = x.toString }"},
        |  {"task_id":"langid::rust::arrow-return","predicted_language":"rust","output":"fn main() -> i32 { 42 }"},
        |  {"task_id":"complete::effectful-main","predicted_language":"veriqen","output":"fn main(): Int effects [Io] { val ignored = printInt(42); 42 }"},
        |  {"task_id":"repair::bleed::scala-given","predicted_language":"veriqen","output":"fn main(): Int { 42 }"}
        |]}""".stripMargin
    )

    val result = Main.dispatch(List("eval", "confusion", "gate", predictions.toString, "--profile", "small", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"confusion-gate-report\""))
    assert(json.contains("\"profile\":\"small\""))
    assert(json.contains("\"status\":\"passed\""))
    assert(json.contains("\"failed_checks\":[]"))
  }

  test("eval confusion gate fails frontier profile on bleed and non-canonical output") {
    val predictions = Files.createTempFile("veriqen-confusion-fail-", ".json")
    predictions.toFile.deleteOnExit()
    Files.writeString(
      predictions,
      """{"schema_version":"1","kind":"confusion-predictions","suite_id":"bootstrap-v0","predictions":[
        |  {"task_id":"langid::veriqen::fn-body","predicted_language":"veriqen","output":"fn main(): Int { 42 }"},
        |  {"task_id":"complete::effectful-main","predicted_language":"veriqen","output":"fn main(): Int effects [Io] { val ignored = printInt(42); 42 }"},
        |  {"task_id":"repair::bleed::scala-given","predicted_language":"scala","output":"given Conversion[Int, String] with { }"}
        |]}""".stripMargin
    )

    val result =
      Main.dispatch(List("eval", "confusion", "gate", predictions.toString, "--profile", "frontier", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"confusion-gate-report\""))
    assert(json.contains("\"profile\":\"frontier\""))
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("canonicality_rate"))
    assert(json.contains("foreign_syntax_bleed_rate"))
  }

  test("benchmark envelope returns machine-readable performance report") {
    val result = Main.dispatch(List("benchmark", "envelope", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"performance-envelope-report\""))
    assert(json.contains("\"suite_id\":\"bootstrap-performance-v0\""))
    assert(json.contains("\"profile\":\"bootstrap-interpreter\""))
    assert(json.contains("\"backend_kind\":\"interpreter\""))
    assert(json.contains("\"backend_policy\":\"interpreter-first-maintenance\""))
    assert(json.contains("\"workload_id\":\"compile::pure_identity\""))
    assert(json.contains("\"workload_id\":\"compile::use_option_main\""))
    assert(json.contains("\"workload_id\":\"run::use_option_main\""))
  }

  test("benchmark compare returns machine-readable regression report") {
    val baseline = writePerformanceBaseline(1_000_000_000L)
    val result = Main.dispatch(List("benchmark", "compare", "--baseline", baseline.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"performance-envelope-comparison\""))
    assert(json.contains("\"suite_id\":\"bootstrap-performance-v0\""))
    assert(json.contains("\"baseline_path\":"))
    assert(json.contains("\"workload_id\":\"compile::pure_identity\""))
    assert(json.contains("\"regression_pct\""))
  }

  test("benchmark gate passes against a generous baseline") {
    val baseline = writePerformanceBaseline(1_000_000_000L)
    val result = Main.dispatch(List("benchmark", "gate", "--baseline", baseline.toString, "--profile", "default", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"performance-gate-report\""))
    assert(json.contains("\"profile\":\"default\""))
    assert(json.contains("\"status\":\"passed\""))
    assert(json.contains("\"failed_checks\":[]"))
  }

  test("benchmark gate fails against a tiny baseline") {
    val baseline = writePerformanceBaseline(1L)
    val result = Main.dispatch(List("benchmark", "gate", "--baseline", baseline.toString, "--profile", "strict", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"performance-gate-report\""))
    assert(json.contains("\"profile\":\"strict\""))
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("\"metric\":\"compile_regression_pct\""))
  }

  test("query unsafe-boundary returns boundary metadata") {
    val result = Main.dispatch(List("query", "unsafe-boundary", "boundary::workspace-manifest-filesystem", "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"unsafe-boundary\""))
    assert(json.contains("\"boundary_id\":\"boundary::workspace-manifest-filesystem\""))
    assert(json.contains("migration.plan-assumptions-replay-safe"))
    assert(json.contains("\"required_validations\":[\"manual-review\",\"package-graph-check\"]"))
  }

  test("migrate apply returns migration report from a generated plan") {
    val workspace = createLegacyFunctionWorkspace()
    val planFile = writePlanFile(workspace)
    val result = Main.dispatch(
      List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"status\":\"partial\""))
    assert(json.contains(SyntaxPolicy.RenameFunctionKeywordActionId))
    assert(json.contains("action::workspace::set-toolchain-version"))
    assert(json.contains("review::workspace::migration-policy"))
    assert(json.contains(workspace.resolve("legacy_main.veri").toString))
    val manifest = workspace.resolve(WorkspaceManifest.FileName)
    assert(Files.exists(manifest))
    val manifestJson = Files.readString(manifest)
    assert(manifestJson.contains(s""""toolchain_version":"$currentVersion""""))

    val rewritten = Files.readString(workspace.resolve("legacy_main.veri"))
    assert(rewritten.contains("fn main(): Int {"))
    assert(!rewritten.contains("def main(): Int {"))
  }

  test("migrate apply rewrites legacy effect keyword source files") {
    val workspace = createLegacyEffectWorkspace()
    val planFile = writePlanFile(workspace, legacyVersion, previousVersion)
    val applyResult = Main.dispatch(
      List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(applyResult.isRight)
    val applyJson = applyResult.toOption.get.render
    assert(applyJson.contains(SourceMigration.RenameEffectKeywordActionId))
    assert(applyJson.contains("migration.file-updated"))
    assert(applyJson.contains(workspace.resolve("legacy_io.veri").toString))

    val rewritten = Files.readString(workspace.resolve("legacy_io.veri"))
    assert(rewritten.contains("effects [Io]"))
    assert(!rewritten.contains("effect [Io]"))

    val validateResult = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(validateResult.isRight)
    val validateJson = validateResult.toOption.get.render
    assert(validateJson.contains("\"typecheck_passed\":true"))
  }

  test("migrate plan records source replay hashes for legacy effect rewrite") {
    val workspace = createLegacyEffectWorkspace()
    val result =
      Main.dispatch(List("migrate", "plan", workspace.toString, "--from", legacyVersion, "--to", previousVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"source_state\""))
    assert(json.contains("\"rewrite_matches\""))
    assert(json.contains(SourceMigration.LegacyEffectKeywordEntityId))
    assert(json.contains("\"present\":true"))
    assert(json.contains(SourceMigration.RenameEffectKeywordActionId))
    assert(json.contains("\"post_action_hashes\""))
  }

  test("migrate apply is a no-op when automatic actions were already applied") {
    val workspace = createLegacyFunctionWorkspace()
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
    val workspace = createLegacyFunctionWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)
    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-report\""))
    assert(json.contains("\"typecheck_passed\":true"))
    assert(json.contains("\"behavior_regressions_passed\":true"))
    assert(json.contains("\"package_graph_passed\":false"))
    assert(json.contains("\"status\":\"partial\""))
    assert(json.contains("action::workspace::set-mixed-version-policy"))
  }

  test("migrate validate strict fails remaining review sites") {
    val workspace = createLegacyFunctionWorkspace()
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
    val workspace = createLegacyFunctionWorkspace()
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
    val workspace = createLegacyFunctionWorkspace()
    val planFile = writePlanFile(workspace)
    assert(Main.dispatch(List("migrate", "apply", workspace.toString, "--plan", planFile.toString, "--format", "json")).isRight)

    val result = Main.dispatch(List("inspect", "workspace", workspace.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"stage\":\"workspace\""))
    assert(json.contains(s""""manifest_path":"${workspace.resolve(WorkspaceManifest.FileName)}""""))
    assert(json.contains(s""""toolchain_version":"$currentVersion""""))
  }

  test("inspect workspace exposes package graph state when package manifest exists") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("forbid")
    )
    val result = Main.dispatch(List("inspect", "workspace", appRoot.toString, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"stage\":\"workspace\""))
    assert(json.contains("\"package_graph\""))
    assert(json.contains(""""package_name":"app""""))
    assert(json.contains(""""dependency_name":"core""""))
  }

  test("migrate explain with target shows pending manifest resolution") {
    val workspace = createLegacyFunctionWorkspace()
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

  test("migrate explain with target shows pending source rewrite resolution") {
    val workspace = createLegacyEffectWorkspace()
    val result = Main.dispatch(
      List(
        "migrate",
        "explain",
        SourceMigration.LegacyEffectKeywordEntityId,
        "--from",
        legacyVersion,
        "--to",
        previousVersion,
        "--format",
        "json",
        "--target",
        workspace.toString
      )
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"entity-compatibility\""))
    assert(json.contains("\"resolution\":{\"kind\":\"source-rewrite\""))
    assert(json.contains(SourceMigration.RenameEffectKeywordActionId))
    assert(json.contains(workspace.resolve("legacy_io.veri").toString))
    assert(json.contains("\"status\":\"pending\""))
  }

  test("migrate explain with target shows pending legacy def rewrite resolution") {
    val workspace = createLegacyFunctionWorkspace()
    val result = Main.dispatch(
      List(
        "migrate",
        "explain",
        SyntaxPolicy.LegacyFunctionKeywordEntityId,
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
    assert(json.contains("\"kind\":\"entity-compatibility\""))
    assert(json.contains("\"resolution\":{\"kind\":\"source-rewrite\""))
    assert(json.contains(SyntaxPolicy.RenameFunctionKeywordActionId))
    assert(json.contains(workspace.resolve("legacy_main.veri").toString))
    assert(json.contains("\"status\":\"pending\""))
  }

  test("migrate status reflects resolved manifest obligations") {
    val workspace = createLegacyFunctionWorkspace()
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

  test("migrate status reports blocking package dependencies") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("forbid")
    )
    val result =
      Main.dispatch(List("migrate", "status", appRoot.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"kind\":\"migration-status\""))
    assert(json.contains("\"package_graph\""))
    assert(json.contains(""""package_dependencies_total":1"""))
    assert(json.contains(""""package_dependencies_blocking":1"""))
    assert(json.contains(""""package_graph_ready":false"""))
    assert(json.contains(""""ready_for_strict_validation":false"""))
    assert(json.contains(""""dependency_name":"core""""))
  }

  test("query impact summarizes validations and migrations for an entity") {
    val workspace = createWorkspace()
    val result =
      Main.dispatch(
        List(
          "query",
          "impact",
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
    assert(json.contains("\"kind\":\"impact-summary\""))
    assert(json.contains("\"entity_id\":\"workspace::migration-policy\""))
    assert(json.contains("\"entity_kind\":\"workspace\""))
    assert(json.contains("\"migration_available\":true"))
    assert(json.contains("\"preservation_claim\":\"contract-preservation\""))
    assert(json.contains("\"preserved_invariants\":[\"migration.review-sites-explicit\"]"))
    assert(json.contains("\"new_obligations\":[\"declare-migration-policy\"]"))
    assert(json.contains("migration.review-sites-explicit"))
    assert(json.contains("\"required_validations\":[\"manual-review\",\"package-graph-check\"]"))
    assert(json.contains("\"entity\":{\"schema_version\":\"1\",\"kind\":\"entity\""))
    assert(json.contains("\"validation_id\":\"package-graph-check\""))
    assert(json.contains("boundary::maintainer-policy-handoff"))
    assert(json.contains("review::workspace::migration-policy"))
  }

  test("query impact summarizes source rewrite targets for syntax entity") {
    val workspace = createLegacyEffectWorkspace()
    val result =
      Main.dispatch(
        List(
          "query",
          "impact",
          SourceMigration.LegacyEffectKeywordEntityId,
          "--from",
          legacyVersion,
          "--to",
          previousVersion,
          "--format",
          "json",
          "--target",
          workspace.toString
        )
    )
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"entity_id\":\"syntax::effect-clause-keyword\""))
    assert(json.contains("\"entity_kind\":\"syntax\""))
    assert(json.contains("\"preservation_claim\":\"syntactic-adaptation\""))
    assert(json.contains("\"resolution\":{\"kind\":\"source-rewrite\""))
    assert(json.contains(workspace.resolve("legacy_io.veri").toString))
    assert(json.contains(SourceMigration.RenameEffectKeywordActionId))
  }

  test("query release-gate reports ready after manifest obligations are resolved") {
    val workspace = createLegacyFunctionWorkspace()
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
      Main.dispatch(List("query", "release-gate", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"decision\":\"ready\""))
    assert(json.contains("\"package_graph_ready\":true"))
    assert(json.contains("\"performance_ready\":true"))
    assert(json.contains("\"test_statuses\""))
    assert(json.contains("\"test_id\":\"test.workspace-typecheck-smoke\""))
    assert(json.contains("\"benchmark_statuses\""))
    assert(json.contains("\"benchmark_id\":\"benchmark.performance-envelope\""))
    assert(json.contains("\"behavior_regression_statuses\""))
    assert(json.contains("\"behavior_regression_id\":\"behavior.example-pure-identity\""))
    assert(json.contains("\"behavior_regression_id\":\"behavior.example-string-io\""))
    assert(json.contains("\"validation_statuses\""))
    assert(json.contains("\"validation_id\":\"typecheck\""))
    assert(json.contains("\"status\":\"passed\""))
    assert(json.contains("\"validation_id\":\"compile-latency-check\""))
    assert(json.contains("\"validation_id\":\"runtime-envelope-check\""))
    assert(json.contains(s""""performance_baseline":"${s"/veriqen/performance/$previousVersion--$currentVersion.json"}""""))
    assert(json.contains(""""performance_profile":"strict""""))
  }

  test("query release-gate reports blocking package dependencies") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("forbid")
    )
    val result =
      Main.dispatch(List("query", "release-gate", appRoot.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"decision\":\"review-required\""))
    assert(json.contains("\"package_graph\""))
    assert(json.contains(""""package_dependencies_blocking":1"""))
    assert(json.contains(""""kind":"package-dependency""""))
    assert(json.contains(""""entity_id":"package::dependency-graph""""))
    assert(json.contains(""""dependency_name":"core""""))
  }

  test("query release-gate accepts staged package dependencies when mixed-version policy allows them") {
    val (appRoot, _) = createPackageGraphWorkspace(
      dependencyToolchainVersion = Some(previousVersion),
      appMigrationPolicy = Some("strict"),
      appMixedVersionPolicy = Some("allow")
    )
    val result =
      Main.dispatch(List("query", "release-gate", appRoot.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"decision\":\"ready\""))
    assert(json.contains(""""package_graph_ready":true"""))
    assert(json.contains(""""package_dependencies_staged":1"""))
    assert(json.contains(""""status":"staged""""))
  }

  test("same-release gate respects artifact-selected performance validations") {
    val result =
      Main.dispatch(List("query", "release-gate", repoRoot.resolve("examples").toString, "--from", currentVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"decision\":\"ready\""))
    assert(json.contains(""""required_validations":["compile-latency-check"]"""))
    assert(json.contains("\"benchmark_statuses\""))
    assert(json.contains("\"benchmark_id\":\"benchmark.performance-envelope\""))
    assert(!json.contains("\"runtime-envelope-check\""))
    assert(json.contains(""""active_validation_ids":["compile-latency-check"]"""))
  }

  test("query release-gate reports validation-failed when required typecheck fails") {
    val workspace = createBadTypeWorkspace()
    val manifestResult =
      WorkspaceManifest.write(
        WorkspaceManifest.State(
          workspace,
          toolchainVersion = Some(currentVersion),
          migrationPolicy = Some("strict"),
          mixedVersionPolicy = Some("forbid")
        )
      )
    assert(manifestResult.isRight)

    val result =
      Main.dispatch(List("query", "release-gate", workspace.toString, "--from", previousVersion, "--to", currentVersion, "--format", "json"))
    assert(result.isRight)
    val json = result.toOption.get.render
    assert(json.contains("\"decision\":\"validation-failed\""))
    assert(json.contains("\"validation_id\":\"typecheck\""))
    assert(json.contains("\"status\":\"failed\""))
    assert(json.contains("type.unification-failed"))
    assert(json.contains("\"id\":\"typecheck\""))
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

  test("migrate validate rejects unexpected source drift outside allowed rewrite hashes") {
    val workspace = createLegacyEffectWorkspace()
    val planFile = writePlanFile(workspace, legacyVersion, previousVersion)
    Files.writeString(
      workspace.resolve("legacy_io.veri"),
      """fn main(): Int effects [Io] = {
        |  val answer = 99;
        |  val ignored = printInt(answer);
        |  answer
        |}
        |""".stripMargin
    )

    val result = Main.dispatch(
      List("migrate", "validate", workspace.toString, "--plan", planFile.toString, "--format", "json")
    )
    assert(result.isLeft)
    val error = result.swap.toOption.get.toJson.render
    assert(error.contains("migration.plan-mismatch"))
    assert(error.contains("source file"))
    assert(error.contains("legacy_io.veri"))
  }

  private def writePlanFile(target: Path, fromVersion: String = previousVersion, toVersion: String = currentVersion): Path =
    val planResult =
      Main.dispatch(
        List("migrate", "plan", target.toString, "--from", fromVersion, "--to", toVersion, "--format", "json")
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

  private def createLegacyFunctionWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-legacy-function-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("legacy_main.veri"),
      """def main(): Int {
        |  41 + 1
        |}
        |""".stripMargin
    )
    workspace

  private def createLegacyEffectWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-legacy-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("legacy_io.veri"),
      """fn main(): Int effect [Io] = {
        |  val answer = 41 + 1;
        |  val ignored = printInt(answer);
        |  answer
        |}
        |""".stripMargin
    )
    workspace

  private def createBadTypeWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-bad-type-workspace-")
    workspace.toFile.deleteOnExit()
    val source = err("bad_type")
    Files.writeString(workspace.resolve(source.getFileName), Files.readString(source))
    workspace

  private def createPackageGraphWorkspace(
      dependencyToolchainVersion: Option[String],
      appMigrationPolicy: Option[String],
      appMixedVersionPolicy: Option[String]
  ): (Path, Path) =
    val parent = Files.createTempDirectory("veriqen-package-graph-")
    parent.toFile.deleteOnExit()
    val appRoot = parent.resolve("app")
    val coreRoot = parent.resolve("core")
    Files.createDirectories(appRoot)
    Files.createDirectories(coreRoot)

    Files.writeString(appRoot.resolve("main.veri"), Files.readString(ok("pure_identity")))
    Files.writeString(coreRoot.resolve("main.veri"), Files.readString(ok("pure_identity")))

    val appManifest =
      WorkspaceManifest.State(
        appRoot,
        toolchainVersion = Some(currentVersion),
        migrationPolicy = appMigrationPolicy,
        mixedVersionPolicy = appMixedVersionPolicy
      )
    val coreManifest =
      WorkspaceManifest.State(
        coreRoot,
        toolchainVersion = dependencyToolchainVersion,
        migrationPolicy = Some("strict"),
        mixedVersionPolicy = Some("forbid")
      )
    assert(WorkspaceManifest.write(appManifest).isRight)
    assert(WorkspaceManifest.write(coreManifest).isRight)

    val appPackage =
      PackageManifest.State(
        rootPath = appRoot,
        packageName = "app",
        version = "0.2.0",
        dependencies = List(
          PackageManifest.Dependency(
            name = "core",
            pathText = "../core",
            versionRequirement = Some("0.1.0")
          )
        )
      )
    val corePackage =
      PackageManifest.State(
        rootPath = coreRoot,
        packageName = "core",
        version = "0.1.0",
        dependencies = Nil
      )
    Files.writeString(appPackage.manifestPath, appPackage.toJson.render)
    Files.writeString(corePackage.manifestPath, corePackage.toJson.render)

    (appRoot, coreRoot)

  private def createImportedWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-import-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use helper
        |
        |fn main(): Int {
        |  answer()
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("helper.veri"),
      """fn answer(): Int {
        |  42
        |}
        |""".stripMargin
    )
    workspace

  private def createImportCycleWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-import-cycle-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use helper
        |
        |fn main(): Int {
        |  answer()
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("helper.veri"),
      """use main
        |
        |fn answer(): Int {
        |  42
        |}
        |""".stripMargin
    )
    workspace

  private def createAmbiguousImportWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-ambiguous-import-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use left
        |use right
        |
        |fn main(): Int {
        |  0
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("left.veri"),
      """fn shared(): Int {
        |  1
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("right.veri"),
      """val shared: Int = 2
        |""".stripMargin
    )
    workspace

  private def createAmbiguousConstructorImportWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-ambiguous-ctor-import-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use left
        |use right
        |
        |fn main(): Int {
        |  0
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("left.veri"),
      """enum LeftBox {
        |  case Shared(value: Int)
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("right.veri"),
      """enum RightBox {
        |  case Shared(value: Bool)
        |}
        |""".stripMargin
    )
    workspace

  private def writePerformanceBaseline(medianDurationNanos: Long): Path =
    val path = Files.createTempFile("veriqen-performance-baseline-", ".json")
    path.toFile.deleteOnExit()
    Files.writeString(
      path,
      s"""{"schema_version":"1","kind":"performance-envelope-report","suite_id":"bootstrap-performance-v0","toolchain_version":"$currentVersion","profile":"bootstrap-interpreter","backend_kind":"interpreter","backend_policy":"interpreter-first-maintenance","notes":["synthetic baseline"],"workloads":[
         |{"workload_id":"compile::pure_identity","workload_kind":"compile","path":"baseline","iterations":3,"min_duration_nanos":$medianDurationNanos,"median_duration_nanos":$medianDurationNanos,"max_duration_nanos":$medianDurationNanos},
         |{"workload_id":"compile::use_option_main","workload_kind":"compile","path":"baseline","iterations":3,"min_duration_nanos":$medianDurationNanos,"median_duration_nanos":$medianDurationNanos,"max_duration_nanos":$medianDurationNanos},
         |{"workload_id":"run::string_io","workload_kind":"run","path":"baseline","iterations":3,"min_duration_nanos":$medianDurationNanos,"median_duration_nanos":$medianDurationNanos,"max_duration_nanos":$medianDurationNanos},
         |{"workload_id":"run::use_option_main","workload_kind":"run","path":"baseline","iterations":3,"min_duration_nanos":$medianDurationNanos,"median_duration_nanos":$medianDurationNanos,"max_duration_nanos":$medianDurationNanos}
         |],"summary":{"workload_count":4,"compile_workload_count":2,"run_workload_count":2,"total_median_duration_nanos":${medianDurationNanos * 4}}}""".stripMargin
    )
    path

  private def createImportedValWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-import-val-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use helper
        |
        |fn main(): Int {
        |  answer
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("helper.veri"),
      """val answer: Int = 42
        |""".stripMargin
    )
    workspace

  private def createImportedEnumWorkspace(): Path =
    val workspace = Files.createTempDirectory("veriqen-import-enum-workspace-")
    workspace.toFile.deleteOnExit()
    Files.writeString(
      workspace.resolve("main.veri"),
      """use helper
        |
        |fn unwrap(value: Option[Int]): Int {
        |  value match {
        |    case Some(inner) => inner
        |    case None => 0
        |  }
        |}
        |
        |fn main(): Int {
        |  unwrap(makeAnswer())
        |}
        |""".stripMargin
    )
    Files.writeString(
      workspace.resolve("helper.veri"),
      """enum Option[T] {
        |  case Some(value: T)
        |  case None
        |}
        |
        |fn makeAnswer(): Option[Int] {
        |  Some(42)
        |}
        |""".stripMargin
    )
    workspace
