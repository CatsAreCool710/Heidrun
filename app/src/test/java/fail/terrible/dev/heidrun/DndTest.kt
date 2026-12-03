/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package fail.terrible.dev.heidrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** Heidrun's /dnd and who gets through it. */
class DndTest {

    private val zone = ZoneId.of("UTC")
    // 2026-11-27 10:00 UTC.
    private val now = ZonedDateTime.of(2026, 11, 27, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun aloneItToggles() {
        assertEquals(DndRequest.Toggle(away = false), parseDnd("", now, zone))
        assertEquals(DndRequest.Toggle(away = true), parseDnd("-a", now, zone))
        assertEquals(DndRequest.Off, parseDnd("off", now, zone))
    }

    @Test
    fun forAWhile() {
        assertEquals(DndRequest.On(now + 30 * 60_000L, false), parseDnd("30", now, zone))
        assertEquals(DndRequest.On(now + 2 * 3_600_000L, true), parseDnd("2h -a", now, zone))
        assertEquals(DndRequest.On(now + 86_400_000L, false), parseDnd("1d", now, zone))
        assertEquals(DndRequest.Bad, parseDnd("0", now, zone))
        assertEquals(DndRequest.Bad, parseDnd("soon", now, zone))
    }

    @Test
    fun untilAClockTime() {
        val today = ZonedDateTime.of(2026, 11, 27, 14, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(DndRequest.On(today, false), parseDnd("until 14:30", now, zone))
        // Already past today: tomorrow.
        val tomorrow = ZonedDateTime.of(2026, 11, 28, 9, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(DndRequest.On(tomorrow, false), parseDnd("until 9:05", now, zone))
        assertEquals(DndRequest.Bad, parseDnd("until 25:00", now, zone))
    }

    @Test
    fun choosingWhoGetsThrough() {
        assertEquals(DndRequest.Allow("alice"), parseDnd("allow alice", now, zone))
        assertEquals(DndRequest.Deny("alice"), parseDnd("deny alice", now, zone))
        assertEquals(DndRequest.ListAllowed, parseDnd("list", now, zone))
        assertEquals(DndRequest.Bad, parseDnd("allow", now, zone))
    }

    @Test
    fun whoGetsThrough() {
        assertTrue(dndLetsThrough(allowPrivate = true, allowNicks = emptyList(), from = "bob", isPrivate = true))
        assertFalse(dndLetsThrough(allowPrivate = false, allowNicks = emptyList(), from = "bob", isPrivate = true))
        assertTrue(dndLetsThrough(allowPrivate = false, allowNicks = listOf("Alice"), from = "alice", isPrivate = false))
        assertFalse(dndLetsThrough(allowPrivate = true, allowNicks = listOf("Alice"), from = "bob", isPrivate = false))
        assertFalse(dndLetsThrough(allowPrivate = true, allowNicks = listOf("Alice"), from = null, isPrivate = false))
    }

    @Test
    fun onUntilItsTime() {
        assertTrue(dndOn(DND_UNTIL_OFF, now))
        assertTrue(dndOn(now + 1, now))
        assertFalse(dndOn(now, now))
        assertFalse(dndOn(0L, now))
    }
}
