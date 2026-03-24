# Veriqen Syntax Distinctiveness Draft

## 1. Purpose

`Veriqen` should remain recognizable to humans who know Scala-family languages.

It should **not** become textually close enough to Scala that AI maintainers or code
generation models silently drift into Scala syntax, Scala libraries, or Scala semantics.

The syntax policy therefore has two simultaneous goals:

- preserve enough familiarity to keep human onboarding cheap,
- preserve enough distinctiveness to keep model-side confusion cheap.

This document treats model recognizability as a first-class surface-syntax requirement.

## 2. Design principle

The target is not "novel syntax".
The target is "familiar, but unmistakable".

`Veriqen` should stay in the neighborhood of Scala and Kotlin while avoiding the failure
mode of becoming "Scala in costume".

## 3. What Veriqen should keep from the Scala family

The following are worth retaining because they help both humans and models transfer useful
structure:

- explicit keyword-led function declarations with named parameters and return types,
- `enum` plus `case` for algebraic data declarations,
- `match` for pattern-based branching,
- square-bracket generic parameters such as `Option[A]`,
- expression-oriented blocks,
- and infix arithmetic on primitive values.

These are not liabilities by themselves.
They become liabilities only when paired with too many other Scala-identical cues.

## 4. What Veriqen should intentionally keep distinct

### 4.1 Function body shape

Canonical Veriqen definitions should use `fn` plus brace-bodied forms:

```veri
fn main(): Int {
  42
}
```

This should remain the preferred shape; legacy surface `def` forms should be treated as
obsolete rather than as equal-status alternatives.

The choice of `fn` is deliberate:

- it avoids the strongest Scala cue (`def`),
- it avoids the strongest Kotlin cue (`fun`),
- and it still stays distinguishable from Rust because Veriqen keeps explicit
  `effects [...]`, Scala-family `enum`/`case`, and other non-Rust surface markers.

### 4.2 Explicit effect marker

Effect clauses should remain visibly Veriqen:

```veri
fn main(): Int effects [Io] {
  42
}
```

The `effects [...]` marker should stay explicit and canonical.

### 4.3 No significance hidden in indentation

Veriqen should continue to require braces rather than relying on Scala-style optional or
indentation-driven structure.

### 4.4 Direct module loading should stay visible

Bootstrap Veriqen module loading should use explicit `use <module>` declarations:

```veri
use helper
```

This is intentionally not Scala-style `import`.

The choice is deliberate:

- it keeps module dependencies obvious to both humans and models,
- it avoids triggering Scala-specific import completion habits too early,
- and it keeps the bootstrap module system small enough for deterministic migration and
  inspection tooling.

### 4.5 Avoid Scala-only advanced cues

Until there is a strong reason otherwise, Veriqen should avoid introducing surface forms
that immediately trigger Scala-specific completions, such as:

- `given`,
- `using`,
- `implicit`,
- `derives`,
- optional `end` markers,
- or multiple equivalent definition-body spellings.

### 4.6 Do not be Kotlin either

The same policy applies in the Kotlin direction.
Veriqen should not drift into `fun`, `when`, `data class`, or Kotlin-specific punctuation
patterns merely to look familiar.

## 5. Always-on markers

Veriqen should preserve a small set of always-on markers that are present often enough for
models to anchor on them quickly:

- `.veri` source extension,
- `fn`-based declarations,
- explicit `use` declarations for sibling modules,
- explicit `effects [...]`,
- and canonical examples that consistently use these forms.

These markers are more important than adding rare signature flourishes.
A model needs repeated local evidence, not a one-time branding trick.

## 6. Canonicality policy

For each major surface construct, Veriqen should prefer one canonical spelling.

Why:

- smaller models follow one style more reliably than many styles,
- migration is easier when the target form is singular,
- formatter and auto-repair tools become simpler,
- and retrieval examples reinforce one pattern instead of diffusing probability mass.

Bootstrap compatibility forms may exist, but they should be described as:

- compatibility forms,
- migration inputs,
- or temporary bootstrap concessions,

not as equal-status syntax variants.

## 7. Semantic honesty rule

Veriqen should avoid syntax that is textually identical to Scala while carrying meaning
that would surprise a Scala user or a Scala-primed model.

In short:

> if a construct looks like Scala, its behavior should either be very close to Scala or be
> deliberately renamed or reshaped.

This avoids "familiar but semantically false friend" traps.

## 8. Operational implications for AI maintenance

Syntax distinctiveness is not only a language-design issue.
It directly affects maintenance economics.

If models confuse Veriqen with Scala, they are more likely to:

- introduce foreign syntax during refactors,
- assume the wrong library surface,
- produce invalid migrations,
- or misclassify parse/type failures.

That raises maintainer cost.

Therefore, surface syntax should be judged partly by whether it lowers foreign-language
bleed in automated maintenance loops.

## 9. Immediate bootstrap stance

For the current bootstrap:

- `fn` is the canonical and accepted function keyword,
- `use` is the canonical direct-import keyword,
- `effects [...]` is canonical,
- the legacy `effect [...]` keyword is a migration target,
- and legacy surface `def` forms are rejected rather than tolerated.

## 10. Open questions

1. Should Veriqen eventually add an automatic migration path from legacy `def` syntax, or
   keep rejection-only behavior until such a rule exists?
2. Which future module/import syntax best preserves recognizability without drifting into
   Scala-specific habits?
3. Should canonical formatting be enforced before larger source migrations are introduced?
