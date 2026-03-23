namespace Veriqen

abbrev EffectSet := List String

axiom HasEffects : String -> EffectSet -> Prop
axiom effect_soundness_placeholder : Prop

end Veriqen
