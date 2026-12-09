---
status: accepted
date: 2026-12-10
---

# ADR-0003: On-device permit recognition with ML Kit through Play services

## Context and Problem Statement

Typing a driving permit number on a small screen is slow and error-prone.
Reading it from a photo helps, but renters are often on slow or metered networks, and the permit is personal data.

## Considered Options

* Upload the photo to a cloud vision API
* ML Kit text recognition with the model bundled in the APK
* ML Kit text recognition delivered through Google Play services

## Decision Outcome

Chosen option: "ML Kit text recognition delivered through Google Play services".
The photo picker supplies the image, so no storage or camera permission is needed.
`MlKitPermitScanner` runs the Latin text recogniser on the device.
`PermitNumber.findIn`, in the shared module, picks the number out of the recognised text: it prefers the token after a "No" label and skips dates.
The manifest asks Play services to download the model at install time.

### Consequences

* Good, because the permit photo never leaves the phone and recognition works offline.
* Good, because the APK stays small; the model is shared through Play services.
* Bad, because it needs Google Play services. On devices without them the scan fails and the renter types the number, which the form always allows.
* Neutral, because the number-picking rules are a heuristic. They're tested with sample text, and the renter can always correct the field.

## Confirmation

`RentalRulesTest` covers picking the number from labelled text, falling back to the longest number-like token, and ignoring dates.
`BookingReducerTest` covers a scan that finds a number and one that doesn't.
