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
A hold older than the window (10 minutes by default, `HOLD_WINDOW_SECONDS`) is ignored by availability at once, and becomes EXPIRED when read.
A 30-second sweeper expires overdue holds and announces the freed cars on the live feed.
EXPIRED is final, so a deposit that lands later is refused.

### Consequences

* Good, because another renter can book the moment a hold lapses, whether or not the sweeper has run.
* Good, because the abandoned renter sees "No money was taken" instead of a booking stuck forever.
* Bad, because a late deposit the provider did take needs a refund; that path is on the roadmap (CAR-08).

## Confirmation

`InMemoryRentalBackendTest` covers availability ignoring a stale hold, a second renter booking after it, refusing a late deposit, and the sweeper announcing the freed car.
