# Architecture decision records

Each record follows [MADR 4.0.0](https://adr.github.io/madr/). A record states the problem, the options, the choice and its consequences, and ends with a Confirmation section that names the test or the file that shows the decision still holds.

To add a record, see [Record a decision](../runbooks/record-a-decision.md). `scripts/check_docs.py` fails CI when a record lacks a section or is missing from this table.

| ADR | Title | Status |
|---|---|---|
| [ADR-0001](ADR-0001-prevent-double-booking-on-the-server.md) | Prevent double booking on the server, and show availability live | Accepted |
| [ADR-0002](ADR-0002-mvi-for-the-booking-form.md) | MVI for the booking form, MVVM for the other screens | Accepted |
| [ADR-0003](ADR-0003-on-device-permit-recognition.md) | On-device permit recognition with ML Kit through Play services | Accepted |
| [ADR-0004](ADR-0004-booking-access-tokens.md) | Per-booking access tokens and a versioned availability feed | Accepted |
| [ADR-0005](ADR-0005-deposit-hold-expiry.md) | Deposit holds expire, enforced in availability and by a sweeper | Accepted |
| [ADR-0006](ADR-0006-booking-requests-outlive-the-screen.md) | Booking requests outlive the booking screen | Accepted |
| [ADR-0007](ADR-0007-adaptive-layouts-from-content-constraints.md) | Adaptive layouts from content constraints, not window size classes | Accepted |
| [ADR-0008](ADR-0008-accessibility-checks-on-the-jvm.md) | Check accessibility on the JVM, on every drawn screen | Accepted |
| [ADR-0009](ADR-0009-changes-land-through-reviewed-pull-requests.md) | Every change lands through a reviewed pull request | Accepted |
| [ADR-0010](ADR-0010-documentation-structure.md) | Documentation by kind, with links that a script checks | Accepted |
| [ADR-0011](ADR-0011-more-time-to-pay.md) | Let a renter ask for more time to pay | Proposed |
