package me.mpairwelauben.rental.ui

import androidx.compose.ui.test.SemanticsNodeInteraction
import com.github.takahirom.roborazzi.RoborazziATFAccessibilityCheckOptions
import com.github.takahirom.roborazzi.RoborazziATFAccessibilityChecker
import com.github.takahirom.roborazzi.checkRoboAccessibility
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityViewCheckResult
import com.google.android.apps.common.testing.accessibility.framework.checks.TextContrastCheck
import org.hamcrest.Description
import org.hamcrest.TypeSafeMatcher

/** A row cut off at the edge of a scrolling list leaves too few pixels to measure contrast, and the check says so. */
private val clippedAtScrollEdge = object : TypeSafeMatcher<AccessibilityViewCheckResult>() {
    override fun matchesSafely(result: AccessibilityViewCheckResult) =
        result.metadata?.getBoolean(TextContrastCheck.KEY_IS_AGAINST_SCROLLABLE_EDGE, false) == true

    override fun describeTo(description: Description) {
        description.appendText("text clipped at a scroll edge")
    }
}

/**
 * Runs Google's Accessibility Test Framework on what is drawn: labels, touch target sizes, contrast and more.
 * Fails on warnings as well as errors. Needs `@GraphicsMode(NATIVE)`, because contrast is read from the pixels.
 */
fun SemanticsNodeInteraction.checkAccessibility() = checkRoboAccessibility(
    RoborazziATFAccessibilityCheckOptions(
        checker = RoborazziATFAccessibilityChecker(preset = AccessibilityCheckPreset.LATEST, suppressions = clippedAtScrollEdge),
        failureLevel = RoborazziATFAccessibilityChecker.CheckLevel.Warning,
    ),
)
