---
status: accepted
date: 2026-12-10
---

# ADR-0009: Every change lands through a reviewed pull request

## Context and Problem Statement

The first commits went straight to `main`.
The app takes payments and holds personal documents, so a change that nobody else read and no machine checked is a risk.
The December 2026 audits then showed what review adds. CodeRabbit found a booking token that a full disk could lose, and an accessibility claim that the app didn't meet. Both were missed by the author.

How does a change reach `main`?

## Considered Options

* Commit to `main` and let CI report afterwards
* A pull request that CI must pass
* A pull request that CI must pass and that CodeRabbit reviews, merged with a squash

## Decision Outcome

Chosen option: "A pull request that CI must pass and that CodeRabbit reviews, merged with a squash".

Each change is made on a branch and opened as a pull request. It merges when three things are true:

1. Every CI check passes on the last commit. `.github/workflows/ci.yml` runs the docs check, the tests, lint and a debug build on Linux, and the shared tests on the iOS simulator on macOS.
2. Every CodeRabbit comment is fixed or answered with a reason, and its thread is resolved.
3. The branch has no conflict with `main`.

The merge is a squash, so `main` has one commit for each pull request, and that commit names the pull request.
`.coderabbit.yaml` makes CodeRabbit review a pull request into any branch, so a pull request stacked on another one is also reviewed.
[CONTRIBUTING.md](../../CONTRIBUTING.md) holds the steps.

CI alone checks only what a test already describes. A reviewer reads for what no test covers yet.

### Consequences

* Good, because every commit on `main` passed the checks and was read by a second reviewer.
* Good, because a decision can be traced from a line on `main` to its pull request, its review threads and its decision record.
* Bad, because CodeRabbit's free plan gives one review an hour. A second pull request in the same hour waits, and the review must be asked for again with a comment.
* Bad, because CodeRabbit is an automated reviewer. It finds real faults and also raises points that don't apply. Each comment needs a judgement, not obedience.
* Bad, because nothing enforces the rule. `main` has no branch protection, so a direct push still works. Turning on branch protection, with the two CI jobs as required checks, would close that gap. It is a repository setting that the owner changes.

## Confirmation

`.coderabbit.yaml` and `.github/workflows/ci.yml` hold the settings.
`git log --first-parent main` shows the result: each commit after this decision ends with its pull request number.
