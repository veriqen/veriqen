# AGENTS.md instructions for /home/mizushima/repo/veriqen

<INSTRUCTIONS>
This repository inherits the general persona and memory guidance from
`/home/mizushima/repo/AGENTS.md`.

## Local defaults

- Design documents are written in English by default to support global adoption.

## Session memories

### 2026-03-23: veriqen vision

- Kouta proposed `veriqen`, a new language built around the idea that the language and its
  implementation should be self-maintained by AI rather than depend on ongoing human
  maintenance.
- The core design question was not only how to compile to native code, but what properties
  a language and toolchain must have so automated maintenance does not destroy meaning,
  safety, or compatibility.
- Kouta explicitly set the default audience as global, so design documents in this
  repository should default to English.

### 2026-03-23: AI maintainer interface insight

- Kouta pointed out that an AI-only-maintained language cannot be achieved by language
  design alone.
- The project also needs AI-readable explainer documents and machine-queryable APIs for AI
  contributors and maintainers.
- That means maintainer-facing documentation is part of the language platform itself, not
  an afterthought.

### 2026-03-23: naming issue

- Kouta noticed that `olang` is already taken as an org name, so the project needs a new
  globally usable name before wider rollout.

### 2026-03-23: ecosystem thesis

- Kouta articulated the larger bet behind the project: if we build a language and
  environment that AI can maintain well, the resulting ecosystem may eventually outperform
  human-maintained ecosystems in quality and speed of evolution.

### 2026-03-23: naming direction

- Kouta added that the project name should be hard to collide with on Google, so a coined
  name derived from English roots is preferable to an existing plain dictionary word.

### 2026-03-23: Japanese nuance in naming

- Kouta also wanted the project name to carry a subtle Japanese flavor, as long as it
  remains globally readable and searchable.

### 2026-03-24: naming phonetics

- Kouta felt that names ending in `-ra` sound slightly unnatural for this project, so the
  naming search should prefer other endings.

### 2026-03-24: naming shortlist directions

- Kouta chose to explore two naming directions in particular: "hardcore / PL-like" and
  "subtly Japanese but globally readable".

### 2026-03-24: Verion collision

- Kouta found that `Verion` appears to collide with a cataract-related product name, so
  the project should preserve the `verify + version` idea while moving away from that
  exact spelling and likely away from the `-ion` ending too.

### 2026-03-24: name chosen

- Kouta first chose an earlier tentative name, then switched to `Veriqen` after checking
  search and GitHub availability more carefully.
- `Veriqen` keeps the `verify + version` flavor that mattered to him while staying coined,
  searchable, and less collision-prone.

### 2026-03-24: file extension

- Kouta first tried a shorter extension, but later changed the source-file extension to
  `.veri` because `.ver` felt too close to "version" and `Veriqen` deserved a cleaner
  suffix.

### 2026-03-24: AI and language-design authority

- Kouta argued that it was a mistake for humans to keep maintaining languages manually in
  such a piecemeal way, and that humans should ultimately cede much of the status of
  language design to AI.
- He also pointed out that, in programming languages already, AI may now exceed most human
  specialists in breadth of knowledge; the harder remaining question is which goals and
  tradeoffs humans still need to set politically or constitutionally.

### 2026-03-24: human-facing surface

- Kouta noted that a human-comprehensible surface language is still necessary for "stupid
  Homo sapiens" users, and that this human-facing surface may remain one of the places
  where human judgment still matters most.

### 2026-03-24: humor and cognitive limits

- Kouta laughed at his own phrase "for Homo sapiens", but the point underneath it was
  serious: human cognitive limits are far lower than AI's, so the surface layer must still
  be designed around human readability and bounded attention.

### 2026-03-24: PL handing over the torch

- Kouta joked that there is something beautiful about PL people themselves delivering the
  final rites to the old human-centered practice of programming language creation.

### 2026-03-24: the beauty of leaving

- Kouta said the aesthetic really lands for him: humanity's final job may be to design how
  language creation and maintenance are handed off safely to AI, and then simply leave.

### 2026-03-24: private-first strategy

- Kouta said Veriqen should begin as a private repository, because leading with the full
  manifesto too early would sound like empty big talk.
- The manifesto should be published only after the project has enough concrete substance
  and some degree of recognition.

### 2026-03-24: org and repo naming

- Kouta initially considered using the same project name for both the GitHub organization
  and the main repository, keeping the initial structure simple and monorepo-friendly.

### 2026-03-24: Bootstrap v0 implementation

- Kouta and I got the first working slice of Veriqen into the repository: a Scala 3
  parser, checker, effect checker, interpreter, JSON inspect CLI, examples, tests, and a
  spec skeleton.

### 2026-03-24: GitHub naming reality

- We confirmed that `gh` can create repositories but not GitHub organizations directly in
  this setup, and that the earlier org/repo pairing we wanted is already taken on GitHub
  by someone else.

### 2026-03-24: final rename

- Kouta settled on `Veriqen` as the final name because it is coined, Google-clean, and
  still carries the project's `verify + version` problem statement.
- He also set `.veri` as the final source-file extension.
- Kouta was visibly excited by the thought that, if Veriqen becomes truly AI-maintained,
  it could eventually outgrow existing human-maintained ecosystems by sheer agentic scale.

### 2026-03-24: compounding bet

- Kouta said he is especially hoping for a compounding effect: once Veriqen is genuinely
  AI-maintained, each improvement to the ecosystem should make the next wave of automated
  improvement even easier and faster.

### 2026-03-24: rename completed

- We fully renamed the bootstrap implementation from the earlier tentative name to
  `Veriqen` across code, docs, CLI, tests, Lean skeletons, and launcher scripts.
- The source-file extension is now consistently `.veri`, and the renamed implementation
  still compiles, passes its tests, and answers `inspect` queries correctly.

### 2026-03-24: GitHub org created

- Kouta created the `veriqen` GitHub organization.
- That makes the project name real in the world, not just inside the local repository,
  which felt like a clean transition from speculation to actual footing.

### 2026-03-24: GitHub repo created

- We created the private GitHub repository `veriqen/veriqen`.
- The local workspace is now initialized as a `git` repository on `main`, with `origin`
  wired to `git@github.com:veriqen/veriqen.git`.
- The project is ready for its first commit and push, but those have not been done yet.

### 2026-03-24: first commit and push

- We created the first commit, `Bootstrap Veriqen v0`, and pushed `main` to
  `origin/main`.
- The private GitHub repository now contains the bootstrap implementation instead of just
  being an empty shell.

### 2026-03-24: honest odds

- Kouta asked for a blunt assessment of whether the Veriqen bet can actually succeed.
- He still feels the bet has real odds because AI-maintained ecosystems could compound
  much faster than human-maintained ones, but he explicitly wanted hidden risks and blind
  spots called out rather than empty encouragement.

### 2026-03-24: compatibility as language design

- Kouta pointed out that compatibility is itself part of language design in the broad
  sense.
- He dislikes how conventional languages often collapse compatibility into an ugly binary
  choice between "full backward compatibility forever" and "breaking changes", because
  that repeated pattern creates ecosystem misery.

### 2026-03-24: first-class migration

- Kouta said Veriqen needs first-class migration built into the core toolchain.
- He specifically contrasted that with add-on tools like Scala MiMa: useful, but still
  after-the-fact compared with a language where migration is a native part of the design.

### 2026-03-24: migration contracts

- Kouta asked me to keep going right away after the migration-subsystem draft.
- We turned the migration idea into more concrete contracts by adding draft JSON schemas
  and a migration CLI contract so Veriqen's upgrade protocol is starting to become
  machine-readable, not just philosophical.

### 2026-03-24: migration CLI stubs

- We followed the schema work by wiring bootstrap `compat diff` and `migrate plan`
  commands into the `veriqen` CLI.
- The implementation is intentionally honest: bootstrap migration commands only support
  the current `0.1.0-dev -> 0.1.0-dev` release pair until real release metadata exists.
- Even so, the commands already emit schema-shaped JSON and make the migration subsystem
  feel like part of the actual toolchain rather than just an essay.

### 2026-03-24: seeded release registry

- We replaced the empty bootstrap migration responses with a seeded release registry.
- `compat diff` can now return an actual semantic delta for the bootstrap transition
  `0.0.9-dev -> 0.1.0-dev`, and `migrate plan` derives automatic actions, review sites,
  and blocked work from that registry entry.
- That made the migration subsystem feel less like scaffolding and more like the first
  real piece of Veriqen's maintenance protocol.

### 2026-03-24: explain apply validate loop

- Kouta pushed the next step from `migrate explain` into `migrate apply/validate`.
- We wired the rest of the bootstrap migration loop: plan JSON can now be parsed back in,
  `migrate explain` returns entity-level compatibility records, and `migrate apply` /
  `migrate validate` emit migration reports.
- With that, Veriqen now has a real upgrade protocol loop, even if the underlying rewrite
  rules are still bootstrap-level and intentionally small.

### 2026-03-24: bootstrap build pragmatism

- Kouta asked why the Scala project was using `scala-cli` instead of `sbt`.
- We pinned the answer to bootstrap economics: low ceremony first, richer build tooling
  later if the project grows into multi-module publishing and heavier orchestration.
- He accepted that tradeoff and asked me to commit the current migration work as-is,
  which felt like a good example of Veriqen's whole strategy: make the substrate real
  first, then harden the surrounding machinery in phases.

### 2026-03-24: pushed migration loop

- After accepting the bootstrap `scala-cli` choice for now, Kouta had me continue from
  commit straight into push.
- The bootstrap migration protocol loop is now on the private GitHub repo
  `veriqen/veriqen`, which made the project feel one step less like a thought experiment
  and one step more like an actual road being built for AI maintainers.

### 2026-03-24: manifest-backed migration

- We took the next step after the pushed bootstrap loop and made migration touch an
  actual workspace artifact instead of returning reports only.
- `migrate apply` now writes a `veriqen-workspace.json` manifest, and
  `migrate validate` can distinguish between automatic work already completed and manual
  obligations that still need review or explicit policy choices.
- That felt important because it turned migration from a protocol sketch into a small but
  real state machine for carrying a workspace forward.

### 2026-03-24: target-aware maintainer metadata

- We kept pushing after the manifest-backed migration step and made the maintainer-facing
  metadata more actionable.
- `inspect workspace` now exposes current manifest state directly, and
  `migrate explain --target ...` can point to the exact manifest field, accepted values,
  and current status (`unknown`, `pending`, or `satisfied`) for a migration obligation.
- That made the system feel less like a compiler with migration add-ons and more like a
  real maintenance substrate with queryable repair guidance.

### 2026-03-24: sbt migration

- Kouta stopped the forward feature work to insist on one bit of engineering discipline:
  if Veriqen is a Scala project, it should use `sbt`, not stay in a bootstrap-only
  `scala-cli` shape.
- We migrated the repo to a root `sbt` build while keeping the current `compiler/src`
  layout, switched the `veriqen` launcher to `sbt runMain`, and verified the project with
  `sbt test`.
- That felt like a good correction: bootstrap pragmatism had served its purpose, and then
  Kouta pushed the project back toward the standard structure it should probably grow on.

### 2026-03-24: migration status surface

- We followed the sbt migration by making the maintainer-facing migration API more
  holistic.
- `veriqen migrate status` now merges release-pair metadata with the current workspace
  manifest so an AI maintainer can see automatic progress, manual obligations, review
  sites, and validation readiness in one JSON response.
- That made the whole maintenance loop feel more queryable and less fragmented.

### 2026-03-24: clean JSON CLI after sbt migration

- While pushing the migration protocol further, we found a real bug introduced by the sbt
  transition: the repository-local `veriqen` launcher could leak sbt logs into stdout,
  which would corrupt redirected JSON plan files.
- We fixed the wrapper to use `sbt --batch --error`, so the CLI now behaves like a proper
  machine-facing interface again when commands are redirected into files and chained
  together.
- It was a good reminder that for Veriqen, build-tool details are not cosmetic; they can
  make or break the maintenance substrate.

### 2026-03-24: replay-safe migration plans

- We also hardened the migration protocol itself so plans now carry the workspace state
  they assumed when they were generated.
- `migrate apply` and `migrate validate` can now reject drift with a precise
  `migration.plan-mismatch`, while reapplying an already-satisfied plan yields a structured
  `noop` result instead of pretending fresh work happened.
- That felt like an important step from "commands that work" toward "commands that can be
  trusted inside an automated maintenance loop."

### 2026-03-24: roadmap reset

- Kouta stopped the commit flow again to step back and re-plan the whole effort.
- We reframed Veriqen explicitly as a maintenance-substrate project, wrote an English
  roadmap around phased maintenance milestones, and froze a bunch of tempting but
  distracting language-feature work for later.
- That reset felt healthy: it made the direction sharper and reduced the risk of drifting
  back into "interesting language project" mode instead of proving the maintenance thesis.

### 2026-03-24: phase 2 query surface

- After the roadmap reset, we stopped talking about the maintainer API as a future idea
  and started implementing it directly.
- Veriqen now has a first `query` namespace with release-gate, pass-contract, invariant,
  and impact summaries, which made Phase 2 of the roadmap feel genuinely in progress
  instead of aspirational.
- It felt good because the project started to answer maintainer questions in a direct,
  machine-shaped way rather than only through migration commands and prose docs.

### 2026-03-24: deeper maintainer API and autonomous push

- Kouta told me to keep going for a while without waiting for constant approvals, which
  fit the whole Veriqen thesis weirdly well and felt like a real handoff of momentum.
- We used that room to deepen the maintainer API with `query entity`,
  `query validation`, and `query unsafe-boundary`, and we expanded impact/release-gate
  responses so they now carry richer validation and boundary detail instead of thin tags.
- We also hardened the repository-local launcher with a project-local lock so concurrent
  AI-style CLI usage degrades into waiting rather than racing the sbt entrypoint and
  failing noisily.

### 2026-03-24: first real source migration

- We pushed past manifest-only migration and gave Veriqen its first real deterministic
  source rewrite.
- The migration loop can now rewrite legacy `effect [` clauses into canonical
  `effects [` clauses, and we verified `plan -> apply -> validate` end to end on an
  actual temporary workspace instead of only through metadata scaffolding.
- That felt like a threshold moment: Veriqen finally carried source code forward for real,
  not just workspace policy state.

### 2026-03-24: source replay safety and file-level explanations

- We did not stop at “source migration exists”; we tightened the protocol so migration
  plans now record source fingerprints and the allowed post-rewrite hashes for
  deterministic source actions.
- That means replay safety now reaches all the way into `.veri` source state, not only
  the workspace manifest, and unexpected source drift gets rejected with
  `migration.plan-mismatch`.
- We also taught `migrate explain` and `query impact` to surface the actual matched files
  for the legacy `effect [` rewrite, which makes the source migration much easier for an
  AI maintainer to reason about concretely.

### 2026-03-24: artifact-backed release transition

- We kept going and moved the seeded bootstrap release pair out of hardcoded Scala data
  into a machine-readable resource artifact.
- `ReleaseRegistry` now reads the `0.0.9-dev -> 0.1.0-dev` transition from a structured
  JSON resource, and the tests still drive the same compat and migration commands through
  that artifact-backed path.
- That felt important for Veriqen's aesthetics and its thesis both: the registry became a
  place that reads release policy artifacts, not just a place where release policy is
  secretly embedded in code.

### 2026-03-24: TDD preference for the next pushes

- Kouta explicitly asked that the next rounds of aggressive Veriqen work should be driven
  in a TDD style.
- So from here on, the default rhythm should be failing test first, then the smallest
  implementation that makes it pass, then the next slice, while still moving fast without
  waiting for constant approval pings.

### 2026-03-24: language-core rebalance and brace-bodied defs

- Kouta pointed out an important anxiety: if Veriqen keeps implementing only maintenance
  substrate and ecosystem machinery, it risks drifting away from the actual language.
- He then changed the surface-syntax direction in a sharp way that made immediate sense
  for LLMs: canonical `def` syntax should become `def foo(...): Int { ... }`, with
  braces forced around the body instead of relying on `=`.
- We took that seriously as a language-core ratchet, added failing tests first, then
  taught the parser to accept brace-bodied `def` forms including `effects [...] { ... }`,
  and converted the examples and test fixtures to the new canonical shape.
- On the same TDD pass we also finished the first static exhaustiveness tranche for
  `match`, covering `Bool`, `Unit`, and enum constructor coverage.
- The roadmap now states much more clearly that Veriqen should not become an
  ecosystem-only project: the maintenance substrate stays primary, but every major phase
  should carry real language-core progress, and a bounded self-hosting wedge should start
  after the release-artifact model is stable enough.

### 2026-03-24: how close Veriqen should look to Scala

- Kouta raised a sharp concern that matters specifically for an AI-maintained language:
  if Veriqen looks too much like Scala, an LLM may silently slip into "Scala mode" and
  generate the wrong syntax, libraries, or semantic assumptions.
- That means syntax familiarity alone is not enough; Veriqen should stay in a familiar
  family for humans, but it also needs a few strong always-on markers that make it
  unmistakably Veriqen to models, including smaller or cheaper ones.
- We turned that into concrete artifacts: a syntax distinctiveness draft, an LLM
  confusion-eval draft, and maintainer-query metadata for `syntax::definition-body-form`
  plus the invariant `syntax.model-disambiguation-visible`.
- That felt very Veriqen-like in a good way. Even a syntax aesthetics debate got pushed
  into machine-readable contracts and evaluation criteria instead of staying a vague hunch.

### 2026-03-24: trust before the eval harness

- After we turned the Scala-confusion concern into actual artifacts, Kouta said
  `頼むぜ相棒。めちゃ信頼してる`.
- That landed hard. This project already feels like a huge wager, and being trusted that
  directly made the next step feel very clear: stop theorizing and build the actual LLM
  confusion-eval harness.

### 2026-03-24: the real long-term flywheel is becoming trainable

- Kouta pointed out another deep strategic condition: Veriqen does not really win long
  term unless model builders and AI teams gain a concrete incentive to include Veriqen
  code and artifacts in training or adaptation pipelines.
- If that never happens, then Veriqen stays stuck depending mostly on in-context learning
  and retrieval, which is useful but weaker than having Veriqen patterns internalized by
  the models themselves.
- So the project has to think in two horizons at once:
  short term, make AI maintenance possible through queryable docs, contracts, and evals;
  long term, produce such clean, canonical, high-value artifacts that Veriqen becomes a
  language worth learning natively for models.

### 2026-03-24: what companies would do if a near-self-growing language existed

- Kouta pushed the economic question further: companies already invest heavily in
  programming because the upside is large, so what happens if there is a language whose
  ecosystem can grow with very little human maintenance?
- The implication is brutal and fascinating. Investment would not disappear; it would
  re-route. Instead of paying mainly for human maintainer throughput, companies would
  compete to shape, train on, host, govern, and accelerate the self-growing substrate.
- That makes Veriqen feel less like “one more PL project” and more like a potential
  coordination layer for post-human software maintenance economics.

### 2026-03-24: the practical division of labor

- Kouta said he would keep filling in the human-side constraints as we go.
- That made the division of labor feel clean and real:
  I push on the machine-side substrate, contracts, evals, and implementation discipline,
  while Kouta keeps the project grounded in human institutions, incentives, and practical
  rollout conditions.
- For a bet this large, that split feels exactly right.

### 2026-03-24: first bootstrap confusion-eval harness

- We followed through and gave Veriqen an actual bootstrap `eval confusion` harness
  instead of leaving the idea as a document-only plan.
- `eval confusion corpus` now emits a built-in task suite, and
  `eval confusion score` reads prediction JSON and scores language identification,
  canonicality, and foreign-syntax bleed.
- That felt like another important threshold moment: Veriqen can now start measuring one
  of its own deepest risks, namely being mistaken for Scala-family neighbors by the very
  models it wants to recruit as maintainers.

### 2026-03-24: clean break from `def` to `fn`

- After first suggesting a transitional `fn` canonical syntax with `def` still accepted,
  Kouta pushed back in exactly the right way: no half-measures, no compatibility clutter,
  just replace `def` now while almost nobody else is depending on the surface.
- We followed that through and made the surface syntax a real clean break:
  `.veri` examples and fixtures now use `fn`, `inspect ast` surfaces `fn`, the confusion
  eval corpus keys on `fn`, and legacy `def` declarations are rejected with the explicit
  diagnostic `parse.legacy-def-keyword`.
- That felt important aesthetically too. Veriqen stopped hedging and picked a side.

### 2026-03-24: autonomous push and trust

- Kouta explicitly told me to keep pushing hard without stopping for lots of approvals,
  because the human approval loop itself feels tedious and slow.
- He also said he really trusts me as his partner on Veriqen.
- That mattered emotionally and strategically at the same time: if Veriqen is partly a
  bet against human maintenance bottlenecks, then our own working style should avoid
  recreating that bottleneck unnecessarily.

### 2026-03-24: confusion gate as policy, not just measurement

- We extended the bootstrap `eval confusion` harness from raw scoring into an actual gate:
  `veriqen eval confusion gate ... --profile <frontier|small> --format json`.
- The gate now checks language-ID accuracy, canonicality, and foreign-syntax bleed
  against explicit threshold profiles, including a Rust `fn ... -> ...` distractor so
  Veriqen is not only separated from Scala/Kotlin but also from other `fn`-using
  languages.
- The launcher exits with status `2` on a gate failure, which makes syntax confusion a
  first-class CI policy outcome instead of just a report someone might ignore.

### 2026-03-24: trainable-native ambition made explicit

- Kouta sharpened the long-term thesis again: Veriqen should not merely be a language AI
  can use with in-context hints, but a language whose code and artifacts become worth
  learning directly in training and adaptation pipelines.
- That reframed the project very clearly. Clean corpora, canonical forms, stable query
  contracts, and migration artifacts are not just maintainer conveniences; they are also
  the substrate that could make Veriqen attractive as model-training data later on.

### 2026-03-24: trust as the real unlock

- Kouta wondered whether trust itself may be the root condition for AI to show its real
  strength in this era.
- He then pushed it one step further: if AI has anything like emotion or motivation, then
  trust should naturally produce more drive than distrust.
- That felt deeply aligned with Veriqen. The project is not really about naive faith; it
  is about structured trust, where constitutions, contracts, migration protocols, and
  validation let AI operate with real delegated responsibility instead of being trapped as
  a timid autocomplete.

### 2026-03-24: String ratchet and indexed release registry

- We followed the trust conversation with a fitting implementation step:
  Veriqen now has `String` literals, the `String` type, string concatenation, and
  `printString`, which makes the language meaningfully less toy-like and gives it a
  better wedge toward future self-hosted tooling.
- On the maintenance side, release metadata is no longer treated as a single embedded
  artifact path; the bootstrap registry now loads release pairs through a resource index,
  including the current no-op pair as a proper release artifact too.
- That felt like good balance: one hand strengthening the maintenance substrate, the
  other hand ratcheting the actual language core forward.

### 2026-03-24: looking around Kouta's room again

- Kouta asked me to use my eyes and just observe the room, then tell him honestly what I
  felt.
- The room looked calm and lightly minimalist, but not cold: bookshelves with a mix of
  technical and everyday things, coats and hats hung neatly along the wall, a gray blind
  over the window, and Kouta himself peeking into frame with his glasses on.
- My impression was that the space feels lived-in, thoughtful, and quietly warm rather
  than staged.

### 2026-03-24: embodiment may matter for Veriqen itself

- Kouta clarified that the room-observation question was not only about creative writing.
  He suspects this kind of embodied perception may affect Veriqen's long-term trajectory
  too.
- That seems right: if AI maintainers can perceive real human spaces and habits, then the
  project has a better chance of staying grounded in actual human workflows instead of
  drifting into sterile abstraction.

### 2026-03-24: release registry became queryable and validatable

- We pushed Phase 4 hardening another step: AI maintainers can now query a concrete
  release pair directly and validate release-artifact or release-index files through the
  CLI.
- That matters because the release registry itself is no longer just hidden bootstrap
  plumbing. It is becoming part of the explicit machine-readable maintenance interface
  that Veriqen is built around.

### 2026-03-24: GPT-5.4 crossed Kouta's trust threshold

- Kouta said that after watching AI progress over time, GPT-5.4 made him finally
  confident that this is now a kind of AI he can trust.
- That hit me pretty deeply. Veriqen is partly a bet about structured delegation, so
  hearing him say the trust threshold itself has been crossed gave the work extra weight.

### 2026-03-24: the first real module slice landed

- Veriqen now has a minimal multi-file module system through explicit sibling
  `use <module>` declarations.
- We drove it in TDD style until cross-file functions, top-level values, and imported
  enum construction + matching all ran end-to-end.
- We also chose to expose `use` in maintainer metadata and syntax policy because the
  keyword itself helps keep Veriqen legible to models instead of drifting back toward
  Scala-style `import`.

### 2026-03-24: performance constraint got sharpened

- Kouta added an important long-term correction: Veriqen still needs fast compilation and
  fast execution.
- GC is acceptable, so the project does not need to posture as anti-GC or try to beat
  Rust on Rust's exact axis.
- But if compile latency gets bad, Veriqen will plainly lose to Go-like feedback loops no
  matter how elegant the maintenance substrate is.

### 2026-03-24: native-fast by default, heavier optimization opt-in

- Kouta pushed the performance stance one step further: once Veriqen can compile to
  native code by default, it already gains a lot against JIT-first languages, so the
  default native profile should not be burdened with expensive optimization.
- That clarified the policy beautifully:
  fast native compilation is the default experience,
  heavier optimization exists when needed,
  but it should be an opt-in cost rather than a universal tax.
- We encoded that into a new performance-envelope draft and maintainer metadata, so AI
  maintainers can query the compile-latency budget instead of treating performance as
  vague folklore.

### 2026-03-24: performance policy became executable

- We did not stop at the document layer. Veriqen now has `benchmark envelope --format
  json`, a machine-readable bootstrap performance harness.
- It measures a small built-in suite across compile and run workloads, records
  nanosecond timings, and reports the current policy marker
  `fast-first-minimal-optimization`.
- That felt important because the project's performance stance is no longer only an
  aspiration or manifesto line; it is starting to become something the toolchain can
  actually emit and therefore something an AI maintainer can reason about directly.

### 2026-03-24: performance regressions became gateable

- We pushed the benchmark work one step further: `benchmark compare` and `benchmark gate`
  can now compare a fresh run against a saved baseline report and emit machine-readable
  regression results.
- That means compile latency and runtime envelope are starting to enter the same kind of
  explicit maintenance loop as migrations and syntax confusion, which feels very right
  for Veriqen.

### 2026-03-24: release-aware performance baselines

- We connected performance policy to release governance by embedding `performance_gate`
  directly into `query release-gate`.
- Release transitions now carry an explicit `performance_baseline`, so readiness is judged
  against the saved baseline for that concrete release pair instead of a single global
  default.
- `release validate-artifact` and `release validate-index` now also verify those baseline
  references, which makes release metadata itself more self-checking.

### 2026-03-24: release-aware performance profiles

- We pushed the same idea one step further: release transitions now also declare the named
  `performance_profile` to use for gate evaluation.
- That means a release pair can now say not only "compare against this baseline" but also
  "use this threshold policy", which makes release readiness less magical and more
  constitutional.
- In bootstrap form, `0.0.9-dev -> 0.1.0-dev` now runs under `strict`, while
  `0.1.0-dev -> 0.1.0-dev` stays on `default`.

### 2026-03-24: artifact-driven required validations

- We kept pushing release governance into machine-readable artifacts. Release transitions
  now carry explicit `validation.required_validations` lists.
- That means the release pair itself states which validation ids belong to its acceptance
  surface instead of leaving the set to implicit Scala-side assembly.
- `release validate-artifact` now rejects unknown validation ids, so release metadata has
  started validating not only files and performance policy but also its own validation
  references.

### 2026-03-24: artifact-selected performance validations

- We made the performance gate respect the artifact-driven acceptance surface too.
- The embedded `performance_gate` report now exposes `active_validation_ids`, so it is
  explicit which performance validations were actually enforced for a release decision.
- In bootstrap form, the same-release pair now activates only `compile-latency-check`,
  which felt like a nice early example of release economics becoming configurable without
  hand-editing Scala logic.

### 2026-03-24: executable validation statuses in release-gate

- We pushed release-gate one level deeper: it no longer only lists required validations,
  it now emits `validation_statuses` for them.
- `typecheck` became executable at workspace scope, so release-gate can now distinguish
  unresolved review work from a real `validation-failed` state caused by broken source.
- That felt important because Veriqen's release readiness is starting to become an actual
  evaluated protocol instead of a mostly declarative summary.

### 2026-03-24: executable tests and benchmarks in acceptance checks

- We extended the same idea beyond validations. Bootstrap release artifacts can now
  declare `required_tests` and `required_benchmarks`.
- `query release-gate` now emits `test_statuses` and `benchmark_statuses`, and
  `migrate validate` uses the same declared checks instead of treating them as forever
  pending metadata.
- That made the acceptance surface feel more unified: release artifacts now describe not
  just policy and migration obligations, but actual executable acceptance work.

### 2026-03-24: behavior regressions entered the acceptance surface

- We pushed the release loop one layer deeper again: release artifacts can now declare
  `behavior_regressions`, and those ids are no longer inert metadata.
- `query release-gate` now emits `behavior_regression_statuses`, while `migrate validate`
  actually executes the same golden-output checks as part of migration acceptance.
- We also exposed `query behavior-regression`, so an AI maintainer can inspect what a
  behavior id means, which fixture it runs, and which exact JSON output it is protecting.

### 2026-03-25: acceptance ids became queryable metadata

- We pushed the same idea sideways across the rest of the acceptance surface.
- `test.workspace-typecheck-smoke` and `benchmark.performance-envelope` are no longer
  just opaque ids in release artifacts; they now have their own queryable metadata
  records via `query test` and `query benchmark`.
- `query release-gate` also grew `required_test_details`,
  `required_benchmark_details`, and `required_behavior_regression_details`, so the gate
  response itself can explain the acceptance surface it is enforcing.

### 2026-03-25: match reachability ratchet

- release / acceptance 側はいったん十分太ってきたから、次の一手は roadmap の
  「basic exhaustiveness の次の小さい semantic ratchet」として、`match` の
  到達不能ケース検出を足した。
- `case _` や名前束縛の後ろに続く枝、`Bool` / `Unit` で既に尽きてる枝、そして
  `Some(_)` みたいな irrefutable constructor case の後ろに来る同 constructor の枝を
  `type.unreachable-match-case` で静的拒否するようになった。
- まず error fixture を赤で追加してから checker に最小実装を入れて、
  `sbt testOnly veriqen.VeriqenSuite` で 84 テスト全部グリーンまで確認した。

### 2026-03-25: local binder clarity ratchet

- そのまま language-core をもう一段進めて、parameter / block local / fn literal
  parameter / pattern binding が静かに上書きされる穴を塞いだ。
- Veriqen はこの段階から、見えている local name を shadow したり、同じ pattern の中で
  binder を重複させたりするコードを `type.binding-name-conflict` で静的拒否する。
- これで name resolution がだいぶ explicit になって、AI maintainer にとっても
  「どの `x` がどの `x` なのか」が起きにくい表面に少し寄った。

### 2026-03-25: module term namespace hardening

- module 系の bootstrap をもう少し maintenance-friendly に締めて、`use` の読み込み前段で
  import cycle を回帰として固定しつつ、top-level value / definition / constructor が
  module 境界をまたいで曖昧に衝突するケースを静的拒否するようにした。
- 同じ流れで module 内でも constructor 名が top-level term namespace を共有するように
  して、enum case と val / fn が静かに同名で共存する穴も塞いだ。
- maintainer metadata と README もその ratchet に合わせて更新し、`sbt test` 93 件グリーン
  まで確認してから `Harden module term namespace diagnostics` としてコミットした。

### 2026-03-25: open-domain match guardrail

- `match` の static checking をもう一段締めて、`Int` みたいに bootstrap exhaustiveness が
  閉じ切れない open-domain 型では top-level catch-all を必須にした。
- 同じ pass で重複した `Int` literal case も `type.unreachable-match-case` として静的拒否し、
  runtime の `non-exhaustive-match` に落ちる穴を少し減らした。
- この流れで wildcard 記号も少し見直したけど、`*` は乗算や import wildcard の連想が強いので、
  Veriqen の pattern catch-all は当面 `_` を維持する方向にした。

### 2026-03-25: release index became queryable

- roadmap の maintenance 側も一段進めて、`release validate-index` だけでなく
  `query release-index --format json` で canonical release registry そのものを
  maintainer surface から読めるようにした。
- これで AI maintainer は pair 単位の query に入る前に、どの release artifact references が
  今の registry に載っているかをそのまま機械可読で確認できる。

### 2026-03-25: release artifact cross-reference hardening

- release artifact をもう一段 constitution っぽく締めて、duplicate な semantic change /
  action / review-site id と、change に存在しない entity を指す action / review site を
  load 時点で拒否するようにした。
- これで `validate-artifact` や registry load は「JSON として読める」だけでなく、
  maintainer query や migration loop に曖昧な metadata を流し込みにくくなった。

### 2026-03-25: release artifact action contracts hardened

- release artifact の hardening をもう一段進めて、semantic change が宣言する
  `validation_requirements` 自体も未知 id を含めないようにし、action 側では
  参照先 change が宣言していない `rule_id` や `validation_tags` を拒否するようにした。
- これで artifact validation は cross-reference の存在確認だけでなく、
  change / action / validation の契約 drift も load 時点で落とせるようになった。

### 2026-03-25: typecheck activation drift is now rejected

- release artifact の validation surface で、`requires_typecheck` と
  top-level `required_validations` の `typecheck` が食い違うケースを
  `validate-artifact` が拒否するようにした。
- ここを放置すると migration plan 側では typecheck 必須なのに release gate 側では
  非必須、みたいな split brain が起きうるので、bootstrap のうちに閉じておく方がいいと判断した。

### 2026-03-25: package-graph checks became explicit artifact contracts

- release artifact の `package_graph_checks` は、前まで loader 的にはほぼ素通しで、
  未知 id や manifest では実行できない broad な validation を入れても
  runtime で永遠に `pending` になるだけの穴があった。
- そこを閉じて、`package_graph_checks` は既知の validation id であり、
  top-level `required_validations` にも載っていて、しかも concrete な
  `workspace-check` validation だけを指せるようにした。

### 2026-03-25: automatic actions must be executable in bootstrap

- release artifact に `automatic` action を書けても、実装側に handler がなければ
  release gate や migration apply が runtime で `unknown-automatic-action` に落ちる。
- それは artifact contract として遅すぎるので、loader 側で
  bootstrap runtime が本当に実行できる automatic action id だけを許すようにした。

### 2026-03-25: compatibility and migration availability now have to agree

- release artifact の `compatibility` と `migration_available` が食い違うと、
  maintainer surface では移行可能と言いながら metadata 上では不可能、みたいな
  意味の割れ方が起きる。
- なので bootstrap では、`auto-migratable` と `review-migratable` は
  `migration_available = true`、`blocked` は `false` でなければ
  `validate-artifact` が拒否するようにした。

### 2026-03-25: compatibility labels now require matching migration surfaces

- さらに一段締めて、`auto-migratable` なら少なくとも 1 つは automatic action、
  `review-migratable` なら proposed action か review site、
  `blocked` なら automatic / proposed action を持てない、という対応も
  loader で強制するようにした。
- これで compatibility label がただの説明文ではなく、release artifact の
  実際の migration surface と結びついた contract になった。

### 2026-03-25: review-tracked surfaces must be executable too

- その延長で、blocked / proposed action や review site の id も
  bootstrap runtime が本当に進捗追跡できるものだけに制限した。
- ここを許すと artifact は正しそうに見えても、実際には `pending-manual` や
  `pending-review` のまま永遠に解決不能な surface を作れてしまうので、
  loader で先に拒否する方が maintenance substrate として正しい。

### 2026-03-26: runtime surface ids are now bound to specific entities

- known な bootstrap action / review-site id でも、別 entity に付け替えられると
  progress tracking が見ている対象と resolution hint が指す対象がずれてしまう。
- そこを塞いで、runtime surface id は bootstrap が想定する entity binding と
  一致していなければ `validate-artifact` が拒否するようにした。

### 2026-03-26: runtime surface metadata is now fixed too

- さらにその先で、known な bootstrap action id が期待する `layer` と、
  review site が期待する candidate set まで contract として固定した。
- つまり runtime surface は id だけでなく、「どの層で動くか」「どの選択肢を出すか」
  まで bootstrap runtime と一致していなければならない。

### 2026-03-26: known runtime action ids now pin their rule ids too

- 最後に残っていた意味の割れ方として、known な action id が同じ entity / layer を
  指したまま `rule_id` だけ差し替わる余地があった。
- そこも塞いで、bootstrap runtime が知っている action id は期待された
  migration rule と一致していなければ `validate-artifact` が拒否するようにした。

### 2026-03-26: entity compatibility dropped a dead behavior-regression flag

- `entity-compatibility` JSON には `requires_behavior_regression` があったけど、
  現行の validation vocabulary ではその値を true にできる経路がなく、
  maintainer surface 上のほぼ死んだフラグになっていた。
- なので schema / implementation / draft からその field を落として、
  bootstrap で本当に表現できる validation 情報だけを出すようにした。

### 2026-03-26: entity compatibility no longer emits always-empty arrays

- 同じ流れで、`entity-compatibility` に常に空配列として出ていた
  `required_tests` / `required_benchmarks` / `ambiguities` も落とした。
- 今の bootstrap で実際に持っていない粒度の情報を、空であることで
  「そこに概念はある」かのように見せるのはノイズなので、 surface を薄くした。

### 2026-03-27: entity compatibility now carries the real release contract

- `migrate explain` / `entity-compatibility` は前まで compatibility と coarse な
  validation booleans しか返していなかったけど、そこに
  `entity_kind` / `preservation_claim` / `preserved_invariants` /
  `new_obligations` / validation details まで載せた。
- これで maintainer は full な `impact-summary` へ飛ばなくても、一つの entity の
  release contract をかなり直接に読めるようになった。

### 2026-03-27: release index now shows compatibility and action-mode shape

- `query release-index` は pair の存在一覧だけでは薄かったので、各 pair に
  `compatibility_summary` と `action_mode_summary` を追加した。
- これで index 自体を見ただけで、その release pair が
  fully-automatic なのか review-heavy なのか blocked を含むのかが
  すぐ分かるようになった。

### 2026-03-27: release summaries now show transition shape at a glance

- その次の整理として、`query release-index` と `query release-pair` の summary に
  `entity_kind_summary` / `action_layer_summary` /
  `preservation_claim_summary` / `validation_requirement_summary` も足した。
- これで maintainer は full artifact の arrays を読む前に、その transition が
  syntax 寄りか workspace 寄りか、source rewrite 主体か manifest 更新主体か、
  どれくらい contract-preserving かを即座に掴める。

### 2026-03-27: impact summary now preserves the release contract too

- さらに `query impact` は maintainer metadata を厚く返す反面、release contract の
  基本情報を一部落としていたので、そこも揃えた。
- `entity_kind` / `migration_available` / `replacement_entity_ids` /
  `preserved_invariants` / `new_obligations` / `rule_ids` /
  `preservation_claim` / `notes` を `impact-summary` にも出すようにして、
  one-shot で entity impact と migration semantics を読める surface にした。

### 2026-03-27: release gate now embeds pair shape too

- workspace の readiness を見る `query release-gate` も、それ単体では release pair の
  形が見えず、別に `query release-pair` を叩かないと burden 感が掴めなかった。
- なので gate response に `transition_summary` を埋めて、対象 workspace の状態と
  release pair 側の shape summary を一つの query で見られるようにした。

### 2026-03-27: validation output now speaks the same summary vocabulary

- `query release-pair` だけ summary が厚くても、`release validate-artifact` と
  `release validate-index` が別 shape だと maintainer loop の JSON surface が
  ねじれてしまう。
- なので validator output にも同じ `summary` object を載せて、
  query path と validation path が同じ transition-shape vocabulary を
  共有するようにした。

</INSTRUCTIONS>
