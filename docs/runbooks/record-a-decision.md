# Record a decision

Use this runbook when a change makes a choice that a later reader would ask "why" about: a new library, a protocol, a security rule, where state lives, or how a failure is handled.

1. Find the next number in [the index](../adr/README.md).
2. Create a file in `docs/adr/` named `ADR-NNNN-short-name.md`. Use lower-case words and hyphens in the name.
3. Start the file with its status and date.

	```markdown
	---
	status: accepted
	date: 2026-12-10
	---

	# ADR-NNNN: The decision, as a short statement
	```

	Use `proposed` when the decision isn't made yet.

4. Write these sections, with these headings.

	| Heading | What goes in it |
	|---|---|
	| `## Context and Problem Statement` | What happened, and the question to answer. Write it so that someone who wasn't there understands. |
	| `## Considered Options` | Each real option, as a list |
	| `## Decision Outcome` | The chosen option, why it won, and why the others lost |
	| `### Consequences` | What gets better and what gets worse. Use "Good, because" and "Bad, because". |
	| `## Confirmation` | The test or the file that shows the decision still holds |

5. Add a row for the record to the table in `docs/adr/README.md`, with the same status.
6. If the decision meets a requirement, add or update its row in [Traceability](../traceability.md).
7. Run the check.

	```bash
	python3 scripts/check_docs.py
	```

8. Commit the record in the same pull request as the change that it explains.

## Change a decision later

Don't rewrite the reasoning of an accepted record. Write a new record that states what changed. In the old record, set `status: superseded by ADR-NNNN`, and update its row in the index.

A small correction, such as a renamed class, is edited in place.
