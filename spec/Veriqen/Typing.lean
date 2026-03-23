namespace Veriqen

open Veriqen

abbrev Ctx := List (String × Ty)

axiom HasType : Ctx -> Expr -> Ty -> Prop

axiom preservation_placeholder : Prop
axiom progress_placeholder : Prop

end Veriqen
