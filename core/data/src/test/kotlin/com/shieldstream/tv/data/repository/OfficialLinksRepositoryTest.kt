package com.shieldstream.tv.data.repository

import com.shieldstream.tv.model.Episode
import com.shieldstream.tv.model.PlatformOpening
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OfficialLinksRepositoryTest {
    @Test fun excludesAmazonChannelsAndRentals() {
        val root = Json.parseToJsonElement("""{"streamingOptions":{"es":[{"service":{"id":"prime"},"type":"addon","addon":{"id":"hbo"},"link":"https://www.primevideo.com/detail/123"},{"service":{"id":"hbo"},"type":"subscription","link":"https://play.hbomax.com/movie/123"},{"service":{"id":"hbo"},"type":"rent","link":"wrong"}]}}""").jsonObject
        assertEquals(listOf("https://play.hbomax.com/movie/123"), extractOfficialLinks(root, "max", null, PlatformOpening.PLAY))
        assertEquals(emptyList<String>(), extractOfficialLinks(root, "prime", null, PlatformOpening.PLAY))
    }

    @Test fun selectedEpisodeMustMatchAndPlayLinkComesFirst() {
        val root = Json.parseToJsonElement("""{"seasons":[{"episodes":[{"title":"El inicio","streamingOptions":{"es":[{"service":{"id":"netflix"},"type":"subscription","link":"detail","videoLink":"play"}]}}]}]}""").jsonObject
        assertEquals(listOf("play","detail"), extractOfficialLinks(root, "netflix", Episode(1,1,"El inicio","",null,45), PlatformOpening.PLAY))
        assertEquals(emptyList<String>(), extractOfficialLinks(root, "netflix", Episode(1,1,"Otro título","",null,45), PlatformOpening.PLAY))
    }
}
