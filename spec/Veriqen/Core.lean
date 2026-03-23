namespace Veriqen

inductive Ty where
  | int
  | bool
  | unit
  | named : String -> List Ty -> Ty

inductive Expr where
  | int : Int -> Expr
  | bool : Bool -> Expr
  | unit : Expr
  | var : String -> Expr

end Veriqen
