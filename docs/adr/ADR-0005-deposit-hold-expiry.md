---
status: accepted
date: 2026-12-10
---

# ADR-0005: Deposit holds expire, enforced in availability and by a sweeper

## Context and Problem Statement

A booking awaiting its deposit holds the car, so no one else can book those days.
If the renter never approves the payment prompt, the hold would keep the car off the market forever.

## Considered Options

* Don't hold the car until the deposit clears
* Hold it, and release it with a background job
* Hold it with an expiry applied in availability and on every read, plus a background sweeper

## Decision Outcome

Chosen option: "Hold it with an expiry applied in availability and on every read, plus a background sweeper".
Holding at booking time stops a second renter from paying for the same car mid-checkout.
A hold older than the window (10 minutes by default, `HOLD_WINDOW_SECONDS`) is stored as EXPIRED the moment anything looks at it: a read of the booking, a read of availability, or a new booking for that car.
Availability counts stored statuses only, and expiry is stored first, under the same lock. A hold is therefore never free and current at once. Neither a clock that steps back nor a hold that lapses mid-check can let two bookings be confirmed for the same days.
A 30-second sweeper expires overdue holds and announces the freed cars on the live feed.
EXPIRED is final, so a deposit that lands later is refused.

### Consequences

* Good, because another renter can book the moment a hold lapses, whether or not the sweeper has run.
* Good, because the abandoned renter sees "No money was taken" instead of a booking stuck forever.
* Bad, because a late deposit the provider did take needs a refund; that path is on the roadmap (CAR-08).

## Confirmation

`InMemoryRentalBackendTest` covers availability ignoring a stale hold, a second renter booking after it, refusing a late deposit, the sweeper announcing the freed car, an expired hold staying expired when the clock steps back, and a hold that lapses while a booking is being checked.
