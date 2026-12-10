# Contributing

Every change reaches `main` through a pull request. Nothing is committed to `main` directly.

## Land a change

1. Branch from `main`. Name the branch for the change, for example `fix/cancel-dialog`.
2. Make the change with its tests and its docs. [docs/README.md](docs/README.md) says which page describes what. A decision that changes the architecture gets a record. See [Record a decision](docs/runbooks/record-a-decision.md).
3. Run what CI runs:

   ```
   python3 scripts/check_docs.py
   ./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
   ```

   On macOS, also run `./gradlew :shared:iosSimulatorArm64Test`. CI runs that check on a macOS machine, so a change to `shared` can pass on Linux and still fail there.

4. Open a pull request. CI builds and tests on Linux and macOS, and CodeRabbit reviews the diff. If a check fails, see [Fix a failing CI run](docs/runbooks/fix-a-failing-ci-run.md).
5. Fix each CodeRabbit comment, or answer it with the reason it doesn't apply. Then resolve the thread.
6. If `main` has moved, merge it into the branch and resolve the conflicts.
7. When every check passes and no review thread is open, merge with a squash and delete the branch.

## CodeRabbit reviews

`.coderabbit.yaml` turns on a review for every pull request, including one stacked on another feature branch. Without that setting, CodeRabbit reviews only pull requests into `main`.

This repository uses CodeRabbit's free plan for public repositories, which gives one review an hour. When CodeRabbit reports "Review limit reached", wait for the time it names. Then comment `@coderabbitai review` on the pull request.

## Stacked pull requests

A pull request can build on another one that hasn't merged yet. Land the stack from the bottom.

1. Point the upper pull request at `main` before you merge the lower one, so that deleting the lower branch can't close it.
2. Merge the lower pull request.
3. Run `git fetch origin`, so that `origin/main` is the squash commit. Without the fetch, the next step compares and merges the old `main`.
4. Merge `main` into the upper branch. A squash merge rewrites the lower commits, so Git reports conflicts even when nothing differs. If `main` matches the commit the upper branch was built on, the branch already holds every change, and `git merge -s ours origin/main` records that.
