open Evaluation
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

let unit_test (condition : bool) (msg : string) : unit =
  if condition then printf "%s passed\n" msg
  else (incr failures ; printf "%s FAILED\n" msg)

let test eval (exp: string) (expected: Expr.expr) : string -> unit =
  unit_test (try eval_str eval (exp ^ ";;") = expected with _ -> false)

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

let raises_test eval (exp : string) (name : string) : unit =
  unit_test (try ignore (eval_str eval (exp ^ ";;")) ; false
             with Eval_exception -> true | _ -> false) name

let parse_fails_test (exp : string) (msg : string) (name : string) : unit =
  unit_test (try ignore (str_to_exp exp) ; false
             with Failure m -> m = msg | _ -> false) ("parse " ^ name)

let () =
  (* free_vars *)
  free_vars_test "fun x -> x + y" ["y"] "fun" ;
  free_vars_test "let x = 5 in fun z -> x + y" ["y"] "let + fun 1" ;
  free_vars_test "let x = fun y -> x in x" ["x"] "let + fun 2" ;
  free_vars_test "let x = 3 in let y = x in f x y" ["f"] "let x2 1" ;
  free_vars_test "let x = x in let y = x in f x y" ["f"; "x"] "let x2 2" ;
  free_vars_test "let x = y in let y = x in f x y" ["f"; "y"] "let x2 3" ;
  free_vars_test "let rec x = x in x" [] "let rec x" ;
  free_vars_test "if a then ~-b else f c" ["a"; "b"; "f"; "c"] "cond unop app" ;
  (* subst *)
  subst_test "x" (Int 3) "x + 1" (Binop (Plus, Int 3, Int 1)) "add" ;
  subst_test "y" (Var "x") "fun x -> x + y"
                       (Fun ("var1", Binop(Plus, Var "var1", Var "x")))
                       "variable capture" ;
  subst_test "x" (Int 3) "fun x -> x" (Fun ("x", Var "x")) "unchanged bound" ;
  subst_test "x" (Int 1) "let x = x in x" (Let ("x", Int 1, Var "x"))
                       "let shadowed" ;
  unit_test (match Expr.subst "y" (Var "x") (str_to_exp "let x = 1 in x + y;;") with
             | Let (v, Int 1, Binop (Plus, Var v', Var "x")) -> v = v' && v <> "x"
             | _ -> false) "subst let variable capture" ;
  (* exp_to_concrete_string *)
  Unop (Negate, Unop (Negate, Var "x")) |> round_trip_test ;
  Binop (Times, Binop (Plus, Int 1, Int 2), Int 3) |> round_trip_test ;
  Binop (Minus, Int 1, Binop (Minus, Int 2, Int 3)) |> round_trip_test ;
  App (Var "f", Binop (Minus, Var "n", Int 1)) |> round_trip_test ;
  App (Fun ("x", Var "x"), Int 3) |> round_trip_test ;
  Binop (Plus, Conditional (Var "b", Int 1, Int 2), Int 1) |> round_trip_test ;
  Unop (Negate, Binop (Plus, Var "a", Var "b")) |> round_trip_test ;
  Unop (StringLength, App (Var "f", Var "x")) |> round_trip_test ;
  App (Unop (StringLength, Var "f"), Var "x") |> round_trip_test ;
  Unop (StringOfInt, Unop (Negate, Var "x")) |> round_trip_test ;
  Unop (Negate, Unop (IntOfString, Var "s")) |> round_trip_test ;
  App (Var "f", Unit) |> round_trip_test ;
  Binop (NotEquals, Var "a", Var "b") |> round_trip_test ;
  Binop (LessThanEquals, Binop (Minus, Int 1, Int 2), Int 3) |> round_trip_test ;
  Binop (GreaterThanEquals, Int 1, Binop (Plus, Int 2, Int 3)) |> round_trip_test ;
  Binop (Concat, Binop (Concat, Var "a", Var "b"), Var "c") |> round_trip_test ;
  Binop (Concat, Var "a", Binop (Concat, Var "b", Var "c")) |> round_trip_test ;
  String "a \"quoted\"\nline" |> round_trip_test ;
  App (Var "f", Int (-3)) |> round_trip_test ;
  Letrec ("f", Fun ("n", App (Var "f", Var "n")), App (Var "f", Int 0)) |> round_trip_test ;
  (* exp_to_abstract_string *)
  abstract_test "3" "Int(3)" "int" ;
  abstract_test "3 4" "App(Int(3), Int(4))" "int appl" ;
  abstract_test "let f = fun x -> x in f f 3"
                       "Let(f, Fun(x, Var(x)), App(App(Var(f), Var(f)), Int(3)))"
                       "huge let" ;
  abstract_test "let rec f = fun x -> if x = 0 then 1 else x * f (x - 1) in f 4"
                       "Letrec(f, Fun(x, Conditional(Binop(Equals, Var(x), Int(0)), Int(1), Binop(Times, Var(x), App(Var(f), Binop(Minus, Var(x), Int(1)))))), App(Var(f), Int(4)))"
                       "huger let" ;
  abstract_test "1 <= 2" "Binop(LessThanEquals, Int(1), Int(2))" "le" ;
  abstract_test "1 >= 2" "Binop(GreaterThanEquals, Int(1), Int(2))" "ge" ;
  abstract_test "1 <> 2" "Binop(NotEquals, Int(1), Int(2))" "ne" ;
  abstract_test "x + 1 >= y * 2"
                       "Binop(GreaterThanEquals, Binop(Plus, Var(x), Int(1)), Binop(Times, Var(y), Int(2)))"
                       "ge precedence" ;
  abstract_test "string_length \"hi\"" "Unop(StringLength, String(\"hi\"))"
                       "string unop" ;
  parse_fails_test "\"abc" "unterminated string" "unterminated string" ;
  (* env *)
  let env = empty () |> ref in
  unit_test (fails_with (fun () -> lookup !env "x") "unbound variable x")
                       "env lookup fail" ;
  unit_test (env := Val (Int 3) |> ref |> extend !env "x" ;
                       lookup !env "x" = Val (Int 3)) "env extend" ;
  unit_test (env := Val (Int 5) |> ref |> extend !env "x" ;
                       lookup !env "x" = Val (Int 5)) "env shadow" ;
  unit_test (value_to_string (close (Fun ("x", Var "x")) !env)
             = "[x = 5; x = 3 ⊢ fun x -> x]") "closure to string" ;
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
    fails_with_test "~-false" "~- cannot be applied to bool" "bad negate" ;
    fails_with_test "3 < false" "< cannot be applied to int and bool"
                       "bad compare" ;
    test "2 <= 2" (Bool true) "le equal" ;
    test "3 <= 2" (Bool false) "le greater" ;
    test "2 >= 2" (Bool true) "ge equal" ;
    test "2 >= 3" (Bool false) "ge less" ;
    test "1 <> 1" (Bool false) "ne same" ;
    test "1 <> 2" (Bool true) "ne different" ;
    test "false <= true" (Bool true) "le bool" ;
    test "true <> false" (Bool true) "ne bool" ;
    fails_with_test "true >= 1" ">= cannot be applied to bool and int"
                       "bad ge" ;
    test "false && raise" (Bool false) "and short-circuits" ;
    test "true || raise" (Bool true) "or short-circuits" ;
    test "1 + 1 |> (fun x -> x + 1)" (Int 3) "basic rev app" ;
    test "3 + 2 |> (fun x -> x * 2) |> (fun x -> x + 3)" (Int 13)
                       "chained rev app" ;
    test "(!) true" (Bool false) "(not) ops as funs" ;
    test "string_of_int (string_length (\"ab\" ^ \"c\") + int_of_string \"4\")"
                       (String "7") "string ops" ;
    test "() = ()" (Bool true) "unit eq" ;
    raises_test eval "1 + raise" (tag ^ " raise propagates") ;
    fails_with_test "if 1 then 2 else 3" "if condition must be a bool, got int"
                       "non-bool condition" ;
    fails_with_test "let f = 3 in f 4" "cannot call int as a function"
                       "call non-function" ;
    fails_with_test "string_length 3" "string_length cannot be applied to int"
                       "bad string_length" ;
    fails_with_test "let x = 1 in x && true" "&& expects a bool on the left, got int" "bad and left" ;
    test "true || 1" (Bool true) "bad or right passes" ;
    fails_with_test "let s = \"a\" in s + s" "+ cannot be applied to string and string" "bad plus var" ;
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
  let closure_op = "(fun x -> x) + 1" in
  fails_with_test eval_s closure_op "+ cannot be applied to fun and int"
                       "eval_s fun in binop" ;
  fails_with_test eval_l closure_op "+ cannot be applied to fun and int"
                       "eval_l closure in binop" ;
  let ops_as_funs = "(+) 2 3" in
  test eval_s ops_as_funs (Int 5) "eval_s (plus) ops as funs" ;
  fails_with_test eval_d ops_as_funs "unbound variable %x"
                       "eval_d (plus) ops as funs" ;
  test eval_l ops_as_funs (Int 5) "eval_l (plus) ops as funs" ;
  let partial = "let add = fun x -> fun y -> x + y in let inc = add 1 in inc 5" in
  test eval_s partial (Int 6) "eval_s partial application" ;
  fails_with_test eval_d partial "unbound variable x"
                       "eval_d partial application" ;
  test eval_l partial (Int 6) "eval_l partial application" ;
;;

(* exit w/ nonzero if any test failed *)
let () =
  if !failures > 0 then begin
    eprintf "%d test(s) FAILED\n" !failures;
    exit 1
  end
