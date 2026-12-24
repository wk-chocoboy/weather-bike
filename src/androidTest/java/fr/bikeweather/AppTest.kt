package fr.bikeweather

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import android.app.Application
import java.time.Instant
import java.time.ZoneId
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

    @Test fun tripIsOptionalAndKeyDialogCanBeCancelled() {
        seedForecast()
        app.getSharedPreferences("test-weather.relay", 0).edit().clear().commit()
        start()
        ui.onNodeWithTag("tab-TRIP").performClick()
        ui.onNodeWithText(app.getString(R.string.trip_key_add)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.action_save)).assertIsNotEnabled()
        ui.onNodeWithText(app.getString(R.string.action_cancel)).performClick()
        ui.onNodeWithTag("tab-TODAY").performClick()
        ui.onNodeWithText(app.getString(R.string.common_departure)).assertExists()
    }

    @Test fun personalKeyRoundTripAndRemoval() {
        val storage = TripKey(app, "test-secret")
        val value = java.util.UUID.randomUUID().toString()
        try {
            storage.save(value)
            Assert.assertTrue(TripKey(app, "test-secret").read() == value)
            Assert.assertFalse(app.getSharedPreferences("test-secret.relay", 0)
                .all.values.any { it.toString().contains(value) })
        } finally {
            storage.save("")
        }
        Assert.assertFalse(storage.configured)
    }

    @Test fun usageIsAvailableInTestSettings() {
        seedForecast()
        start()
        ui.onNodeWithContentDescription(app.getString(R.string.common_settings)).performClick()
        ui.onNodeWithText(app.getString(R.string.api_usage)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.api_month)).assertExists()
        ui.onNodeWithText(app.getString(R.string.api_note)).assertExists()
        ui.onNodeWithText(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithText(app.getString(R.string.action_cancel)).performClick()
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
        ui.onNodeWithText(app.getString(R.string.location_origin)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.action_search)).assertIsNotEnabled()
        ui.onNodeWithText(app.getString(R.string.location_city)).performTextInput("Bezons")
        ui.onNodeWithText(app.getString(R.string.action_search)).assertIsEnabled()
    }

    @Test fun weekOpensDetailsAndPreservesDeparture() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("departureHour-1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("departureHour-1").performClick()
        ui.waitForIdle()
        ui.onNodeWithText(app.getString(R.string.tab_week)).performClick()
        ui.onNodeWithText(app.getString(R.string.week_title)).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.week_tomorrow)).performClick()
        ui.onNodeWithText(app.getString(R.string.week_total, "2,1 mm")).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.week_gust, app.getString(R.string.common_speed, 34))).assertIsDisplayed()
        ui.onNodeWithTag("tab-TODAY").performClick()
        ui.onNodeWithTag("departureHour-1").assertIsSelected()
    }

    @Test fun todayStoryKeepsDepartureWhenCancelled() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("departureHour-1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("departureHour-1").performClick()
        ui.waitForIdle()
        ui.onNodeWithText(app.getString(R.string.story_share_ride)).performScrollTo().performClick()
        for (message in StoryMessage.entries) {
            ui.onNodeWithText(message.title).performScrollTo().performClick().assertIsSelected()
        }
        ui.onNodeWithText(app.getString(R.string.story_photo)).assertExists()
        ui.onNodeWithText(app.getString(R.string.story_landscape)).assertExists()
        ui.onNodeWithText(app.getString(R.string.action_cancel)).performClick()
        ui.onNodeWithTag("departureHour-1").assertIsSelected()
    }

    @Test fun offlineDepartureAndSettings() {
        seedForecast()
        start()
        checkDeparture()
    }

    @Test fun airGraphAndRainFollowTheSameDeparture() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithText(app.getString(R.string.weather_air_badge, 32, app.getString(R.string.weather_air_fair))).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 5))).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.weather_air_badge, 32, app.getString(R.string.weather_air_fair))).assertIsDisplayed().performClick()
        ui.onNodeWithTag("air-hour-1").performScrollTo().performClick()
        ui.onNodeWithTag("air-hour-1").assertIsSelected()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithText(app.getString(R.string.weather_air_badge, 67, app.getString(R.string.weather_air_poor))).assertIsDisplayed()
        ui.onNodeWithTag("departureHour-1").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 85))).performClick()
        ui.onNodeWithText(app.getString(R.string.weather_rain_card, app.getString(R.string.common_percent, 85)), substring = true).assertIsDisplayed()
        ui.onNodeWithText(app.getString(R.string.today_back_to_top)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 85))).assertIsDisplayed()
    }

    @Test fun windOpensFromTheSummaryAndUpdatesDeparture() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 5))).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(app.getString(R.string.weather_wind_badge, 12, 23)).assertIsDisplayed().performClick()
        ui.onNodeWithText(app.getString(R.string.weather_wind_title)).assertIsDisplayed()
        ui.onNodeWithText("37").performClick()
        ui.onNodeWithTag("departureHour-1").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.weather_wind_action)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithText(app.getString(R.string.weather_air_action)).performScrollTo().assertIsDisplayed()
    }

    @Test fun compareThenPlanInTripAndToday() {
        seedForecast()
        val data = JSONObject(prefs.getString("raw",null)!!)
        val hourly = data.getJSONObject("hourly")
        for (field in listOf("weather_code","precipitation","is_day","wind_speed_10m",
                "wind_gusts_10m","precipitation_probability")) {
            hourly.put(field,JSONArray((0..24).map { i ->
                when (field) {
                    "is_day" -> 1
                    "precipitation_probability" -> if (i == 9) 12 else 0
                    "wind_gusts_10m" -> if (i == 5) 55 else 10
                    else -> 0
                }
            }))
        }
        prefs.edit().putString("raw",data.toString()).commit()
        start()
        ui.onNodeWithTag("tab-WHEN_RIDE").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("departures").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("departures").performScrollToIndex(4)
        ui.onNodeWithTag("departureHour-4").assertIsSelected()
        ui.onNodeWithTag("whenChoose").assertIsNotEnabled()
        ui.onNodeWithTag("departures").performScrollToIndex(8)
        ui.onNodeWithTag("departureHour-8").performClick()
        fun compareScore(): String {
            ui.onNodeWithText(app.getString(R.string.when_compare)).assertExists()
            ui.onNodeWithText(app.getString(R.string.when_score)).assertExists()
            val texts = ui.onNodeWithTag("departureHour-8").assertIsSelected().fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            return texts.single { it.text.toIntOrNull() in 0..100 }.text
        }
        val score = compareScore()
        ui.onNodeWithTag("whenChoose").performScrollTo().performClick()
        ui.onNodeWithTag("tripPlannedTime").assertExists()
        ui.onNodeWithTag("tab-TODAY").performClick()
        ui.waitForIdle()
        Assert.assertEquals(score, compareScore())
    }

    @Test fun bestDepartureSelectsTheRecommendedHour() {
        seedForecast()
        val data = JSONObject(prefs.getString("raw",null)!!)
        val hourly = data.getJSONObject("hourly")
        for (field in listOf("weather_code","precipitation","is_day","wind_speed_10m",
                "wind_gusts_10m","precipitation_probability")) {
            hourly.put(field,JSONArray((0..24).map { i ->
                when (field) {
                    "is_day" -> 1
                    "precipitation_probability" -> if (i == 8) 2 else 90
                    else -> 0
                }
            }))
        }
        prefs.edit().putString("raw",data.toString()).commit()
        start()
        val choose = app.getString(R.string.slot_choose)
        ui.waitUntil(5000) { ui.onAllNodesWithText(choose).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(choose).performScrollTo().performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("departureHour-7").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.slot_chosen)).assertExists()
    }

    private fun seedForecast() {
        val start = now() / 3600 * 3600
        val data = JSONObject().put("timezone","Europe/Paris").put("hourly",JSONObject()
            .put("time",JSONArray((0..24).map { start+it*3600 }))
            .put("temperature_2m",JSONArray((0..24).map { 8 }))
            .put("wind_speed_10m",JSONArray("[12,14]"))
            .put("wind_gusts_10m",JSONArray("[0,23,37]"))
            .put("precipitation_probability",JSONArray("[0,5,85]")))
        val first = Instant.ofEpochSecond(start).atZone(ZoneId.of("Europe/Paris")).toLocalDate()
        data.put("daily", JSONObject()
            .put("time", JSONArray((0L..6).map { first.plusDays(it).atStartOfDay(ZoneId.of("Europe/Paris")).toEpochSecond() }))
            .put("precipitation_sum", JSONArray("[0,2.1]"))
            .put("wind_gusts_10m_max", JSONArray("[10,34]")))
        val air = JSONObject().put("hourly", JSONObject()
            .put("time", JSONArray((0..23).map { start+it*3600 }))
            .put("european_aqi", JSONArray("[32,67]")))
        prefs.edit().putString("name","Bezons")
            .putString("air",air.toString()).putLong("airTime",now())
            .putString("lat","48.93").putString("lon","2.21")
            .putString("raw",data.toString()).putLong("time",now()).commit()
    }

    private fun checkDeparture() {
        ui.waitUntil(5000) { ui.onAllNodesWithText(app.getString(R.string.outfit_shell)).fetchSemanticsNodes().isNotEmpty() }
        listOf(app.getString(R.string.today_wear), app.getString(R.string.today_optional)).forEach { ui.onNodeWithText(it).assertExists() }
        val picker = ui.onNodeWithTag("departures")
        fun focus() = ui.onNodeWithTag("departureFocus").fetchSemanticsNode().boundsInRoot
        val bounds = picker.fetchSemanticsNode().boundsInRoot
        fun checkSelection() {
            ui.waitForIdle()
            val active = ui.onNode(isSelected()).fetchSemanticsNode().boundsInRoot.center.x
            Assert.assertEquals(focus().center.x, active, 2f)
        }
        checkSelection()
        Assert.assertEquals(bounds.left, focus().left, ui.density.density * 4)
        ui.onNodeWithTag("departureHour-1").performClick()
        checkSelection()
        ui.onNodeWithText(app.getString(R.string.outfit_rain)).assertExists()
        ui.onNodeWithText("Sous la veste", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription(app.getString(R.string.common_settings)).performClick()
        ui.onNodeWithText(app.getString(R.string.outfit_effort_low)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.action_apply)).performClick()
        ui.onNodeWithText(app.getString(R.string.outfit_cold)).assertExists()
        picker.performScrollToIndex(8)
        checkSelection()
        val fixed = focus()
        Assert.assertEquals(bounds.center.x, fixed.center.x, 2f)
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
        checkSelection()
        ui.onNodeWithText(app.getString(R.string.outfit_rain)).assertDoesNotExist()
        picker.performScrollToIndex(23)
        checkSelection()
        Assert.assertEquals(bounds.right, focus().right, ui.density.density * 4)
    }
}
