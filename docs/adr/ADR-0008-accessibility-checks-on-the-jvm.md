---
status: accepted
date: 2026-12-10
---

# ADR-0008: Check accessibility on the JVM, on every drawn screen

## Context and Problem Statement

The accessibility audit fixed the gaps that a reviewer found by reading each screen.
Nothing stopped the next change from adding an unlabelled button, a small touch target or faint text.
The semantics tests in `ScreenBehaviourTest` check only the properties that someone thought to assert.

Android's own answer is `enableAccessibilityChecks()` in a Compose test. It needs API 34 or later on a device or an emulator, and it doesn't run under Robolectric.
The project has no emulator job in CI, and the development machine has no emulator image.

How do we catch an accessibility regression on every pull request?

## Considered Options

* Review by hand at each audit
* An instrumented test job on an emulator in CI, with `enableAccessibilityChecks()`
* Google's Accessibility Test Framework on the JVM, through `roborazzi-accessibility-check`, in the tests that already draw every screen

## Decision Outcome

Chosen option: "Google's Accessibility Test Framework on the JVM".

`ScreenshotTest` already draws six screens at six device profiles with Robolectric's native graphics. After each drawing, it now calls `checkAccessibility()`.
`checkAccessibility()` is in `app/src/test/java/me/mpairwelauben/rental/ui/AccessibilityChecks.kt`. It runs the framework's latest set of checks: speakable labels, touch target size, text contrast, duplicate descriptions and more. It fails the test on a warning as well as on an error.

The check is the same framework that `enableAccessibilityChecks()` uses on a device. It runs in the unit-test job that every pull request already waits for, so it adds no CI job and no emulator.
An emulator job checks a real Android build, but it is slower and less stable, and it would check one device profile where this checks six.

One result is suppressed. A row that the bottom of a scrolling list cuts off leaves a strip a few pixels tall, and the contrast check can't measure text in it. The framework marks that result with `KEY_IS_AGAINST_SCROLLABLE_EDGE`, and `checkAccessibility()` ignores results that carry the mark. The same text is checked in full in the rows above it.

### Consequences

* Good, because a missing label, a small target or low contrast fails the pull request that adds it, at 36 drawings.
* Good, because the checks cover 200% text, landscape, an open foldable, a tablet and the dark theme, which one emulator run would not.
* Bad, because Robolectric draws the screen, not a device. A fault that only a real renderer or a real font shows can pass.
* Bad, because the tests run at API 35 while the app targets 36. See CAR-39 in the [accessibility and adaptive audit](../quality/a11y-adaptive-audit-2026-12.md).
* Bad, because an automated check finds only what a rule can describe. Reading order, wording and TalkBack behaviour still need a person with a device (CAR-38).
* Neutral, because the check adds one test-only dependency, `roborazzi-accessibility-check`.

## Confirmation

`AccessibilityGateTest` draws a small unlabelled button and faint text, and checks that `checkAccessibility()` fails and names `SpeakableTextPresentCheck`, `TouchTargetSizeCheck` and `TextContrastCheck`. It proves that a clean run over the real screens means something.
`ScreenshotTest` fails when any real screen breaks a check.
