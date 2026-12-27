---
name: spec-sync
description: Check the parz specs (idl/syntax, idl/model, idl/encoding, ir Spec.adoc files) against the code and fix drift. Use after changing syntax forms, type rules, defaults, diagnostics, the encoding or the IR, and when a spec statement looks outdated.
---

# Sync the specs

The specs are the authority on meaning, so drift is a bug in one or the other. For each spec touched by the recent change (or all four when asked for a full pass):

- **`idl/syntax/Spec.adoc`:** every type form the parser accepts (and rejects on purpose) is listed; examples parse (check with the `probe` skill); the Diagnostics table matches `SyntaxCode`.
- **`idl/model/Spec.adoc`:** type parameters, defaults and shape rules match `Type.kt`/`Shapes.kt`; validation rules match `Validation.kt`; the diagnostics table matches the Schema/Shape/Conformance enums; no text still describes removed features (e.g. policies on the type or as annotations: D2 removed them).
- **`idl/encoding/Spec.adoc`:** value forms, ordering and file header match `Encode.kt`/`Decode.kt`/`KeyOrder.kt`/`GralFile.kt`. It has no IDL2xx table yet; add one if asked.
- **`ir/Spec.adoc`:** the operation table and typing rules match `ir/ir.parz` (every `Op`/`Expr` member appears, with the same field names).

When code and spec disagree, decide which is wrong from the recorded decisions (`PLAN.md`'s dated entries, when it exists); if it isn't clear, ask instead of picking. Fix the spec in place; report code bugs rather than fixing them. Keep the existing AsciiDoc style (tables `|===`, anchors `[#name]`, `link:` cross-references).
