package lk.trainlanka.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.DayOfWeek
import java.time.format.DateTimeParseException

class TimetableTest {
    @Test
    fun parseReadsValidJsonAndIgnoresUnknownFields() {
        val json =
            """
            {
              "version": "2026-10-21",
              "extraField": true,
              "stations": [
                {"id": 56, "name": "Colombo Fort", "province": "Western", "lat": 6.93, "lng": 79.85, "aliases": ["Pettah"], "phone": "0112421281", "unused": 1},
                {"id": 115, "name": "Kandy", "province": "Central", "lat": 7.29, "lng": 80.63, "aliases": [], "phone": null}
              ],
              "trains": [
                {"id": 3, "no": "1005", "type": "Express", "days": ["Mon", "Wed", "Poya", "Holi"], "stops": [[56, 420, 420], [115, 570, 570]]}
              ]
            }
            """.trimIndent()

        val tt = Timetable.parse(json)

        assertEquals("2026-10-21", tt.version)
        assertEquals("Colombo Fort (Pettah)", tt.station(56).label)
        assertEquals("Kandy", tt.station(115).label)
        assertEquals("Colombo Fort → Kandy", tt.routeLabel(Route(56, 115)))
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), tt.trainsById.getValue(3).weekdays)
        assertEquals(
            listOf(Stop(56, 420, 420), Stop(115, 570, 570)),
            tt.trainsById.getValue(3).stopList,
        )
    }

    @Test
    fun parseRejectsEmptyTrainsOrStations() {
        val noTrains =
            """
            {"version":"2026-10-21","stations":[{"id":56,"name":"Colombo Fort","province":"Western","lat":6.93,"lng":79.85,"aliases":[],"phone":null}],"trains":[]}
            """.trimIndent()
        val noStations =
            """
            {"version":"2026-10-21","stations":[],"trains":[{"id":1,"no":"1","type":"Slow","days":["Mon"],"stops":[[56,0,0]]}]}
            """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) { Timetable.parse(noTrains) }
        assertThrows(IllegalArgumentException::class.java) { Timetable.parse(noStations) }
    }

    @Test
    fun parseRejectsInvalidVersionDate() {
        val badDate =
            """
            {
              "version": "21-10-2026",
              "stations": [{"id":56,"name":"Colombo Fort","province":"Western","lat":6.93,"lng":79.85,"aliases":[],"phone":null}],
              "trains": [{"id":1,"no":"1","type":"Slow","days":["Mon"],"stops":[[56,0,0]]}]
            }
            """.trimIndent()

        assertThrows(DateTimeParseException::class.java) { Timetable.parse(badDate) }
    }

    @Test
    fun parseRejectsUnknownStationReferenceInTrain() {
        val badStop =
            """
            {
              "version": "2026-10-21",
              "stations": [{"id":56,"name":"Colombo Fort","province":"Western","lat":6.93,"lng":79.85,"aliases":[],"phone":null}],
              "trains": [{"id":1,"no":"1","type":"Slow","days":["Mon"],"stops":[[56,0,0],[999,30,30]]}]
            }
            """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) { Timetable.parse(badStop) }
    }
}
