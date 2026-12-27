package com.bandlyrics.app

import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    @Test fun fractionsAndRepeatedTagsAreSorted() {
        val lyrics = Lyrics.parse("[ti:Demo]\n[00:04.007][00:01.25]Север\n\n[00:03.01]Юг")
        assertEquals("synced", lyrics.mode)
        assertEquals(listOf(1250L,3010L,4007L), lyrics.lines.map { it.time })
        assertEquals(listOf("Север","Юг","Север"), lyrics.lines.map { it.text })
    }
    @Test fun windowChangesAtExactBoundaryAndAfterSeek() {
        val lyrics = Lyrics.parse("[00:01.00]A\n[00:02.00]B")
        assertEquals(listOf(-1,0,1,1,0), listOf(999L,1000L,2000L,8900L,1200L).map(lyrics::index))
    }
    @Test fun plainTextKeepsOrderAndDropsMetadata() {
        val lyrics = Lyrics.parse("\uFEFF[ar:Demo]\r\n\r\nNorth\r\nSouth")
        assertEquals("plain", lyrics.mode)
        assertEquals(listOf("North","South"), lyrics.lines.map { it.text })
        assertEquals("none", Lyrics.parse("[ti:Demo]\n[00:04.00]").mode)
    }
    @Test fun fileOffsetAdvancesLyric() {
        assertEquals(750L, Lyrics.parse("[offset:+250]\n[00:01.00]Now").lines.single().time)
    }
}
