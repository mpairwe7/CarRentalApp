# Fix a failing CI run

Use this runbook when a check on a pull request or on `main` is red.

## Find the failing step

1. List the checks of the pull request.

	```bash
	gh pr checks <number>
	```

2. Open the log of the failed step. The run id is in the link that the previous command printed.

	```bash
	gh run view <run-id> --log-failed
	```

## Run the same step on your computer

| Job | Step | Command |
|---|---|---|
| `android-and-server` | Check the docs | `python3 scripts/check_docs.py --self-test && python3 scripts/check_docs.py` |
| `android-and-server` | Test shared core, server and app, lint, build the APK | `./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` |
| `shared-on-ios` | Run the shared tests on the iOS simulator | `./gradlew :shared:iosSimulatorArm64Test`, on macOS only |

To run one test class, name it.

```bash
./gradlew :app:testDebugUnitTest --tests '*BookingViewModelTest*'
```

Gradle writes the reports here:

| Report | File |
|---|---|
| App tests | `app/build/reports/tests/testDebugUnitTest/index.html` |
| Lint | `app/build/reports/lint-results-debug.html` |

## Fix by the kind of failure

**A test fails.** Read the assertion message first. The test names say what the renter should see. Fix the code. Change the test only if the requirement changed, and then update its row in [Traceability](../traceability.md).

**`ScreenshotTest` fails with an accessibility result.** See [Check a screen change](check-a-screen-change.md).

**Lint fails.** Open the lint report. Fix the code. Don't add a suppression without a comment that gives the reason.

**The docs check fails.** Each line names a file and what is wrong with it. A link or a path points at nothing, a decision record lacks a section or isn't in `docs/adr/README.md`, or a test named in a page no longer exists. Fix the page, or restore what the page points at.

**Only `shared-on-ios` fails.** The code in `shared` used something that exists only on the JVM, such as a `java.*` class. If you have no Mac, run `./gradlew :shared:jvmTest` to rule out a plain test failure. Then read the compiler error in the log. It names the file and the line.

**GitGuardian fails.** The diff holds something that looks like a secret. Remove it from the code, and revoke the secret where it was issued. A removed secret is still in the Git history, so revoking it is the part that matters.

**A download or a runner failed, and no check ran.** Run the job again.

```bash
gh run rerun <run-id> --failed
```

Run a job again only for that kind of failure. A test that fails once and passes on a second run has a fault. Find it.

## Push the fix

If the failure is on a pull request, commit the fix to its branch and push. CI starts again. Wait until every check passes before you merge.

If the failure is on `main`, don't push to `main`. Create a branch from `main`, commit the fix there, and open a pull request, as [CONTRIBUTING.md](../../CONTRIBUTING.md) describes.
