package fr.bikeweather

import org.junit.Test
import org.junit.Assume.assumeTrue

class LiveTripTest : ResourceFixture() {
    @Test fun threeWeatherPoints() = kotlinx.coroutines.runBlocking<Unit> {
        // Trois coordonnées publiques fixes pour tester la météo indépendamment d’ORS.
        val points = listOf(Place("Bezons", 48.924, 2.213), Place("La Défense", 48.893, 2.236))
        verifyWeather(CycleRoute(12000.0, points))
    }

    private suspend fun verifyWeather(route: CycleRoute) {
        val series = routeWeather(route)
        val air = routeAir(route)
        val hours = series.first()!!.hours.take(24)
        check(hours.size == 24)
        for (h in hours) {
            val plan = planTrip(route, series, h.time, Ride(speed = 10), air)
            check(plan.stops.size == 3 && plan.stops.all { it.hour?.temp != null && it.hour.risk != null })
            check(plan.advice != null && !plan.partial && plan.aqi != null)
        }
    }

    @Test fun realDirections() = kotlinx.coroutines.runBlocking<Unit> {
        val key = System.getenv("BIKE_APP_CHECK_TOKEN").orEmpty()
        assumeTrue(key.isNotBlank())
        val start = TripRelay.search(key, "Mairie de Bezons, France").first()
        val end = TripRelay.search(key, "Grande Arche, Puteaux, France").first()
        val route = TripRelay.route(key, start, end)
        check(route.metres in 2000.0..25000.0 && route.line.size > 2)
        verifyWeather(route)
    }
}
