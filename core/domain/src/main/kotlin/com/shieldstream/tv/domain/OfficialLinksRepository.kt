package com.shieldstream.tv.domain

import com.shieldstream.tv.model.CatalogItem
import com.shieldstream.tv.model.Episode
import com.shieldstream.tv.model.PlatformOpening

interface OfficialLinksRepository {
    fun configured(): Boolean
    suspend fun checkKey(key: String): KeyCheck
    fun setKey(key: String?)
    suspend fun links(platform: String, item: CatalogItem, episode: Episode?, mode: PlatformOpening): List<String>
}
