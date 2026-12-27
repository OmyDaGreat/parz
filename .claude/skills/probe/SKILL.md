---
name: probe
description: Check how parz actually behaves with a throwaway ZzProbe.kt test that prints results, then delete it. Use whenever a question about behavior (what a parse/decode/validate call returns, which diagnostics fire, what pretty() prints) should be answered by running code rather than reading it.
---

# Probe a behavior

1. Write `<module>/src/commonTest/kotlin/ZzProbe.kt` in the module's package (e.g. `xyz.malefic.parz.idl.syntax`), with one `@Test fun probe() { … }` that `println`s what you want to see, prefixed with `PROBE:` so it's easy to find. The function must return `Unit`.
2. Run only it, on the JVM:
   ```
   ./gradlew :<module path>:jvmTest --tests '*ZzProbe*' -i 2>&1 | grep -E "PROBE|^e:|FAILED"
   ```
   (`<module path>` like `idl:syntax` or `ir`.)
3. Delete `ZzProbe.kt` (and a `commonTest` directory you created only for it) before doing anything else, even if the probe failed.
4. Report what it printed, briefly. If it shows a bug, report it; don't fix it unless asked.

Useful helpers: `collecting { … }` returns `Checked(value, diagnostics)`; `diagnostics.renderAll(source)` gives `error[IDL101]: … at line L:C` lines.
