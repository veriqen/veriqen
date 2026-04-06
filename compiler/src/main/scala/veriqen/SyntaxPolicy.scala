package veriqen

object SyntaxPolicy:
  val CanonicalFunctionKeyword = "fn"
  val LegacyFunctionKeyword = "def"
  val FunctionKeywordEntityId = "syntax::function-declaration-keyword"
  val LegacyFunctionKeywordEntityId = "syntax::legacy-function-declaration-keyword"
  val RenameFunctionKeywordRuleId = "source.rename-function-keyword"
  val RenameFunctionKeywordActionId = "action::source::rename-function-keyword"
  val FunctionKeywordInvariantId = "parse.function-declaration-keyword-canonical"
  val LegacyFunctionKeywordDiagnosticCode = "parse.legacy-def-keyword"
  val LegacyFunctionKeywordDiagnosticMessage =
    s"Use `$CanonicalFunctionKeyword` instead of `$LegacyFunctionKeyword` for function declarations."

  val CanonicalEffectKeyword = "effects"
  val LegacyEffectKeyword = "effect"
  val CanonicalEffectKeywordEntityId = "syntax::effects-clause-keyword"
  val LegacyEffectKeywordEntityId = "syntax::effect-clause-keyword"
  val RenameEffectKeywordRuleId = "source.rename-effect-keyword"
  val RenameEffectKeywordActionId = "action::source::rename-effect-keyword"
  val EffectKeywordInvariantId = "parse.effect-clause-keyword-canonical"
