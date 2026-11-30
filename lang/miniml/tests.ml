open Evaluation
open CS51Utils.Absbook
open Printf
open Env

(* parse a string into an expr *)
let str_to_exp (str : string) : Expr.expr =
  Miniml_parse.input Miniml_lex.token (Lexing.from_string str)

let eval_str (eval : eval) (s : string) =
  match eval (str_to_exp s) (empty ()) with
  | Val e -> e
  | Closure (e, _) -> e

let failures = ref 0

let unit_test (condition : bool) : string -> unit =
  if not condition then incr failures;
  unit_test condition

let test eval (exp: string) (expected: Expr.expr) : string -> unit =
  unit_test (eval_str eval (exp ^ ";;") = expected)

let fails_with (f : unit -> 'a) (msg : string) : bool =
  try ignore (f ()) ; false
  with
  | Eval_error m -> m = msg
  | _ -> false

let fails_with_test eval (exp: string) (msg: string) : string -> unit =
  fails_with (fun () -> eval_str eval (exp ^ ";;")) msg |> unit_test

let free_vars_test (exp: string) (vars: string list) (name: string) : unit =
  let open Expr in unit_test (same_vars (free_vars (str_to_exp (exp ^ ";;")))
                       (vars_of_list vars)) ("free_vars " ^ name)

let abstract_test (exp: string) (expected: string) (name: string) : unit =
  let open Expr in
  unit_test (str_to_exp (exp ^ ";;") |> exp_to_abstract_string = expected)
                       ("abstract " ^ name)

let subst_test id repl (exp: string) (expected: Expr.expr) name : unit =
  let open Expr in unit_test (subst id repl (exp ^ ";;" |> str_to_exp)
                        = expected) ("subst " ^ name)

let round_trip (e : Expr.expr) : bool =
  Expr.exp_to_concrete_string e ^ ";;" |> str_to_exp = e

let round_trip_test (e : Expr.expr) : unit =
  unit_test (round_trip e) ("round trip " ^ Expr.exp_to_concrete_string e)

let () =
  (* free_vars *)
  free_vars_test "fun x -> x + y" ["y"] "fun" ;
  free_vars_test "let x = 5 in fun z -> x + y" ["y"] "let + fun 1" ;
  free_vars_test "let x = fun y -> x in x" ["x"] "let + fun 2" ;
  free_vars_test "let x = 3 in let y = x in f x y" ["f"] "let x2 1" ;
  free_vars_test "let x = x in let y = x in f x y" ["f"; "x"] "let x2 2" ;
  free_vars_test "let x = y in let y = x in f x y" ["f"; "y"] "let x2 3" ;
  free_vars_test "let rec x = x in x" [] "let rec x" ;
  (* subst *)
  subst_test "x" (Int 3) "x + 1" (Binop (Plus, Int 3, Int 1)) "add" ;
  subst_test "y" (Var "x") "fun x -> x + y"
                       (Fun ("var1", Binop(Plus, Var "var1", Var "x")))
                       "variable capture" ;
  subst_test "x" (Int 3) "fun x -> x" (Fun ("x", Var "x")) "unchanged bound" ;
  (* exp_to_concrete_string *)
  Unop (Negate, Unop (Negate, Var "x")) |> round_trip_test ;
  Binop (Times, Binop (Plus, Int 1, Int 2), Int 3) |> round_trip_test ;
  Binop (Minus, Int 1, Binop (Minus, Int 2, Int 3)) |> round_trip_test ;
  App (Var "f", Binop (Minus, Var "n", Int 1)) |> round_trip_test ;
  App (Fun ("x", Var "x"), Int 3) |> round_trip_test ;
  Binop (Plus, Conditional (Var "b", Int 1, Int 2), Int 1) |> round_trip_test ;
  Unop (Negate, Binop (Plus, Var "a", Var "b")) |> round_trip_test ;
  (* exp_to_abstract_string *)
  abstract_test "3" "Int(3)" "int" ;
  abstract_test "3 4" "App(Int(3), Int(4))" "int appl" ;
  abstract_test "let f = fun x -> x in f f 3"
                       "Let(f, Fun(x, Var(x)), App(App(Var(f), Var(f)), Int(3)))"
                       "huge let" ;
  abstract_test "let rec f = fun x -> if x = 0 then 1 else x * f (x - 1) in f 4"
                       "Letrec(f, Fun(x, Conditional(Binop(Equals, Var(x), Int(0)), Int(1), Binop(Times, Var(x), App(Var(f), Binop(Minus, Var(x), Int(1)))))), App(Var(f), Int(4)))"
                       "huger let" ;
  (* env *)
  let env = empty () |> ref in
  unit_test (fails_with (fun () -> lookup !env "x") "unbound variable x")
                       "env lookup fail" ;
  unit_test (env := Val (Int 3) |> ref |> extend !env "x" ;
                       lookup !env "x" = Val (Int 3)) "env extend" ;
  unit_test (env := Val (Int 5) |> ref |> extend !env "x" ;
                       lookup !env "x" = Val (Int 5)) "env shadow" ;
  (* eval *)
  [eval_s, "eval_s"; eval_d, "eval_d"; eval_l, "eval_l"]
  |> List.iter (fun (eval, tag) ->
    let fails_with_test (exp: string) (msg: string) (name: string) : unit =
      fails_with_test eval exp msg (tag ^ " " ^ name)
    in
    let test (exp: string) (expected: Expr.expr) (name: string) : unit = 
      test eval exp expected (tag ^ " " ^ name)
    in
    test "3" (Int 3) "basic num" ;
    test "false" (Bool false) "basic bool" ;
    test "~-3" (Int (-3)) "basic negation" ;
    test "if true then ~-34 + 44 else 15" (Int (10)) "basic conditional" ;
    test "let x = 3 in x * 2" (Int 6) "basic let" ;
    test "let rec f = fun n -> if n = 0 then 1 else n * f (n - 1) in f 5"
                       (Int 120) "factorial" ;
    fails_with_test "y" "unbound variable y" "unbound var" ;
    fails_with_test "~-false" "bad argument for unop" "bad negate" ;
    fails_with_test "3 < false" "bad argument(s) for binop" "bad compare" ;
  ) ;
  let scoping = "let x = 1 in let f = fun y -> x + y in let x = 10 in f 0" in
  test eval_s scoping (Int 1) "eval_s scoping" ;
  test eval_d scoping (Int 10) "eval_d scoping" ;
  test eval_l scoping (Int 1) "eval_l scoping" ;
  let bad_recursion = "let x = 5 in let rec x = x in x" in
  fails_with_test eval_s bad_recursion "unbound variable x"
                       "eval_s bad recursion" ;
  test eval_d bad_recursion (Int 5) "eval_d bad recursion" ;
  fails_with_test eval_l bad_recursion "variable x used before definition"
                       "eval_l bad recursion" ;
;;

(* exit w/ nonzero if any test failed *)
let () =
  if !failures > 0 then begin
    eprintf "%d test(s) FAILED\n" !failures;
    exit 1
  end
