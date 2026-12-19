package lk.trainlanka.app.domain

import lk.trainlanka.app.data.Route
import lk.trainlanka.app.data.Station
import lk.trainlanka.app.data.Timetable
import lk.trainlanka.app.data.Train
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TripsTest {
    private val fort = Station(56, "Colombo Fort", "Western", 6.93, 79.85, listOf("Pettah"), null)
    private val gampaha = Station(83, "Gampaha", "Western", 7.09, 80.00, emptyList(), null)
    private val kandy = Station(115, "Kandy", "Central", 7.29, 80.63, emptyList(), null)

    @Test
    fun hasDirectTrainsMatchesForwardOrderOnly() {
        val tt =
            Timetable(
                version = "2026-10-21",
                stations = listOf(fort, gampaha, kandy),
                trains =
                    listOf(
                        Train(
                            1,
                            "1005",
                            "Express",
                            listOf("Mon"),
                            listOf(listOf(56, 420, 420), listOf(83, 450, 452), listOf(115, 570, 570)),
                        ),
                    ),
            )

        assertTrue(hasDirectTrains(tt, Route(56, 115)))
        assertTrue(hasDirectTrains(tt, Route(83, 115)))
        assertFalse(hasDirectTrains(tt, Route(115, 56)))
        assertFalse(hasDirectTrains(tt, Route(56, 999)))
    }

    @Test
    fun tripsOnSortsByDepartureAndComputesDuration() {
        val tt =
            Timetable(
                version = "2026-10-21",
                stations = listOf(fort, kandy),
                trains =
                    listOf(
                        Train(2, "1015", "Slow", listOf("Mon"), listOf(listOf(56, 540, 540), listOf(115, 760, 760))),
                        Train(1, "1005", "Express", listOf("Mon"), listOf(listOf(56, 420, 420), listOf(115, 570, 570))),
                    ),
            )

        val trips = tripsOn(tt, Route(56, 115), LocalDate.of(2026, 12, 21))

        assertEquals(listOf("1005", "1015"), trips.map { it.train.no })
        assertEquals(150L, trips[0].minutes)
        assertEquals(220L, trips[1].minutes)
        assertEquals(0, trips[0].fromIndex)
        assertEquals(1, trips[0].toIndex)
    }

    @Test
    fun tripsOnFiltersByWeekdayAndIgnoresHolidayTokens() {
        val tt =
            Timetable(
                version = "2026-10-21",
                stations = listOf(fort, kandy),
                trains =
                    listOf(
                        Train(1, "1005", "Express", listOf("Mon", "Poya"), listOf(listOf(56, 420, 420), listOf(115, 570, 570))),
                        Train(2, "9999", "Special", listOf("Poya", "Holi"), listOf(listOf(56, 480, 480), listOf(115, 630, 630))),
                    ),
            )

        val monday = tripsOn(tt, Route(56, 115), LocalDate.of(2026, 12, 21))
        val tuesday = tripsOn(tt, Route(56, 115), LocalDate.of(2026, 12, 22))

        assertEquals(listOf("1005"), monday.map { it.train.no })
        assertTrue(tuesday.isEmpty())
    }

    @Test
    fun tripsOnIncludesOvernightTrainStartedPreviousDay() {
        // Starts Mon 22:00 (1320), departs Gampaha Tue 00:30 (1470), arrives Kandy Tue 03:00 (1620).
        val overnight =
            Train(
                id = 10,
                no = "1045",
                type = "Express",
                days = listOf("Mon"),
                stops = listOf(listOf(56, 1320, 1320), listOf(83, 1468, 1470), listOf(115, 1620, 1620)),
            )
        val tt = Timetable("2026-10-21", listOf(fort, gampaha, kandy), listOf(overnight))

        val tuesday = tripsOn(tt, Route(83, 115), LocalDate.of(2026, 12, 22))
        val wednesday = tripsOn(tt, Route(83, 115), LocalDate.of(2026, 12, 23))

        assertEquals(1, tuesday.size)
        assertEquals(LocalDate.of(2026, 12, 21), tuesday[0].startDate)
        assertEquals(LocalDateTime.of(2026, 12, 22, 0, 30), tuesday[0].dep)
        assertEquals(LocalDateTime.of(2026, 12, 22, 3, 0), tuesday[0].arr)
        assertEquals(150L, tuesday[0].minutes)
        assertTrue(wednesday.isEmpty())
    }

    @Test
    fun upcomingRollsOverToNextServiceDayWithinWeek() {
        val tt =
            Timetable(
                version = "2026-10-21",
                stations = listOf(fort, kandy),
                trains = listOf(Train(1, "1005", "Express", listOf("Thu"), listOf(listOf(56, 420, 420), listOf(115, 570, 570)))),
            )

        val result = upcoming(tt, Route(56, 115), LocalDate.of(2026, 12, 21))

        assertTrue(result.today.isEmpty())
        assertEquals(LocalDate.of(2026, 12, 24), result.nextDay)
        assertEquals(listOf("1005"), result.nextDayTrips.map { it.train.no })
    }

    @Test
    fun upcomingReturnsNullNextDayWhenRouteHasNoService() {
        val tt = Timetable("2026-10-21", listOf(fort, kandy), emptyList())

        val result = upcoming(tt, Route(56, 115), LocalDate.of(2026, 12, 21))

        assertTrue(result.today.isEmpty())
        assertNull(result.nextDay)
        assertTrue(result.nextDayTrips.isEmpty())
    }

    @Test
    fun nextDeparturesIncludesExactNowExcludesPastAndRollsOver() {
        val tt =
            Timetable(
                version = "2026-10-21",
                stations = listOf(fort, kandy),
                trains =
                    listOf(
                        Train(1, "1001", "Slow", listOf("Mon", "Tue"), listOf(listOf(56, 420, 420), listOf(115, 570, 570))),
                        Train(2, "1002", "Express", listOf("Mon", "Tue"), listOf(listOf(56, 480, 480), listOf(115, 630, 630))),
                        Train(3, "1003", "Express", listOf("Mon", "Tue"), listOf(listOf(56, 540, 540), listOf(115, 690, 690))),
                    ),
            )

        val now = LocalDateTime.of(2026, 12, 21, 8, 0)
        val result = nextDepartures(tt, Route(56, 115), now, count = 3)

        assertEquals(
            listOf(
                LocalDateTime.of(2026, 12, 21, 8, 0),
                LocalDateTime.of(2026, 12, 21, 9, 0),
                LocalDateTime.of(2026, 12, 22, 7, 0),
            ),
            result.map { it.dep },
        )
    }
}
