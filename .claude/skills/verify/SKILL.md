---
name: verify
description: Format, build every target and lint parz, then report only what failed (compile errors and failing test messages). Use after any change to Kotlin code, specs embedded in tests, vectors, ir.parz or golden files, and before saying work is done.
---

# Verify parz

Run from the repo root, in this order, and stop at the first stage that fails:

1. `./gradlew formatKotlin -q` (fixes style in place; ignore its INFO lines).
2. `./gradlew build -x lintKotlin --continue -q`. This builds and tests every target (JVM, JS, Android, iOS compile). It can take several minutes: use a long timeout, or run it in the background and wait for the notification.
3. `./gradlew lintKotlin -q`.

## When the build fails

- Compile errors: `grep -E "^e:"` in the output; report file:line and message.
- Failing tests: the console truncates messages. Read the JUnit XML instead:
  ```
  grep -l "<failure" */build/test-results/jvmTest/*.xml */*/build/test-results/jvmTest/*.xml
  ```
  and print each failing `classname`, `name` and the first ~300 chars of the failure `message`. A test failing only on JS or iOS shows up under that target's `test-results` directory.
- A test failing only on iOS/native is often a test function that doesn't return `Unit` (`fun x() = assertIs<…>(…)`).

## Report

One line per stage: passed, or the failures found. Don't paste Gradle logs. If a failure is a test that encodes an old rule the user deliberately changed, say so rather than "fixing" behavior to match the test.
