# Check a screen change

Use this runbook when you change a screen, a colour, a text size or a layout.

## Draw every screen and run the accessibility checks

```bash
./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*' --tests '*ScreenBehaviourTest*'
```

`ScreenshotTest` draws six screens at six device profiles. It saves each drawing in `app/build/screenshots/` and runs Google's Accessibility Test Framework on it.

## Look at the drawings

Open the files for the screen that you changed. The file name starts with the profile.

| Profile | File name starts with |
|---|---|
| Phone, 360 × 740dp | `phone-` |
| Phone at 200% text | `phone-font200-` |
| Phone in landscape | `phone-landscape-` |
| Open foldable, 673 × 841dp | `foldable-` |
| Tablet, 1280 × 800dp | `tablet-` |
| Phone in the dark theme | `phone-dark-` |

Check these things by eye. No automated check covers them.

- No text is cut off or overlaps at 200%.
- Every button can be reached in landscape.
- A form doesn't stretch across a tablet.
- The dark theme has no unreadable text or invisible border.

## Fix an accessibility result

A failed check prints the name of the check and the element.

| Check | Meaning | Usual fix |
|---|---|---|
| `SpeakableTextPresentCheck` | A screen reader has nothing to say for a control. | Give the icon a `contentDescription`, or merge the control with its text. |
| `TouchTargetSizeCheck` | A control is smaller than 48 × 48dp. | Use a Material component, or add `Modifier.minimumInteractiveComponentSize()`. |
| `TextContrastCheck` | Text is too close in colour to its background. | Use a colour role from `MaterialTheme.colorScheme` that is made for that background. |
| `DuplicateSpeakableTextCheck` | Two controls say the same thing. | Make the spoken text differ. Add what differs, such as the car's name, to the visible text or to the `contentDescription`. A different `onClickLabel` doesn't help, because the check compares what each element says, not its click label. |

Fix the screen. Don't weaken the check.

`checkAccessibility` in `app/src/test/java/me/mpairwelauben/rental/ui/AccessibilityChecks.kt` suppresses one kind of result, text that the edge of a scrolling list cuts off. To suppress anything else, record the reason in a decision record first. [ADR-0008](../adr/ADR-0008-accessibility-checks-on-the-jvm.md) holds the current rule.

## Test what the checks can't see

If the change adds a spoken announcement, a heading, a focus move or an error message, add a test to `ScreenBehaviourTest` that asserts it. Then add the test to its row in [Traceability](../traceability.md).

The checks run on the JVM. Before a release, also use the screen with TalkBack on a device.
