package me.mpairwelauben.rental.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import kotlin.test.assertContains
import kotlin.test.assertFails
import me.mpairwelauben.rental.ui.theme.RentalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Proves the accessibility checks can fail, so a clean run over the real screens means something. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w360dp-h740dp-xhdpi")
class AccessibilityGateTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a small button with no label fails the check`() {
        rule.setContent { RentalTheme { Box(Modifier.size(24.dp).background(Color.Blue).clickable {}) } }

        val failure = assertFails { rule.onRoot().checkAccessibility() }.message.orEmpty()
        assertContains(failure, "SpeakableTextPresentCheck")
        assertContains(failure, "TouchTargetSizeCheck")
    }

    @Test
    fun `text too faint to read fails the check`() {
        rule.setContent { Column(Modifier.background(Color.White)) { Text("Pay now", color = Color(0xFFDDDDDD)) } }

        assertContains(assertFails { rule.onRoot().checkAccessibility() }.message.orEmpty(), "TextContrastCheck")
    }
}
