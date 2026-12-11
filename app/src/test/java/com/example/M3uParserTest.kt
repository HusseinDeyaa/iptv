package com.example

import com.example.data.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    @Test
    fun `parses standard extinf playlist with attributes and directives`() {
        val sample = "\uFEFF#EXTM3U\n" +
            "#EXTINF:-1 tvg-id=\"ch1\" tvg-name=\"Al Jazeera\" tvg-logo=\"https://example.com/aj.png\" group-title=\"أخبار\",الجزيرة\n" +
            "#EXTVLCOPT:http-user-agent=VLC\n" +
            "https://live.example.com/aj/index.m3u8\n" +
            "#EXTINF:-1,Sports HD\n" +
            "http://stream.example.com/sports.ts\n"

        val channels = M3uParser.parse(sample)

        assertEquals(2, channels.size)
        assertEquals(1, channels[0].number)
        assertEquals("الجزيرة", channels[0].name)
        assertEquals("أخبار", channels[0].groupTitle)
        assertEquals("https://example.com/aj.png", channels[0].logoUrl)
        assertEquals("https://live.example.com/aj/index.m3u8", channels[0].streamUrl)

        assertEquals(2, channels[1].number)
        assertEquals("Sports HD", channels[1].name)
        assertEquals("عامة", channels[1].groupTitle)
        assertNull(channels[1].logoUrl)
        assertEquals("http://stream.example.com/sports.ts", channels[1].streamUrl)
    }
}
