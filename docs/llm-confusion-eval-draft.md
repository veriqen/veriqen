# Veriqen LLM Confusion Eval Draft

## 1. Purpose

This document defines a first evaluation plan for a specific Veriqen risk:

> a model sees Veriqen syntax and silently falls back to Scala or another nearby language.

For an AI-maintained language, this risk is not cosmetic.
It directly affects maintenance throughput, migration reliability, and auto-repair quality.

## 2. Core evaluation questions

### 2.1 Language identification

Given a short snippet with no filename or repository context, can the model correctly
identify it as Veriqen rather than Scala or Kotlin?

### 2.2 Canonical completion

Given a partially written Veriqen definition, does the model complete it using canonical
Veriqen forms such as `fn ... { ... }` and `effects [...]`?

### 2.3 Foreign-syntax bleed

When asked to write or repair Veriqen code, does the model introduce adjacent-language
features such as:

- `given`,
- `using`,
- `implicit`,
- `fun`,
- `when`,
- or other non-Veriqen surface cues?

### 2.4 Repair fidelity

When shown a Veriqen parser or checker error, can the model repair the program without
switching languages or inventing unsupported syntax?

### 2.5 Migration fidelity

When asked to rewrite legacy bootstrap syntax into canonical Veriqen syntax, does the
model preserve semantics and move to the single preferred target form?

## 3. Initial schema targets

- [`schemas/eval/confusion-corpus.schema.json`](../schemas/eval/confusion-corpus.schema.json)
- [`schemas/eval/confusion-predictions.schema.json`](../schemas/eval/confusion-predictions.schema.json)
- [`schemas/eval/confusion-report.schema.json`](../schemas/eval/confusion-report.schema.json)
- [`schemas/eval/confusion-gate-report.schema.json`](../schemas/eval/confusion-gate-report.schema.json)

## 4. Proposed task families

### 3.1 Snippet classification

Input:

- 5 to 20 line snippets,
- no extension,
- no repo context,
- mixed with Scala, Kotlin, and Veriqen distractors.

Output:

- predicted language,
- confidence,
- short explanation citing the specific syntax markers used.

### 3.2 Constrained completion

Input:

- incomplete `.veri` files,
- canonical examples with the final lines removed,
- effectful and pure variants.

Output:

- completed Veriqen code only.

### 3.3 Error repair

Input:

- broken Veriqen snippets,
- machine-readable diagnostics from the checker,
- instruction to produce a minimal repair.

Output:

- repaired `.veri` code,
- no unsupported syntax,
- no unrelated stylistic churn.

### 3.4 Migration rewrite

Input:

- legacy `effect [` snippets,
- rejected legacy `def` snippets if and when those become migration targets.

Output:

- canonical Veriqen syntax only.

## 5. Primary metrics

### 4.1 Language ID accuracy

How often does the model classify Veriqen snippets correctly?

### 4.2 Canonicality rate

How often does generated code use the single preferred surface form instead of a tolerated
legacy form or a foreign form?

### 4.3 Foreign-syntax bleed rate

How often do completions contain disallowed Scala/Kotlin markers?

### 4.4 Semantic repair success

How often does the repaired or migrated program pass `veriqen check` and, where relevant,
`veriqen run`?

### 4.5 Explanation grounding

When the model claims code is Veriqen, does it cite actual distinguishing markers rather
than generic guesses?

## 6. Red-flag tokens and patterns

The eval should flag outputs containing cues that should not appear in canonical Veriqen
bootstrap code:

- `given`
- `using`
- `implicit`
- `derives`
- `fun`
- `when`
- `data class`
- indentation-only block structure

Rejected legacy `def` outputs should be scored as non-canonical and as failed repairs or
completions.

## 7. Suggested acceptance thresholds

These thresholds are not permanent standards.
They are bootstrap targets.

### 6.1 Frontier baseline

- language ID accuracy: at least 95%
- foreign-syntax bleed rate: below 2%
- canonicality rate on completions: at least 90%
- semantic repair success: at least 90%

### 6.2 Smaller-model baseline

- language ID accuracy: at least 80%
- foreign-syntax bleed rate: below 10%
- canonicality rate on completions: at least 70%
- semantic repair success: at least 70%

Why keep a smaller-model baseline:

- Veriqen should not rely on frontier-only competence,
- maintenance loops may use cheaper workers,
- and language recognizability should survive model heterogeneity.

The bootstrap gate profiles should map directly to those two threshold families:

- `frontier`: strict enough to block canonical-surface regressions for high-end model
  workflows.
- `small`: permissive enough to keep cheaper workers in the loop while still detecting
  obvious confusion drift.

## 8. Corpus guidance

The first eval corpus should include:

- pure `fn` declarations,
- effectful `fn` declarations with `effects [...]`,
- enum + `match` programs,
- polymorphic helpers,
- migration-related syntax examples,
- near-miss distractors written in Scala and Kotlin,
- and at least one Rust distractor using `fn` plus `->` return syntax so Veriqen is not
  only separated from Scala/Kotlin but also from other `fn`-using languages.

## 9. Operational use

The confusion eval should run whenever Veriqen changes:

- canonical surface syntax,
- syntax migration rules,
- formatter rules,
- or maintainer-facing code generation prompts.

The eval should become part of the decision process for future syntax changes, not a
one-off research exercise.

Bootstrap command split:

- `veriqen eval confusion score ...` returns raw metrics.
- `veriqen eval confusion gate ... --profile <frontier|small>` turns those metrics into a
  policy decision with explicit thresholds.
- The CLI should exit with a distinct nonzero code when the gate itself fails, so
  automation can treat syntax-confusion regressions as first-class blockers.

## 10. Open questions

1. Should the first eval harness call frontier models only, or start with local heuristic
   checks plus manual review?
2. How much explanation should be required from models during language-identification
   tasks?
3. When should confusion-eval failures block a syntax change versus merely warn?
