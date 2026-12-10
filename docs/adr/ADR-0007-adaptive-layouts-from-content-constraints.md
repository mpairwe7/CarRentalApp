---
status: accepted
date: 2026-12-10
---

# ADR-0007: Adaptive layouts from content constraints, not window size classes

## Context and Problem Statement

Every screen was laid out for a phone. On tablets, open foldables and desktop windows, fields and buttons stretched across the screen and the fleet was one stretched list.
Google Play requires adaptive app quality Tier 3 for apps from April 2027, and Tier 2 asks for layouts that use the space and buttons and fields that don't span large screens.
From Android 17 (API 37), apps can't keep orientation or resizability limits on screens 600dp and wider, so locking the layout isn't an option.

## Considered Options

* Window size classes from `material3-adaptive`, with a navigation suite and a list-detail scaffold
* Layouts that adapt to the space they get, with an adaptive grid and a maximum content width

## Decision Outcome

Chosen option: "Layouts that adapt to the space they get, with an adaptive grid and a maximum content width".
The fleet is a `LazyVerticalGrid` with `GridCells.Adaptive(340.dp)`: one column on a phone, two or three on wider windows.
Forms, the status screen and My bookings sit in a centred column at most 600dp wide (`Modifier.contentWidth()`).
Both follow the window as it resizes in split screen or on a desktop, with no breakpoints to maintain, and they add no dependency.
The app has four screens and one flow, so a navigation rail or list-detail pane has little to show yet.

### Consequences

* Good, because every screen is usable from 360dp to 1600dp and in any window shape.
* Good, because there is no breakpoint logic to test.
* Bad, because a wide window shows the fleet and the booking form one at a time. A list-detail layout would show both, and it is on the roadmap (CAR-38).

## Confirmation

`ScreenBehaviourTest` checks at 1280dp that a booking field is at most 600dp wide and that two cars sit side by side. `ScreenshotTest` renders every screen at phone, foldable and tablet sizes for review.
