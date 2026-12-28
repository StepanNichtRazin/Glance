package dev.glance.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import dev.glance.data.AndroidProfileStore
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class DashboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun swipeAndTabNavigationSelectTheSamePages() {
        compose.onNodeWithTag("tabClock").assertIsSelected()
        compose.onNodeWithTag("panels").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("tabServers").assertIsSelected()
        compose.onNodeWithTag("panels").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("tabDevice").assertIsSelected()
        compose.onNodeWithTag("tabClock").performClick().assertIsSelected()
    }

    @Test
    fun displayPreferencesOpenAndDismissWithoutLeavingTheClock() {
        val title = compose.activity.getString(R.string.display_prefs)
        compose.onNodeWithTag("display").performClick()
        compose.onNodeWithText(title).assertIsDisplayed()
        for (resource in listOf(R.string.stay, R.string.seconds, R.string.landscape_art, R.string.dim)) {
            compose.onNodeWithText(compose.activity.getString(resource)).assertExists()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.done)).performClick()
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithTag("tabClock").assertIsSelected()
    }

    @Test
    fun artworkPreferenceSurvivesRecreation() {
        val prefs = compose.activity.getSharedPreferences("display", 0)
        val before = prefs.getBoolean("twilight", true)
        val label = compose.activity.getString(R.string.landscape_art)
        compose.onNodeWithTag("display").performClick()
        compose.onNodeWithTag(label).performScrollTo().performClick()
        try {
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag(label).assertExists()
            assertEquals(!before, prefs.getBoolean("twilight", true))
        } finally {
            compose.onNodeWithTag(label).performScrollTo().performClick()
        }
        assertEquals(before, prefs.getBoolean("twilight", true))
    }

    @Test
    fun profileIsValidatedStoredProbedAndRemoved() {
        val context = compose.activity.applicationContext
        fun profiles() = runBlocking { AndroidProfileStore(context).profiles.first() }
        assumeTrue("Requires an empty profile store", profiles().isEmpty())
        val fixture = "Loopback-" + UUID.randomUUID().toString().take(8)
        val host = "127.0.0.1"
        ServerSocket(0, 1, InetAddress.getByName(host)).use { socket ->
            val port = socket.localPort
            try {
                compose.onNodeWithTag("tabServers").performClick()
                compose.onNodeWithTag("addServer").performClick()
                compose.onNodeWithTag("name").performTextReplacement(fixture)
                compose.onNodeWithTag("host").performTextReplacement(host)
                compose.onNodeWithTag("port").performTextReplacement("65536")
                compose.onNodeWithTag("save").performClick()
                compose.onNodeWithText(context.getString(R.string.editor_invalid_port)).assertExists()
                compose.onNodeWithTag("port").performTextReplacement(port.toString())
                compose.onNodeWithTag("save").performClick()

                awaitText("$host:$port")
                socket.soTimeout = 5_000
                socket.accept().close()
                val saved = profiles().single { it.name == fixture }
                assertEquals(host, saved.host)
                assertEquals(port, saved.port)
                compose.onNodeWithTag("wake").assertDoesNotExist()
                compose.onNodeWithTag("editServer").performClick()
                compose.onNodeWithTag("name").assertTextContains(fixture)
                compose.onNodeWithText(context.getString(R.string.editor_remove))
                    .performScrollTo().performClick()
                compose.onNodeWithText(context.getString(R.string.editor_remove_confirm, fixture))
                    .assertIsDisplayed()
                compose.onNodeWithText(context.getString(R.string.editor_remove_action)).performClick()
                awaitText(context.getString(R.string.no_servers))
                assertEquals(0, profiles().size)
            } finally {
                profiles().singleOrNull { it.name == fixture && it.host == host && it.port == port }
                    ?.let { runBlocking { AndroidProfileStore(context).remove(it.id) } }
            }
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
