---
status: proposed
date: 2026-12-10
---

# ADR-0011: Let a renter ask for more time to pay

This record is a proposal. Nothing in the code implements it. The product owner decides, because the answer changes how long an unpaid renter can keep a car from other renters.

## Context and Problem Statement

An unpaid booking holds its car for `HOLD_WINDOW_SECONDS`, 10 minutes by default ([ADR-0005](ADR-0005-deposit-hold-expiry.md)).
The status screen shows the deadline. When the deadline passes, the booking is `EXPIRED` and the renter starts again.

WCAG 2.2 success criterion 2.2.1, Timing Adjustable, is level A. For each time limit that the content sets, it asks for at least one of these:

* **Turn off.** The user can turn off the limit before meeting it.
* **Adjust.** The user can adjust the limit before meeting it, over a range of at least ten times the default.
* **Extend.** The user is warned before time expires, gets at least 20 seconds to extend the limit with a simple action, and can extend it at least ten times.
* **Real-time exception.** The limit is a required part of a real-time event, such as an auction.
* **Essential exception.** The limit is essential, and extending it would invalidate the activity.
* **20 hour exception.** The limit is longer than 20 hours.

A renter who uses a screen reader, who has a slow network, or whose payment prompt arrives late can need more than 10 minutes.
Showing the deadline tells the renter about the limit. It doesn't meet any of the six options. The accessibility audit records the gap as CAR-49.

Which option does the app take?

## Considered Options

* Keep the fixed hold, and rely on the essential exception
* Warn the renter before the deadline, and let the renter extend the hold from the status screen
* Make the hold longer than 20 hours
* Let the renter choose the length of the hold before paying

## Decision Outcome

Proposed option: "Warn the renter before the deadline, and let the renter extend the hold from the status screen". Not yet decided.

The proposal has three parts:

1. Two minutes before `holdExpiresAt`, the status screen announces that the time is almost out and shows a **More time** button.
2. `POST /bookings/{id}/extend`, with the booking's token, moves `holdExpiresAt` forward by one hold window.
3. The server allows ten extensions for one booking, and refuses the eleventh.

W3C's own guidance on this criterion describes both of the first two options for a ticket site. In one example a two-minute hold counts as essential, because tickets sell out quickly and a longer hold would invalidate the site. In the other example the site warns the user and lets the user extend the limit.
The essential exception is hard to defend here. A rental that starts days from now doesn't sell out in minutes, and a few more minutes don't invalidate a booking.
The app already does what the first example asks beyond the exception. The renter fills in the form before the hold starts, so only the approval of the payment is timed.

A hold longer than 20 hours keeps a car from every other renter for a day on the word of someone who hasn't paid. Letting the renter choose the length up front asks for a decision that the renter can't make yet.

Two questions are open, and both belong to the product owner:

* **How long may an unpaid renter hold a car?** Ten extensions of 10 minutes allow 110 minutes. A shorter window with ten extensions meets the criterion and holds the car for less time.
* **Does the payment prompt outlive the first window?** A mobile-money prompt has its own lifetime at the provider. If the prompt dies before the extended deadline, an extension must also send a new prompt. The server simulates the provider today, so this question waits for the real integration.

### Consequences

If the proposal is accepted:

* Good, because the app meets criterion 2.2.1 through the Extend option.
* Good, because a renter who needs longer keeps the car and the form, and doesn't start again.
* Bad, because a renter who never pays can hold a car for eleven windows.
* Bad, because the booking gains state, a count of extensions, and the API gains an endpoint.

Until it is decided, the hold is fixed and CAR-49 stays open in the [accessibility and adaptive audit](../quality/a11y-adaptive-audit-2026-12.md).

## Confirmation

No test exists yet. An accepted decision needs these:

* A test of `InMemoryRentalBackend` that an extension moves `holdExpiresAt`, that the eleventh extension is refused, and that an expired booking can't be extended.
* A test of the status screen that the warning is announced at least 20 seconds before the deadline, and that the button extends the hold.

## More Information

* [WCAG 2.2, success criterion 2.2.1](https://www.w3.org/TR/WCAG22/#timing-adjustable)
* [Understanding success criterion 2.2.1](https://www.w3.org/WAI/WCAG22/Understanding/timing-adjustable.html), with the two ticket examples
