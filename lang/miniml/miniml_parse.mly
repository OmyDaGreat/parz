(* MiniML -- Parser

   This grammar is processed by menhir. See
   http://gallium.inria.fr/~fpottier/menhir/manual.html and
   https://dev.realworldocaml.org/parsing-with-ocamllex-and-menhir.html
   for documentation of the various declarations used here.  *)
                  
%{
  open Expr ;;
%}

(* Tokens *)
%token EOF
%token OPEN CLOSE
%token LET ARROW IN REC
%token NEG
%token AND OR NOT
%token PLUS MINUS
%token TIMES
%token LESSTHAN LESSTHANEQUALS GREATERTHAN GREATERTHANEQUALS EQUALS NOTEQUALS
%token IF THEN ELSE
%token FUNCTION
%token RAISE
%token <string> ID
%token <int> INT
%token TRUE FALSE
%token PIPE
%token <string> STRING
%token CONCAT
%token STRLEN INTSTR STRINT

(* Associativity and precedence -- lowest to highest *)
%nonassoc ELSE IN ARROW
%right OR
%right AND
%left LESSTHAN LESSTHANEQUALS GREATERTHAN GREATERTHANEQUALS EQUALS NOTEQUALS
%left PIPE
%right CONCAT
%left PLUS MINUS
%left TIMES
%nonassoc NOT
%nonassoc NEG
%left STRLEN INTSTR STRINT INT TRUE FALSE STRING ID RAISE OPEN      (* application -- tightest, left-assoc *)

(* Start symbol of the grammar and its type *)
%start input
%type <Expr.expr> input

(* Grammar rules with actions to build an `expr` value as defined in
   the `Expr` module. *)
%%
input:  exp EOF                         { $1 }

%inline binop:
   PLUS {Plus} | MINUS {Minus} | TIMES {Times}
   | NOTEQUALS {NotEquals} | EQUALS {Equals}
   | LESSTHANEQUALS {LessThanEquals} | LESSTHAN {LessThan}
   | GREATERTHANEQUALS {GreaterThanEquals} | GREATERTHAN {GreaterThan}
   | AND {And} | OR {Or}
   | CONCAT {Concat}
%inline unop:
   NEG {Negate} | NOT {Not}
   | STRLEN {StringLength} | INTSTR {IntOfString} | STRINT {StringOfInt}

(* All expressions. Application binds tightest (left-assoc via grammar). *)
exp:    exp apparg                      { App($1, $2) }
        | exp PIPE exp                  { App($3, $1) }
        | e1=exp op=binop e2=exp        { Binop(op, e1, e2) }
        | op=unop e=exp                 { match op, e with
                                          | Negate, Int n -> Int (-n)
                                          | _ -> Unop(op, e) }
        | IF exp THEN exp ELSE exp      { Conditional($2, $4, $6) }
        | LET ID EQUALS exp IN exp      { Let($2, $4, $6) }
        | LET REC ID EQUALS exp IN exp  { Letrec($3, $5, $7) }
        | FUNCTION ID ARROW exp         { Fun($2, $4) }
        | apparg                        { $1 }

(* Atomic expressions -- the only things that can be unparenthesized
   arguments to a function application. *)
apparg: INT                             { Int $1 }
        | TRUE                          { Bool true }
        | FALSE                         { Bool false }
        | STRING                        { String $1 }
        | ID                            { Var $1 }
        | RAISE                         { Raise }
        | OPEN CLOSE                    { Unit }
        | OPEN exp CLOSE                { $2 }
        | OPEN PIPE CLOSE               { Fun("%x", Fun ("%y", App(Var "%y", Var "%x"))) }
        | OPEN op=binop CLOSE           { Fun("%x", Fun ("%y", Binop(op, Var "%x", Var "%y"))) }
        | OPEN op=unop CLOSE            { Fun("%x", Unop(op, Var "%x")) }
;

%%
