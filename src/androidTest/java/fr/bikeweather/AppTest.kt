package fr.bikeweather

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

    @Test fun tripOpensWithoutSharedCode() {
        seedForecast()
        start()
        ui.onNodeWithTag("tab-TRIP").performClick()
        ui.onNodeWithText(app.getString(R.string.trip_choose_places)).assertExists()
    }

    @Test fun usageIsAvailableInTestSettings() {
        seedForecast()
        start()
        ui.onNodeWithContentDescription(app.getString(R.string.common_settings)).performClick()
        ui.onNodeWithText(app.getString(R.string.api_usage)).assertDoesNotExist()
        ui.onNodeWithText(app.getString(R.string.test_diagnostics)).performScrollTo().performClick()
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

    @Test fun partialLocationAndInvalidEffortKeepOtherSettings() {
        prefs.edit().putString("name", "Bezons").putString("lat", "48.93")
            .putInt("speed", 23).putInt("effort", 99).commit()
        val model = WeatherModel(app, "test-weather")
        Assert.assertNull(model.place)
        Assert.assertEquals(Ride(speed = 23), model.ride)
    }

    @Test fun forgettingLocationPreservesRidePreferences() {
        seedForecast()
        prefs.edit().putInt("speed", 21).commit()
        val model = WeatherModel(app, "test-weather")
        model.forgetLocation()
        for (key in listOf("name", "lat", "lon", "raw", "time", "air", "airTime", "locatedAt"))
            Assert.assertFalse(prefs.contains(key))
        Assert.assertEquals(21, prefs.getInt("speed", 0))
        Assert.assertNull(model.place)
    }

    @Test fun expiredCoordinatesKeepOnlyAutomaticChoiceUntilForgotten() {
        seedForecast()
        prefs.edit().putLong("locatedAt", now() - 21601).commit()
        val model = WeatherModel(app, "test-weather")
        Assert.assertNull(model.place)
        Assert.assertFalse(prefs.contains("lat"))
        Assert.assertTrue(WeatherModel(app, "test-weather").followDevice)
        model.forgetLocation()
        Assert.assertFalse(WeatherModel(app, "test-weather").followDevice)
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
        ui.waitUntil(5000) { ui.onAllNodesWithTag("score-hour-1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("score-hour-1").performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("tab-WHEN_RIDE").performClick()
        ui.onNodeWithTag("tab-WEEK").assertExists()
        ui.onNodeWithText(app.getString(R.string.week_title)).assertIsDisplayed()
        ui.onNodeWithTag("weekDay-1").performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.reset_day)).assertIsDisplayed()
        ui.onNodeWithTag("tab-TODAY").performClick()
        ui.onNodeWithTag("score-hour-1").assertIsSelected()
    }

    @Test fun todayStoryKeepsDepartureWhenCancelled() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("score-hour-1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("score-hour-1").performClick()
        ui.waitForIdle()
        ui.onNodeWithText(app.getString(R.string.story_share_ride)).performScrollTo().performClick()
        for (message in StoryMessage.entries) {
            ui.onNodeWithText(message.title).performScrollTo().performClick().assertIsSelected()
        }
        ui.onNodeWithText(app.getString(R.string.story_photo)).assertExists()
        ui.onNodeWithText(app.getString(R.string.story_landscape)).assertExists()
        ui.onNodeWithText(app.getString(R.string.action_cancel)).performClick()
        ui.onNodeWithTag("score-hour-1").assertIsSelected()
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
        ui.onNodeWithTag("score-hour-1").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 85))).performClick()
        ui.onNodeWithTag("rain-hour-1").assertIsSelected()
        ui.onNodeWithTag("rain-hour-0").performScrollTo().performClick()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithTag("score-hour-0").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.weather_rain_details)).performScrollTo().performClick()
        ui.onNodeWithTag("rain-hour-0").assertIsSelected()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
    }

    @Test fun windOpensFromTheSummaryAndUpdatesDeparture() {
        seedForecast()
        start()
        ui.waitUntil(5000) { ui.onAllNodesWithText(app.getString(R.string.weather_rain_badge, app.getString(R.string.common_percent, 5))).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(app.getString(R.string.weather_wind_badge, 12, 23)).assertIsDisplayed().performClick()
        ui.onNodeWithText(app.getString(R.string.weather_wind_title)).assertIsDisplayed()
        val actions = ui.onNodeWithTag("wind-selection").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        val next = actions.single { it.label == app.getString(R.string.chart_next) }
        ui.runOnIdle { Assert.assertTrue(next.action()) }
        ui.onNodeWithTag("wind-hour-1").assertIsSelected()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithTag("score-hour-1").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.weather_wind_action)).performScrollTo().performClick()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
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
        ui.onNodeWithTag("tab-HOURS").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("score-hour-4").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("score-hour-4").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("whenChoose").assertIsNotEnabled()
        ui.onNodeWithTag("tab-TODAY").performClick()
        ui.onNodeWithTag("score-hour-4").assertIsSelected()
        ui.onNodeWithTag("todayChoose").assertIsNotEnabled()
        ui.onNodeWithText(app.getString(R.string.weather_wind_action)).performScrollTo().performClick()
        ui.onNodeWithTag("wind-hour-4").assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.when_plan)).assertDoesNotExist()
        ui.onNodeWithTag("wind-hour-8").performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.when_plan)).assertIsEnabled()
        ui.onNodeWithContentDescription(app.getString(R.string.action_close)).performClick()
        ui.onNodeWithTag("todayChoose").assertIsEnabled()
        ui.onNodeWithTag("tab-WHEN_RIDE").performClick()
        ui.onNodeWithTag("tab-HOURS").performClick()
        ui.onNodeWithTag("score-hour-8").performClick().assertIsSelected()
        for (metric in listOf("RAIN", "WIND", "AIR", "SCORE")) {
            ui.onNodeWithTag("metric-$metric").performScrollTo().performClick().assertIsSelected()
            ui.onNodeWithTag("metric-help").assertHasClickAction()
            ui.onNodeWithTag("metric-legend").assertExists()
            ui.onNodeWithTag("${metric.lowercase()}-hour-8").assertIsSelected()
        }
        fun compareScore(): String {
            ui.onNodeWithText(app.getString(R.string.when_compare)).assertExists()
            ui.onNodeWithText(app.getString(R.string.when_score)).assertExists()
            return ui.onNodeWithTag("score-hour-8").assertIsSelected().fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
                .first().substringBefore("/100").substringAfterLast(" · ")
        }
        val score = ui.onNodeWithTag("score-hour-8").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
            .first().substringBefore("/100").substringAfterLast(" · ")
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
        ui.onNodeWithTag("score-hour-7").assertIsSelected()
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
        ui.onNodeWithTag("score-hour-0").assertIsSelected()
        ui.onNodeWithTag("score-hour-1").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText(app.getString(R.string.outfit_rain)).assertExists()
        ui.onNodeWithText("Sous la veste", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription(app.getString(R.string.common_settings)).performClick()
        ui.onNodeWithText(app.getString(R.string.outfit_effort_low)).performScrollTo().performClick()
        ui.onNodeWithText(app.getString(R.string.action_apply)).performClick()
        ui.onNodeWithText(app.getString(R.string.outfit_cold)).assertExists()
        ui.onNodeWithTag("score-hour-8").performScrollTo().performClick()
        for (metric in listOf("RAIN", "WIND", "AIR", "SCORE")) {
            ui.onNodeWithTag("metric-$metric").performScrollTo().performClick().assertIsSelected()
            ui.onNodeWithTag("${metric.lowercase()}-hour-8").assertIsSelected()
        }
        ui.onNodeWithText(app.getString(R.string.outfit_rain)).assertDoesNotExist()
        ui.onNodeWithTag("score-hour-23").performScrollTo().performClick().assertIsSelected()
    }
}
