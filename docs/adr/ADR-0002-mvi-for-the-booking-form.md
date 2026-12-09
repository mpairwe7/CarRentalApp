---
status: accepted
date: 2026-12-10
---

# ADR-0002: MVI for the booking form, MVVM for the other screens

## Context and Problem Statement

The booking form changes in many ways: four fields, a scan that can succeed, find nothing or fail, a submission that can succeed, be refused or not reach the server, and a navigation that must happen once.
With separate mutable fields in a ViewModel, combinations such as "scanning and submitting at once" are easy to create and hard to test.

## Considered Options

* MVVM with several `MutableStateFlow` fields
* MVI everywhere
* MVI for the booking form only, MVVM for the fleet and status screens

## Decision Outcome

Chosen option: "MVI for the booking form only, MVVM for the fleet and status screens".
`BookingState` holds everything the form shows.
`BookingMsg` lists every event, from the user and from side effects.
`BookingReducer.reduce` is a pure function from state and message to the next state, and it enforces rules such as "submit only when valid and not already submitting".
`BookingViewModel` turns screen events into messages, runs the scan and the booking call, and sends their results back as messages.

### Consequences

* Good, because every state change goes through one function that is tested without Android or coroutines.
* Good, because illegal combinations can't happen: the reducer ignores a submit while scanning or submitting.
* Bad, because the pattern adds a message type per event, which would be overhead on the simpler fleet and status screens.

## Confirmation

`BookingReducerTest` covers filling the form, scanning, refusing an incomplete submit, a refusal and the one-time hand-off of a booking.
