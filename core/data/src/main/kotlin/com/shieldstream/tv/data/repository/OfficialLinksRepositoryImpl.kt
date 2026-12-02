package com.shieldstream.tv.data.repository

import com.shieldstream.tv.data.security.TokenStore
import com.shieldstream.tv.domain.OfficialLinksRepository
import com.shieldstream.tv.domain.KeyCheck
import com.shieldstream.tv.model.CatalogItem
import com.shieldstream.tv.model.Episode
import com.shieldstream.tv.model.MediaType
import com.shieldstream.tv.model.PlatformOpening
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfficialLinksRepositoryImpl @Inject constructor(private val store: TokenStore) : OfficialLinksRepository {
    private val cache = android.util.LruCache<String, Pair<Long, JsonObject>>(20)
    private val keyName = "official_streaming_availability_key"

    override fun configured() = !store.getSecret(keyName).isNullOrBlank()
    override fun setKey(key: String?) {
        store.setSecret(keyName, key?.trim()?.takeIf { it.isNotBlank() })
        cache.evictAll()
    }

    override suspend fun checkKey(key: String): KeyCheck = withContext(Dispatchers.IO) {
        val clean = key.trim()
        if (clean.isBlank() || clean.length > 512 || clean.any { it.isWhitespace() }) {
            return@withContext KeyCheck.Invalid("Introduce una clave API válida, sin espacios.")
        }
        var connection: HttpURLConnection? = null
        try {
            val conn = URL("https://api.movieofthenight.com/v4/countries/es").openConnection() as HttpURLConnection
            connection = conn
            conn.connectTimeout = 5000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("X-API-Key", clean)
            conn.setRequestProperty("Accept", "application/json")
            when (conn.responseCode) {
                200 -> KeyCheck.Valid("Conexión correcta · España")
                401, 403 -> KeyCheck.Invalid("Clave no autorizada. Utiliza la clave de developers.movieofthenight.com, no una clave de RapidAPI.")
                429 -> KeyCheck.Invalid("Límite de peticiones alcanzado. Revisa tu plan y vuelve a probar.")
                else -> KeyCheck.Invalid("Servicio no disponible (HTTP ${conn.responseCode}).")
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { KeyCheck.Invalid("No se pudo conectar con Streaming Availability.") }
        finally { connection?.disconnect() }
    }

    override suspend fun links(platform: String, item: CatalogItem, episode: Episode?, mode: PlatformOpening): List<String> = withContext(Dispatchers.IO) {
        if (platform !in setOf("netflix", "prime", "max")) return@withContext emptyList()
        val key = store.getSecret(keyName)?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        val id = item.imdbId?.takeIf { it.matches(Regex("tt[0-9]+")) } ?: item.id.takeIf { it.matches(Regex("[0-9]+")) }?.let {
            (if (item.type == MediaType.TV) "tv/" else "movie/") + it
        } ?: return@withContext emptyList()
        val granularity = if (item.type == MediaType.TV) "episode" else "show"
        val cached = cache.get(id)?.takeIf { System.currentTimeMillis() - it.first < 24 * 60 * 60_000L }?.second
        var connection: HttpURLConnection? = null
        try {
            val root = cached ?: run {
                val encoded = URLEncoder.encode(id, "UTF-8")
                connection = URL("https://api.movieofthenight.com/v4/shows/$encoded?country=es&series_granularity=$granularity&output_language=es").openConnection() as HttpURLConnection
                val conn = checkNotNull(connection)
                conn.connectTimeout = 4000
                conn.readTimeout = 6000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("X-API-Key", key)
                conn.setRequestProperty("Accept", "application/json")
                if (conn.responseCode != 200) {
                    android.util.Log.w("CinefranPlatforms", "Streaming Availability returned HTTP ${conn.responseCode}")
                    return@withContext emptyList()
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                Json.parseToJsonElement(body).jsonObject.also { cache.put(id, System.currentTimeMillis() to it) }
            }
            extractOfficialLinks(root, platform, episode, mode)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyList() }
        finally { connection?.disconnect() }
    }
}

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.objects(key: String): List<JsonObject> = (get(key) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
private fun titleKey(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

internal fun extractOfficialLinks(root: JsonObject, platform: String, episode: Episode?, mode: PlatformOpening): List<String> {
    val serviceId = when (platform) { "netflix" -> "netflix"; "prime" -> "prime"; "max" -> "hbo"; else -> return emptyList() }
    val node = if (episode == null) root else {
        // The API documents ordered arrays but not season/episode numbers. Require the exact title too;
        // never guess from an array offset if specials or missing episodes change the indexing.
        val seasons = root.objects("seasons")
        val season = seasons.firstOrNull { it.string("number")?.toIntOrNull() == episode.season }
            ?: seasons.getOrNull(episode.season - 1) ?: return emptyList()
        val episodes = season.objects("episodes")
        val selected = episodes.firstOrNull { it.string("number")?.toIntOrNull() == episode.number }
            ?: episodes.getOrNull(episode.number - 1) ?: return emptyList()
        val expected = titleKey(episode.title)
        if (expected.isBlank() || titleKey(selected.string("title").orEmpty()) != expected) return emptyList()
        selected
    }
    val offers = (node["streamingOptions"] as? JsonObject)?.get("es") as? JsonArray ?: return emptyList()
    return offers.mapNotNull { it as? JsonObject }.filter {
        it.string("type") == "subscription" &&
            (it["service"] as? JsonObject)?.string("id") == serviceId &&
            (it["addon"] == null || it["addon"] == JsonNull)
    }.flatMap { option ->
        if (mode == PlatformOpening.PLAY) listOfNotNull(option.string("videoLink"), option.string("link"))
        else listOfNotNull(option.string("link"), option.string("videoLink"))
    }.distinct()
}
