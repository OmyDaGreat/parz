---
name: ir-change
description: Follow-up checklist after changing the IR schema ir/ir.parz (new or renamed nodes, Ty, policies, levels). Use whenever ir.parz is edited, so golden files, the IR spec and tests stay in step.
---

# After changing `ir/ir.parz`

1. **Schema is clean:** `IrSchema.kt`'s test (`checkIrSchema()` must report no diagnostics, warnings included). Unknown types, `@internal` misuse and bad `@level` arguments show up here.
2. **Golden programs** (`ir/golden/*.gral`) still decode against `irSchema` and are canonical: `Golden.kt`. When a node's shape changed, rewrite every use in the golden files (field names, `option` wrapping as `(some …)`/`none`). Hand-written ANF nests deeply; count parentheses carefully, or build the value in Kotlin and print it with `GralFile.format`.
3. **`ir/Spec.adoc`:** the operation table, typing rules and ANF rules mention every new or renamed node with its fields. Run the `spec-sync` skill for the IR spec.
4. **`Ty` changes** must mirror `idl/model/.../Type.kt` (the "duplicate first" decision): same cases, same field meaning, same bounds. Update the `Ty` ↔ `Type.kt` test once it exists.
5. **Design rules** (from `CLAUDE.md`): language-neutral names; source-language constructs at `@level(high)` or left to the frontend; policy always explicit, never `option`; ANF at the low level.
6. If `PLAN.md` exists, record the change in its IR step (short, dated). Then run the `verify` skill.
