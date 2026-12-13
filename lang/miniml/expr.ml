(* MiniML -- Expressions *)

(*......................................................................
  Abstract syntax of MiniML expressions 
 *)

type unop =
  | Negate
  | Not
  | StringLength
  | IntOfString
  | StringOfInt
;;

let abst_string_of_unop : unop -> string =
  function
  | Negate -> "Negate"
  | Not -> "Not"
  | StringLength -> "StringLength"
  | IntOfString -> "IntOfString"
  | StringOfInt -> "StringOfInt"
;;

let string_of_unop : unop -> string =
  function
  | Negate -> "~-"
  | Not -> "!"
  | StringLength -> "string_length "
  | IntOfString -> "int_of_string "
  | StringOfInt -> "string_of_int "
;;

type binop =
  | Plus
  | Minus
  | Times
  | Equals
  | NotEquals
  | LessThan
  | LessThanEquals
  | GreaterThan
  | GreaterThanEquals
  | And
  | Or
  | Concat
;;

let abst_string_of_binop : binop -> string =
  function
  | Plus -> "Plus"
  | Minus -> "Minus"
  | Times -> "Times"
  | Equals -> "Equals"
  | NotEquals -> "NotEquals"
  | LessThan -> "LessThan"
  | LessThanEquals -> "LessThanEquals"
  | GreaterThan -> "GreaterThan"
  | GreaterThanEquals -> "GreaterThanEquals"
  | And -> "And"
  | Or -> "Or"
  | Concat -> "Concat"
;;

let string_of_binop : binop -> string =
  function
  | Plus -> "+"
  | Minus -> "-"
  | Times -> "*"
  | Equals -> "="
  | NotEquals -> "<>"
  | LessThan -> "<"
  | LessThanEquals -> "<="
  | GreaterThan -> ">"
  | GreaterThanEquals -> ">="
  | And -> "&&"
  | Or -> "||"
  | Concat -> "^"
;;

type varid = string ;;

type expr =
  | Var of varid                         (* variables *)
  | Int of int                           (* integers *)
  | Bool of bool                         (* booleans *)
  | String of string                     (* string *)
  | Unop of unop * expr                  (* unary operators *)
  | Binop of binop * expr * expr         (* binary operators *)
  | Conditional of expr * expr * expr    (* if then else *)
  | Fun of varid * expr                  (* function definitions *)
  | Let of varid * expr * expr           (* local naming *)
  | Letrec of varid * expr * expr        (* recursive local naming *)
  | Raise                                (* exceptions *)
  | Unassigned                           (* (temporarily) unassigned *)
  | App of expr * expr                   (* function applications *)
  | Unit                                 (* unit value *)
;;

let type_name : expr -> string =
  function
  | Int _ -> "int"
  | Bool _ -> "bool"
  | String _ -> "string"
  | Unit -> "unit"
  | Fun _ -> "fun"
  | _ -> "value"

let binop_error (binop : binop) (e1 : expr) (e2 : expr) : string =
  Printf.sprintf "%s cannot be applied to %s and %s"
    (string_of_binop binop) (type_name e1) (type_name e2)

let unop_error (unop : unop) (e : expr) : string =
  Printf.sprintf "%s cannot be applied to %s"
    (string_of_unop unop |> String.trim) (type_name e)

(*......................................................................
  Manipulation of variable names (varids) and sets of them
 *)

(* varidset -- Sets of varids *)
module SS = Set.Make (struct
                       type t = varid
                       let compare = String.compare
                     end ) ;;

type varidset = SS.t ;;

(* same_vars varids1 varids2 -- Tests to see if two `varid` sets have
   the same elements (for testing purposes) *)
let same_vars : varidset -> varidset -> bool =
  SS.equal;;

(* vars_of_list varids -- Generates a set of variable names from a
   list of `varid`s (for testing purposes) *)
let vars_of_list : string list -> varidset =
  SS.of_list ;;

(* free_vars exp -- Returns the set of `varid`s corresponding to free
   variables in `exp` *)
let free_vars : expr -> varidset = let open SS in
  let set = empty in
  let rec free_vars_given (unbound : varidset) (bound : varidset) : expr -> varidset =
    let pass ?(bound : varidset = bound) : expr -> varidset = free_vars_given unbound bound in
    function
    | Int _ | Bool _ | String _ | Raise | Unassigned | Unit -> unbound
    | Var id -> if mem id bound then unbound else add id unbound
    | Unop (_u, e) -> pass e
    | Binop (_b, e1, e2) -> pass e1 |> union (pass e2)
    | Conditional (cond, et, ef) -> pass et |> union (pass ef) |> union (pass cond)
    | Fun (id, e) -> pass ~bound:(add id bound) e
    | Let (id, ev, e) -> pass ev |> union (pass ~bound:(add id bound) e)
    | Letrec (id, ev, e) -> pass ~bound:(add id bound) ev |> union (pass ~bound:(add id bound) e)
    | App (ef, ea) -> pass ef |> union (pass ea)
  in free_vars_given set empty
;;

(* new_varname () -- Returns a freshly minted `varid` with prefix
   "var" and a running counter a la `gensym`. Assumes no other
   variable names use the prefix "var". (Otherwise, they might
   accidentally be the same as a generated variable name.) *)
let new_varname : unit -> varid =
  let gensym = ref 0 in
  fun () -> incr gensym ; "var" ^ string_of_int !gensym
;;

(*......................................................................
  Substitution

  Substitution of expressions for free occurrences of variables is the
  cornerstone of the substitution model for functional programming
  semantics.
 *)

(* subst var_name repl exp -- Return the expression `exp` with `repl`
   substituted for free occurrences of `var_name`, avoiding variable
   capture *)
let rec subst (var_name : varid) (repl : expr) (exp : expr) : expr =
  let pass : expr -> expr = subst var_name repl in
  match exp with
  | Int _ | Bool _ | String _ | Raise | Unassigned | Unit -> exp
  | Var id -> if var_name = id then repl else Var id
  | Unop (u, e) -> Unop (u, pass e)
  | Binop (b, e1, e2) -> Binop (b, pass e1, pass e2)
  | Conditional (cond, et, ef) -> Conditional (pass cond, pass et, pass ef)
  | Fun (id, e) ->
    if var_name = id then exp
    else if free_vars repl |> SS.mem id |> not then Fun (id, pass e)
    else let v = new_varname () in Fun (v, subst id (Var v) e |> pass)
  | Let (id, ev, e) ->
    if var_name = id then Let (id, pass ev, e)
    else if free_vars repl |> SS.mem id |> not then Let (id, pass ev, pass e)
    else let v = new_varname () in Let (v, pass ev, subst id (Var v) e |> pass)
  | Letrec (id, ev, e) ->
    if var_name = id then exp
    else if free_vars repl |> SS.mem id |> not
      then Letrec (id, pass ev, pass e)
    else let v = new_varname () in
      Letrec (v, subst id (Var v) ev |> pass, subst id (Var v) e |> pass)
  | App (ef, ea) -> App (pass ef, pass ea)
;;

(*......................................................................
  String representations of expressions
 *)

(** Precedence values from miniml_parse *)
let prec : expr -> int =
  function
  | Let _ | Letrec _ | Fun _ | Conditional _ -> 0
  | Binop (Or, _, _) -> 1
  | Binop (And, _, _) -> 2
  | Binop ((Equals | NotEquals | LessThan | LessThanEquals
                | GreaterThan | GreaterThanEquals), _, _) -> 3
  | Binop (Concat, _, _) -> 4
  | Binop ((Plus | Minus), _, _) -> 5
  | Binop (Times, _, _) -> 6
  | Unop ((StringLength | IntOfString | StringOfInt), _) -> 8
  | Unop _ -> 7
  | Int n when n < 0 -> 7
  | App _ -> 8
  | Var _ | Int _ | Bool _ | String _ | Raise | Unassigned | Unit -> 9

(** Binop associativity *)
let right_assoc : binop -> bool =
  function
  | Concat | And | Or -> true
  | _ -> false

(* exp_to_concrete_string exp -- Returns a string representation of
   the concrete syntax of the expression `exp` *)
let exp_to_concrete_string (exp : expr) : string =
  let buf = Buffer.create 64 in
  let add = Buffer.add_string buf in
  let rec aux (ctx : int) (e : expr) : unit =
    let p = prec e in
    let parens = p < ctx in
    if parens then add "(" ;
    (
      match e with
      | Var id -> add id
      | Int n when n < 0 -> "~-" ^ string_of_int (~-n) |> add
      | Int n -> string_of_int n |> add
      | Bool b -> string_of_bool b |> add
      | String s -> Printf.sprintf "%S" s |> add
      | Raise -> add "raise"
      | Unassigned -> add "unassigned"
      | Unop (u, e1) ->
        string_of_unop u |> add ;
        (* function-like unops take an application argument *)
        aux (if p = 8 then 9 else 8) e1
      | Binop (b, e1, e2) ->
        let lctx, rctx = if right_assoc b then p + 1, p else p, p + 1 in
        aux lctx e1 ;
        " " ^ string_of_binop b ^ " " |> add ;
        aux rctx e2
      | App (ef, ea) -> aux 8 ef ; add " " ; aux 9 ea
      | Conditional (cond, et, ef) ->
        add "if " ; aux 0 cond ; add " then " ; aux 0 et ; add " else " ; aux 0 ef
      | Fun (id, e) -> "fun " ^ id ^ " -> " |> add ; aux 0 e
      | Let (id, ev, e) ->
        "let " ^ id ^ " = " |> add ; aux 0 ev ; add " in " ; aux 0 e
      | Letrec (id, ev, e) ->
        "let rec " ^ id ^ " = " |> add ; aux 0 ev ; add " in " ; aux 0 e
      | Unit -> "()" |> add
    ) ;
    if parens then add ")"
  in aux 0 exp ; Buffer.contents buf
;;

(* exp_to_abstract_string exp -- Return a string representation of the
   abstract syntax of the expression `exp` *)
let rec exp_to_abstract_string : expr -> string =
  function
  | Var id -> "Var(" ^ id ^ ")"
  | Int n -> "Int(" ^ string_of_int n ^ ")"
  | Bool b -> "Bool(" ^ string_of_bool b ^ ")"
  | String s -> Printf.sprintf "String(%S)" s
  | Unop (u, e) -> "Unop(" ^ abst_string_of_unop u ^ ", " ^ exp_to_abstract_string e ^ ")"
  | Binop (b, e1, e2) ->
    "Binop(" ^ abst_string_of_binop b ^ ", " ^ exp_to_abstract_string e1 ^ ", " ^ exp_to_abstract_string e2 ^ ")"
  | Conditional (cond, et, ef) ->
    "Conditional(" ^ exp_to_abstract_string cond ^ ", " ^ exp_to_abstract_string et ^ ", " ^ exp_to_abstract_string ef ^ ")"
  | Fun (id, e) -> "Fun(" ^ id ^ ", " ^ exp_to_abstract_string e ^ ")"
  | Let (id, ev, e) ->
    "Let(" ^ id ^ ", " ^ exp_to_abstract_string ev ^ ", " ^ exp_to_abstract_string e ^ ")"
  | Letrec (id, ev, e) ->
    "Letrec(" ^ id ^ ", " ^ exp_to_abstract_string ev ^ ", " ^ exp_to_abstract_string e ^ ")"
  | Raise -> "Raise"
  | Unassigned -> "Unassigned"
  | App (ef, ea) -> "App(" ^ exp_to_abstract_string ef ^ ", " ^ exp_to_abstract_string ea ^ ")"
  | Unit -> "Unit"
;;
