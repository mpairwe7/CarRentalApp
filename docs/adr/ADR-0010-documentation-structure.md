---
status: accepted
date: 2026-12-10
---

# ADR-0010: Documentation by kind, with links that a script checks

## Context and Problem Statement

The README held everything: what the app is, how it works, how to run it, and where each concept lives.
Seven decision records and two audits sat beside it.
Three questions had no page. How do I get it running, step by step? What exactly does this endpoint return? Which test proves this requirement?
Nothing checked that a page still matched the code. A renamed test or a moved file left a stale pointer.

How do we structure the documentation so that each reader finds one page for one need, and so that a stale pointer is caught?

## Considered Options

* Keep growing the README
* A documentation site built by a generator such as MkDocs or Docusaurus
* Markdown pages in the repository, split by kind, with a script in CI that checks links, decision records and test pointers

## Decision Outcome

Chosen option: "Markdown pages in the repository, split by kind, with a script in CI".

The pages follow three published standards:

* **Diátaxis** splits the pages by the reader's need. `docs/setup.md` is the tutorial. `docs/runbooks/` holds how-to guides. `docs/reference/` holds reference. `docs/architecture.md` and the decision records are explanation. [docs/README.md](../README.md) is the map.
* **arc42**, template 9.1.3, gives the architecture page its 12 sections, so a reader knows where constraints, runtime behaviour and risks are. Its diagrams follow the C4 levels and are Mermaid text.
* **MADR 4.0.0** gives each decision record its sections. Every record ends with a Confirmation section that names the test or the file that shows the decision still holds.

[docs/traceability.md](../traceability.md) links each requirement to its decision, its code and its test.

`scripts/check_docs.py` runs in CI. It fails when a relative link or a path in code font points at nothing, when a decision record lacks a section or isn't in the index, or when a test named in a page no longer exists.

A generated site would add a toolchain, a build and a host for pages that GitHub already renders, Mermaid diagrams included. The script is one file with no dependencies.

### Consequences

* Good, because a change to code and the pages that describe it are reviewed in one pull request.
* Good, because renaming a test or moving a file fails CI until the pages follow.
* Bad, because the script checks that a pointer exists, not that a sentence is true. A page can pass and still be wrong. The reviewer covers that.
* Bad, because the README and the pages can repeat each other. The README stays a short overview and links to the pages for detail.
* Neutral, because CI needs `python3`, which the GitHub runners already have.

## Confirmation

`python3 scripts/check_docs.py --self-test` builds a small repository with one break of each kind, and fails unless the script reports every one.
CI runs the self-test and then the check on each pull request.
