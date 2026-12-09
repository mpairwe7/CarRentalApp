---
status: accepted
date: 2026-12-10
---

# ADR-0004: Per-booking access tokens and a versioned availability feed

## Context and Problem Statement

A booking holds a renter's name, driving permit number and phone number.
Reading it must need more than its id, because ids end up in URLs, logs and screenshots.
Separately, the availability feed sends a snapshot after subscribing, so changes queued while the snapshot was read can be older than it, and a car could briefly look free again.

## Considered Options

* Rely on unguessable booking ids, and accept brief stale availability
* User accounts with sign-in
* A random access token per booking, and a version number on every availability change

## Decision Outcome

Chosen option: "A random access token per booking, and a version number on every availability change".

* `POST /bookings` returns `PlacedBooking(booking, accessToken)` to the renter only. A retry with the same key returns the same token.
* `GET /bookings/{id}` requires `Authorization: Bearer <token>`. A missing or wrong token gets the same `404` as an unknown booking.
* The app passes the token to the status screen as a navigation argument.
* Every availability change takes the next number from one counter. The snapshot carries the current count, and the server drops any queued change for a car that is not newer than what that client already has.

### Consequences

* Good, because a booking id alone reveals nothing, without adding accounts.
* Good, because a car can't flicker back to free after it was shown as taken.
* Bad, because a renter who reinstalls the app can't reopen the booking in it. Accounts or an emailed link would cover that.

## Confirmation

`InMemoryRentalBackendTest.bookingsAreOnlyReadableWithTheirToken` and `ServerTest` (a booking can only be read with its access token) cover access.
`ServerTest` (other renters see the car taken over the live feed) covers the feed.
