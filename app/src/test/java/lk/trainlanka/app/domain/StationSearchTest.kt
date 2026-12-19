package lk.trainlanka.app.domain

import lk.trainlanka.app.data.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationSearchTest {
    private fun station(
        id: Int,
        name: String,
        aliases: List<String> = emptyList(),
    ) = Station(id, name, "Western", null, null, aliases, null)

    @Test
    fun searchStationsReturnsEmptyForBlankOrPunctuationQuery() {
        val stations = listOf(station(1, "Colombo Fort", listOf("Pettah")))

        assertTrue(searchStations(stations, "").isEmpty())
        assertTrue(searchStations(stations, "   ").isEmpty())
        assertTrue(searchStations(stations, "-()").isEmpty())
    }

    @Test
    fun searchStationsRanksMatchesInExpectedOrder() {
        val stations =
            listOf(
                station(7, "Kandy Road"), // name prefix
                station(6, "Old Kandy"), // word prefix
                station(5, "Newkandy"), // substring
                station(4, "Fort", listOf("Kandy")), // exact alias
                station(3, "Harbor", listOf("Kandytown")), // alias prefix
                station(2, "Kandy"), // exact name
                station(1, "Kandi"), // fuzzy (distance 1)
            )

        val matches = searchStations(stations, "kandy")

        assertEquals(
            listOf("Kandy", "Fort", "Kandy Road", "Harbor", "Old Kandy", "Newkandy", "Kandi"),
            matches.map { it.station.name },
        )
        assertEquals(MatchKind.NAME, matches[0].kind)
        assertNull(matches[0].alias)
        assertEquals(MatchKind.ALIAS, matches[1].kind)
        assertEquals("Kandy", matches[1].alias)
        assertEquals(MatchKind.ALIAS, matches[3].kind)
        assertEquals("Kandytown", matches[3].alias)
        assertEquals(MatchKind.FUZZY, matches[6].kind)
    }

    @Test
    fun searchStationsBreaksScoreTiesAlphabetically() {
        val stations =
            listOf(
                station(1, "Galle Road"),
                station(2, "Galle"),
                station(3, "Galle Face"),
            )

        val matches = searchStations(stations, "galle ")

        assertEquals(listOf("Galle", "Galle Face", "Galle Road"), matches.map { it.station.name })
    }

    @Test
    fun searchStationsDisablesFuzzyUnderThreeChars() {
        val stations = listOf(station(1, "Badulla"), station(2, "Banda"))

        assertTrue(searchStations(stations, "bx").isEmpty())
    }

    @Test
    fun searchStationsUsesEditDistanceThresholdsAndTransposition() {
        val stations =
            listOf(
                station(1, "Gampaha"),
                station(2, "Colombo"),
            )

        // Length 5 (limit 1): adjacent transposition 'p'/'a' against "gampa" prefix has distance 1.
        assertEquals(listOf("Gampaha"), searchStations(stations, "gamap").map { it.station.name })
        // Length 5 (limit 1): missing two 'a's in "gampaha" has distance 2 → rejected.
        assertTrue(searchStations(stations, "gmpha").isEmpty())
        // Length 7 (limit 2): transposition 'm'/'b' + substitution 'o'→'x' has distance 2 → accepted.
        assertEquals(listOf("Colombo"), searchStations(stations, "colobmx").map { it.station.name })
    }

    @Test
    fun groupByLetterSortsCaseInsensitivelyAndGroupsUppercase() {
        val stations =
            listOf(
                station(1, "kandy"),
                station(2, "Anuradhapura"),
                station(3, "Colombo Fort"),
                station(4, "Aluthgama"),
                station(5, "Badulla"),
            )

        val grouped = groupByLetter(stations)

        assertEquals(listOf('A', 'B', 'C', 'K'), grouped.keys.toList())
        assertEquals(listOf("Aluthgama", "Anuradhapura"), grouped['A']?.map { it.name })
        assertEquals(listOf("kandy"), grouped['K']?.map { it.name })
    }
}
