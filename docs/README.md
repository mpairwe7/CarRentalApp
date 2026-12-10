# Documentation

Each page has one job. Choose the page by what you need to do.

| You want to | Read | Kind of page |
|---|---|---|
| Get the server, the app and the tests running for the first time | [Set up the project and book a car](setup.md) | Tutorial |
| Do one task, such as fixing a red CI run or building a release | [Runbooks](runbooks/README.md) | How-to guides |
| Land a change through a pull request | [CONTRIBUTING.md](../CONTRIBUTING.md) | How-to guide |
| Look up an endpoint, a status code or a message | [HTTP and WebSocket API](reference/api.md) | Reference |
| Look up a setting, a limit or a tool version | [Configuration](reference/configuration.md) | Reference |
| Understand how the system is built | [Architecture](architecture.md) | Explanation |
| Understand why it is built that way | [Decision records](adr/README.md) | Explanation |
| Find the test that proves a requirement | [Traceability](traceability.md) | Reference |
| See what the audits found and what is still open | [UX audit](quality/ux-audit-2026-12.md), [accessibility and adaptive audit](quality/a11y-adaptive-audit-2026-12.md) | Records |

## The standards behind these pages

- **[Diátaxis](https://diataxis.fr/)** separates the pages into tutorials, how-to guides, reference and explanation. A page that mixes two kinds is split.
- **[arc42](https://arc42.org/overview)** template 9.1.3 gives [architecture.md](architecture.md) its 12 sections. The diagrams follow the [C4 model](https://c4model.com/) levels and are written in Mermaid, so they are reviewed as text.
- **[MADR](https://adr.github.io/madr/) 4.0.0** gives each decision record its sections. [ADR-0010](adr/ADR-0010-documentation-structure.md) records why these three were chosen.

## Keep the pages true

A change to code, configuration, a route or a screen updates the pages that describe it, in the same pull request.

`scripts/check_docs.py` runs in CI and fails the build when one of these rules is broken:

- A relative link in a Markdown file points at a file that doesn't exist.
- A path written in code font, such as `server/src/main/kotlin/me/mpairwelauben/rental/server/Application.kt`, doesn't exist.
- A decision record lacks a required section, or isn't listed in [adr/README.md](adr/README.md) with the same status.
- A test named in [traceability.md](traceability.md) no longer exists.

Run the script before you push:

```bash
python3 scripts/check_docs.py
```

The script can't tell whether a sentence is still true. That part is the reviewer's job.
