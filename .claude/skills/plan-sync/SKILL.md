---
name: plan-sync
description: Audit PLAN.md against the code, specs and recent decisions, and fix what's stale. Use when the user asks whether PLAN.md is up to date, after a stretch of design decisions or renames, and before answering "what's next?" if the plan may lag the code.
---

# Sync PLAN.md

If there's no `PLAN.md`, say so and stop. `PLAN.md` (git-ignored) holds the plan, the "Next steps, in order" list and dated decisions. Standing rules live in `CLAUDE.md` and `CLAUDE.local.md`, not here.

Check, and fix in place:

1. **Unticked but done:** for each open `- [ ]` item, look for the code/spec/test that would complete it (grep names, read the file). Tick it with the date when it's really done; split it when only part is.
2. **Stale names and shapes:** grep `PLAN.md` for identifiers and check they still exist (`grep -rn` in `*/src`, `ir/ir.parz`, specs). Renamed things (e.g. `DataItem` → `Var`) get the new name.
3. **Decisions from the conversation** that aren't recorded: add each to the relevant item, short, with its date `(YYYY-MM-DD)`. Superseded decisions are marked, not silently deleted.
4. **Next steps list:** it must match the actual order of work and mention what's in progress.
5. **Header:** "Last updated" date, version and latest commit (`git log --oneline -1`), noting uncommitted work if any.
6. **Diagnostic codes** mentioned in the plan match the `CLAUDE.md` table.

Keep entries concise (problem, direction, checklist); explanations go in chat. Report what you changed as a short list.
