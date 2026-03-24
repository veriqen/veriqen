# Veriqen Performance Envelope Draft

## 1. Purpose

`Veriqen` should not treat AI maintainability as an excuse for a slow toolchain.

The project needs two practical performance properties:

- a fast enough edit-build-check loop to stay credible against Go-like compilation speed,
- and native execution speed that is strong enough for real tooling and systems work.

This document defines the intended envelope and, just as importantly, what `Veriqen`
should **not** optimize for by default.

## 2. Core stance

### 2.1 Native by default

`Veriqen` should ultimately compile to native code by default.

That already gives it a useful baseline advantage over many JIT-first ecosystems in
startup behavior, deployment shape, and predictable operational cost.

### 2.2 Minimal optimization by default

The default native profile should favor **fast compilation** with only minimal
optimization.

This is deliberate.

`Veriqen` does not need to posture as "Rust without GC".
It may use a GC if that leads to a better overall language and implementation.

What it cannot afford is a default build pipeline that becomes slow enough to lose the
inner-loop comparison against Go-like toolchains.

### 2.3 Heavier optimization must be opt-in

More expensive optimization passes should exist only when their cost is justified.

That implies at least two practical profiles in the long run:

- a default fast-native profile for ordinary development, maintenance loops, CI checks,
  and migration validation,
- a heavier optimization profile for cases where runtime improvements justify additional
  compile cost.

The optimized profile must not silently become the default tax on all builds.

## 3. Why this matters for Veriqen specifically

`Veriqen` is trying to win on maintenance economics.

That makes compile latency unusually important:

- AI maintainers will issue many small check/build/query cycles,
- migration and validation loops must stay cheap,
- and large numbers of worker agents amplify toolchain latency just as much as they
  amplify implementation throughput.

If the toolchain is slow, the maintenance substrate becomes self-defeating.

## 4. Envelope dimensions

The project should track four dimensions separately.

### 4.1 Default-profile compile latency

Measure the latency of the default native profile for:

- check-only loops,
- debug/development builds,
- and small release-style builds without aggressive optimization.

This is the primary budget.

### 4.2 Optimized-profile compile latency

Measure the heavier optimization profile separately.

This number matters, but it is not the number that should dominate daily maintenance
economics.

### 4.3 Default-profile runtime

Measure startup, steady-state throughput, and memory behavior for the default native
profile.

The goal is not "world-best runtime at any cost".
The goal is "already strong enough to beat many JIT-first defaults while keeping compile
cost low".

### 4.4 Optimized-profile runtime

Measure whether the heavier optimization profile actually earns its compile-time cost.

If optimized builds do not deliver meaningful wins, that profile should be simplified or
removed.

## 5. Budget philosophy

At bootstrap stage, exact numeric budgets are premature.

But the policy should already be explicit:

- default profile latency is the sacred budget,
- runtime performance matters, but not at the price of turning every build into a slow
  optimization job,
- and optimization debt must be paid by opt-in profiles before it is charged to everyone.

## 6. Measurement policy

`Veriqen` should eventually maintain a benchmark suite with:

- small CLI/tool workloads,
- medium-sized multi-module compile workloads,
- migration-heavy maintenance loops,
- and runtime-focused workloads that are representative of likely early adopters.

Each benchmark report should record:

- hardware class,
- toolchain version,
- profile (`default-native`, `optimized-native`, etc.),
- compile latency,
- runtime metrics,
- and whether the result is being compared to a previous Veriqen release.

## 7. Maintainer-facing implications

The performance envelope must be queryable by AI maintainers.

At minimum, the maintainer surface should expose:

- the compile-latency budget entity,
- the runtime envelope entity,
- validations for compile latency and runtime envelope checks,
- and the benchmark pass contract that produces these measurements.

The bootstrap repository now also exposes a first machine-readable benchmark entrypoint:

```bash
./veriqen benchmark envelope --format json
./veriqen benchmark compare --baseline baseline-performance.json --format json
./veriqen benchmark gate --baseline baseline-performance.json --profile default --format json
```

This currently measures the bootstrap interpreter/checker pipeline rather than a native
backend, but it already establishes the reporting shape that later native profiles should
reuse.

`compare` and `gate` exist so that performance regressions can become an explicit
maintenance input instead of being buried in ad hoc benchmark notes.

This turns "performance matters" from a vague aspiration into maintenance-visible policy.

## 8. Immediate bootstrap stance

For the current project direction:

- native code generation is still future work,
- but the constitutional performance stance is already fixed,
- default native compilation should be fast-first,
- heavier optimization should be opt-in,
- and GC remains acceptable if the total engineering tradeoff is good.

## 9. Open questions

1. Which reference hardware classes should define the first official latency budgets?
2. Should the default profile optimize only for compile speed, or also include a very
   small set of cheap runtime wins?
3. At what point should benchmark regressions become release-blocking rather than purely
   advisory?
