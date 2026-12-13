(* MiniML -- Lexical Analyzer *)

{
  open Printf ;;
  open Miniml_parse ;; (* need access to parser's token definitions *)

  let create_hashtable size init =
    let tbl = Hashtbl.create size in
    List.iter (fun (key, data) -> Hashtbl.add tbl key data) init;
    tbl

  let keyword_table = 
    create_hashtable 8 [
                       ("if", IF);
                       ("in", IN);
                       ("then", THEN);
                       ("else", ELSE);
                       ("let", LET);
                       ("raise", RAISE);
                       ("rec", REC);
                       ("true", TRUE);
                       ("false", FALSE);
                       ("fun", FUNCTION);
                       ("function", FUNCTION);
                       ("string_length", STRLEN);
                       ("int_of_string", INTSTR);
                       ("string_of_int", STRINT);
                     ]
}

let digit = ['0'-'9']
let id = ['a'-'z' '_'] ['a'-'z' '0'-'9' '_' '\'']*

rule token = parse
  | digit+ as inum
         { let num = int_of_string inum in
           INT num
         }
  | id as word
         { try
             let token = Hashtbl.find keyword_table word in
             token
           with Not_found ->
             ID word
         }
  | "&&" { AND }
  | "||" { OR }
  | "!"  { NOT }
  | "<=" { LESSTHANEQUALS }
  | ">=" { GREATERTHANEQUALS }
  | "<>" { NOTEQUALS }
  | "<"  { LESSTHAN }
  | ">"  { GREATERTHAN }
  | "="  { EQUALS }
  | "|>" { PIPE }
  | "->" { ARROW }
  | "~-" { NEG }
  | "+"  { PLUS }
  | "-"  { MINUS }
  | "*"  { TIMES }
  | "^"  { CONCAT }
  | ";;" { EOF }
  | "("  { OPEN }
  | ")"  { CLOSE }
  | '"'  { STRING (read_string (Buffer.create 16) lexbuf) }
  | '{' [^ '\n']* '}'   { token lexbuf }    (* skip one-line comments *)
  | [' ' '\t' '\n']     { token lexbuf }    (* skip whitespace *)
  | _ as c { Printf.sprintf "failing on unrecognized character: %c" c |> failwith }
  | eof  { raise End_of_file }

and read_string buf =
  parse
  | '"'                { Buffer.contents buf }
  | "\\n"              { Buffer.add_char buf '\n'; read_string buf lexbuf }
  | "\\t"              { Buffer.add_char buf '\t'; read_string buf lexbuf }
  | "\\\\"             { Buffer.add_char buf '\\'; read_string buf lexbuf }
  | "\\\""             { Buffer.add_char buf '"'; read_string buf lexbuf }
  | "\\" (_ as c)      { Printf.sprintf "illegal escape \\%c" c |> failwith }
  | [^ '"' '\\']+ as s { Buffer.add_string buf s; read_string buf lexbuf }
  | eof                { failwith "unterminated string" }
