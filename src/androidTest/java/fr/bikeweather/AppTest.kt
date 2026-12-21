package fr.bikeweather

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import android.app.Application
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val ui = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = app.getSharedPreferences("test-weather",0)

    @Before fun resetFixture() {
        prefs.edit().clear().commit()
    }

    private fun start() {
        val model = WeatherModel(app, "test-weather")
        ui.setContent { App(model) }
    }

    @Test fun radarDefaultsToTwoHoursAndRemembersChoice() {
        val model = WeatherModel(app, "test-weather")
        Assert.assertTrue(model.shortRadar)
        model.selectRadar(false)
        Assert.assertFalse(WeatherModel(app, "test-weather").shortRadar)
        model.selectRadar(true)
        Assert.assertTrue(WeatherModel(app, "test-weather").shortRadar)
    }

    @Test fun rideSettingsSurviveRestartAndUpgrade() {
        prefs.edit().putInt("speed", 23).putInt("effort", 2).commit()
        val model = WeatherModel(app, "test-weather")
        Assert.assertEquals(Ride(23, Effort.HIGH, 30, Sensitivity.NORMAL), model.ride)
        val custom = model.ride.copy(minutes = 90, sensitivity = Sensitivity.COLD)
        model.settings(custom)
        Assert.assertEquals(custom, WeatherModel(app, "test-weather").ride)
    }

    @Test fun firstRunDoesNotRequirePermission() {
        start()
        ui.onNodeWithText("D’où pars-tu ?").assertIsDisplayed()
        ui.onNodeWithText("Rechercher").assertIsNotEnabled()
        ui.onNodeWithText("Ville").performTextInput("Bezons")
        ui.onNodeWithText("Rechercher").assertIsEnabled()
    }

    @Test fun offlineDepartureAndSettings() {
        val start = now() / 3600 * 3600
        val data = JSONObject().put("timezone","Europe/Paris").put("hourly",JSONObject()
            .put("time",JSONArray((0..24).map { start+it*3600 }))
            .put("temperature_2m",JSONArray((0..24).map { 8 }))
            .put("precipitation_probability",JSONArray("[0,5,85]")))
        prefs.edit().putString("name","Bezons")
            .putString("lat","48.93").putString("lon","2.21")
            .putString("raw",data.toString()).putLong("time",now()).commit()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithText("Coupe-vent").fetchSemanticsNodes().isNotEmpty() }
        listOf("À porter", "À emporter", "Facultatif").forEach { ui.onNodeWithText(it).assertExists() }
        val picker = ui.onNodeWithTag("departures")
        fun focus() = ui.onNodeWithTag("departureFocus").fetchSemanticsNode().boundsInRoot
        val fixed = focus()
        fun checkCenter() {
            ui.waitForIdle()
            val active = ui.onNode(isSelected()).fetchSemanticsNode().boundsInRoot.center.x
            Assert.assertEquals(fixed.center.x, active, 2f)
            Assert.assertEquals(fixed.center.x, focus().center.x, 0f)
        }
        checkCenter()
        ui.onNodeWithText("85 %").performClick()
        checkCenter()
        ui.onNodeWithText("Imperméable").assertExists()
        ui.onNodeWithText("Sous la veste", substring = true).assertExists()
        ui.onNodeWithContentDescription("Réglages du trajet").performClick()
        ui.onNodeWithText("Léger").performScrollTo().performClick()
        ui.onNodeWithText("Appliquer").performClick()
        ui.onNodeWithText("Froid").assertExists()
        picker.performTouchInput {
            down(center)
            moveBy(Offset(-fixed.width * 0.45f, 0f))
        }
        Assert.assertEquals(fixed, focus())
        picker.performTouchInput {
            moveBy(Offset(-fixed.width * 0.65f, 0f))
        }
        Assert.assertEquals(fixed, focus())
        picker.performTouchInput { up() }
        checkCenter()
        ui.onNodeWithText("Imperméable").assertDoesNotExist()
        picker.performScrollToIndex(23)
        checkCenter()
    }
}
