package com.example.data.research

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.model.VisualReferenceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "VisualRefSearch"
private const val USER_AGENT = "SuyogAiStudio/1.2.0 (Android; OpenVisualReferenceDiscovery)"
private const val CONNECT_TIMEOUT_MS = 8_000
private const val READ_TIMEOUT_MS = 10_000
private const val MAX_IMAGE_BYTES = 2 * 1024 * 1024

sealed interface ReferenceSearchResult {
    data class Success(
        val queryUsed: String,
        val references: List<VisualReferenceItem>,
        val thumbnailsById: Map<String, Bitmap>
    ) : ReferenceSearchResult

    data class NoResults(
        val queryUsed: String,
        val message: String
    ) : ReferenceSearchResult

    data class Unavailable(
        val message: String
    ) : ReferenceSearchResult
}

/**
 * Unlimited, zero-API-key, license-respecting visual reference discovery engine.
 * Cascades across 4 authorized open visual inspiration APIs so users never hit
 * paid API quota walls or get stuck on a single source:
 * 1) Openverse CC/PD API (Flickr, Rawpixel, StockSnap, WordPress Photos — rich modern photography)
 * 2) Art Institute of Chicago Open Access API (CC0 high-aesthetic fine art, portraits, design)
 * 3) NASA Open Image Library API (Public Domain landscapes, atmosphere, sci-fi, lighting)
 * 4) Wikimedia Commons MediaWiki API (Unlimited CC/PD visual fallback)
 *
 * Never scrapes restricted websites (such as Pinterest) and never fabricates placeholder results.
 */
class VisualReferenceSearchService {

    suspend fun searchReferences(
        query: String,
        desiredCount: Int = 4
    ): ReferenceSearchResult = withContext(Dispatchers.IO) {
        val cleanedQuery = sanitizeSearchQuery(query)
        val clampedCount = desiredCount.coerceIn(3, 5)
        if (cleanedQuery.isBlank()) {
            return@withContext ReferenceSearchResult.NoResults(
                queryUsed = "",
                message = "Enter a prompt to discover visual inspiration references."
            )
        }

        val collected = mutableListOf<VisualReferenceItem>()
        val seenUrls = mutableSetOf<String>()
        var anyNetworkSucceeded = false
        var lastErrorMessage: String? = null

        fun appendUnique(items: List<VisualReferenceItem>, cap: Int) {
            for (item in items) {
                if (collected.size >= cap) break
                if (seenUrls.add(item.thumbnailUrl)) {
                    collected.add(item)
                }
            }
        }

        // 1. Primary aesthetic photography & design index: Openverse (CC / Public Domain, no key)
        runCatching {
            val encoded = URLEncoder.encode(cleanedQuery, "UTF-8")
            val endpoint = "https://api.openverse.org/v1/images/" +
                "?q=$encoded&page_size=14&mature=false&license_type=commercial,modification"
            val json = httpGetText(endpoint)
            anyNetworkSucceeded = true
            appendUnique(parseOpenverseResponse(json, maxResults = clampedCount + 2), clampedCount)
        }.onFailure { err ->
            Log.w(TAG, "Openverse search unavailable: ${err.message}")
            lastErrorMessage = err.localizedMessage
        }

        // 2. Art Institute of Chicago CC0 Open Access API (unlimited artistic & editorial imagery)
        if (collected.size < clampedCount) {
            runCatching {
                val encoded = URLEncoder.encode(cleanedQuery, "UTF-8")
                val endpoint = "https://api.artic.edu/api/v1/artworks/search" +
                    "?q=$encoded&limit=10&fields=id,title,artist_title,image_id,is_public_domain"
                val json = httpGetText(endpoint)
                anyNetworkSucceeded = true
                appendUnique(parseArticResponse(json, maxResults = clampedCount + 2), clampedCount)
            }.onFailure { err ->
                Log.w(TAG, "Art Institute CC0 search unavailable: ${err.message}")
                if (lastErrorMessage == null) lastErrorMessage = err.localizedMessage
            }
        }

        // 3. NASA Open Media Library (unlimited Public Domain photography for landscapes/sky/sci-fi)
        if (collected.size < clampedCount) {
            runCatching {
                val encoded = URLEncoder.encode(cleanedQuery, "UTF-8")
                val endpoint = "https://images-api.nasa.gov/search?q=$encoded&media_type=image&page_size=8"
                val json = httpGetText(endpoint)
                anyNetworkSucceeded = true
                appendUnique(parseNasaResponse(json, maxResults = clampedCount + 2), clampedCount)
            }.onFailure { err ->
                Log.w(TAG, "NASA Open Library search unavailable: ${err.message}")
                if (lastErrorMessage == null) lastErrorMessage = err.localizedMessage
            }
        }

        // 4. Wikimedia Commons MediaWiki API (unlimited global fallback)
        if (collected.size < clampedCount) {
            runCatching {
                val encoded = URLEncoder.encode("$cleanedQuery filetype:bitmap", "UTF-8")
                val endpoint = "https://commons.wikimedia.org/w/api.php" +
                    "?action=query&format=json&origin=*" +
                    "&generator=search&gsrnamespace=6&gsrlimit=12&gsrsearch=$encoded" +
                    "&prop=imageinfo&iiprop=url|extmetadata|mime|size&iiurlwidth=512"
                val json = httpGetText(endpoint)
                anyNetworkSucceeded = true
                appendUnique(parseWikimediaResponse(json, maxResults = clampedCount + 2), clampedCount)
            }.onFailure { err ->
                Log.w(TAG, "Wikimedia Commons fallback unavailable: ${err.message}")
                if (lastErrorMessage == null) lastErrorMessage = err.localizedMessage
            }
        }

        if (!anyNetworkSucceeded) {
            return@withContext ReferenceSearchResult.Unavailable(
                message = "Visual reference discovery is currently unavailable (${lastErrorMessage ?: "network error"}). You can retry or generate directly from your prompt."
            )
        }

        if (collected.isEmpty()) {
            return@withContext ReferenceSearchResult.NoResults(
                queryUsed = cleanedQuery,
                message = "No openly licensed visual references matched \"$cleanedQuery\". Continuing with original prompt direction."
            )
        }

        // Download scaled thumbnail bitmaps for multimodal Gemini visual analysis & gallery export
        val thumbnails = mutableMapOf<String, Bitmap>()
        val verifiedRefs = mutableListOf<VisualReferenceItem>()
        for (ref in collected.take(clampedCount)) {
            val bmp = downloadScaledBitmap(ref.thumbnailUrl, maxDimension = 640)
            if (bmp != null) {
                thumbnails[ref.id] = bmp
                verifiedRefs.add(ref)
            }
        }

        if (verifiedRefs.isEmpty()) {
            return@withContext ReferenceSearchResult.Unavailable(
                message = "Reference previews could not be loaded over the network. You can retry or generate directly from your prompt."
            )
        }

        ReferenceSearchResult.Success(
            queryUsed = cleanedQuery,
            references = verifiedRefs,
            thumbnailsById = thumbnails
        )
    }

    private fun httpGetText(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Search service HTTP $code")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadScaledBitmap(urlString: String, maxDimension: Int): Bitmap? {
        if (!urlString.startsWith("https://", ignoreCase = true)) return null
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null

            var sampleSize = 1
            while ((w / sampleSize) > maxDimension || (h / sampleSize) > maxDimension) {
                sampleSize *= 2
            }
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to download reference thumbnail: ${e.message}")
            null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private val ALLOWED_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

        fun sanitizeSearchQuery(raw: String): String {
            return raw.replace(Regex("[\\r\\n\\t]+"), " ")
                .replace(Regex("[^\\p{L}\\p{N}\\s\\-,]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(90)
        }

        /**
         * Builds an authorized HTTPS Pinterest Explore search URL so users can optionally
         * open Pinterest in their browser/app for extra visual moodboard inspiration without scraping.
         */
        fun buildPinterestExploreUrl(rawQuery: String): String {
            val clean = sanitizeSearchQuery(rawQuery)
            if (clean.isBlank()) return "https://www.pinterest.com/ideas/"
            val encoded = URLEncoder.encode(clean, "UTF-8")
            return "https://www.pinterest.com/search/pins/?q=$encoded"
        }

        fun stripHtmlTags(raw: String): String {
            return raw.replace(Regex("<[^>]*>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun isAuthorizedOpenLicense(licenseRaw: String): Boolean {
            val normalized = licenseRaw.lowercase().trim()
            if (normalized.isEmpty()) return false
            if (normalized.contains("fair use") || normalized.contains("copyrighted")) return false
            return normalized.contains("cc") ||
                normalized.contains("public domain") ||
                normalized.contains("pd") ||
                normalized.contains("gfdl") ||
                normalized.contains("open") ||
                normalized.contains("attribution")
        }

        fun parseOpenverseResponse(rawJson: String, maxResults: Int = 5): List<VisualReferenceItem> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val items = root.optJSONArray("results") ?: return emptyList()
            val results = mutableListOf<VisualReferenceItem>()

            for (i in 0 until items.length()) {
                if (results.size >= maxResults) break
                val obj = items.optJSONObject(i) ?: continue
                val id = obj.optString("id", "ov_$i")
                val thumbUrl = obj.optString("thumbnail", "").ifBlank { obj.optString("url", "") }
                if (!thumbUrl.startsWith("https://")) continue

                val width = obj.optInt("width", 512)
                val height = obj.optInt("height", 512)
                if (width in 1..249 || height in 1..249) continue

                val licenseCode = obj.optString("license", "").uppercase()
                val licenseVersion = obj.optString("license_version", "")
                val licenseLabel = when {
                    licenseCode == "CC0" || licenseCode == "PDM" -> "Public Domain ($licenseCode)"
                    licenseCode.isNotBlank() -> "CC $licenseCode $licenseVersion".trim()
                    else -> ""
                }
                if (!isAuthorizedOpenLicense(licenseLabel)) continue

                val sourceUrl = obj.optString("foreign_landing_url", "")
                    .ifBlank { obj.optString("url", "https://openverse.org") }
                val title = obj.optString("title", "Openverse Inspiration")
                    .ifBlank { "Openverse Inspiration" }
                    .take(80)
                val creator = obj.optString("creator", "Openverse Creator")
                    .ifBlank { "Openverse Creator" }
                    .take(60)
                val sourceLabel = obj.optString("source", "").trim()
                    .replaceFirstChar { it.uppercase() }
                    .ifBlank { "Openverse" }

                results.add(
                    VisualReferenceItem(
                        id = "ov_$id",
                        title = title,
                        thumbnailUrl = thumbUrl,
                        sourcePageUrl = sourceUrl,
                        licenseName = licenseLabel.take(36),
                        author = creator,
                        provider = "Openverse · $sourceLabel",
                        width = width,
                        height = height,
                        isSelectedByAi = true
                    )
                )
            }
            return results
        }

        fun parseArticResponse(rawJson: String, maxResults: Int = 5): List<VisualReferenceItem> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val data = root.optJSONArray("data") ?: return emptyList()
            val results = mutableListOf<VisualReferenceItem>()

            for (i in 0 until data.length()) {
                if (results.size >= maxResults) break
                val obj = data.optJSONObject(i) ?: continue
                if (!obj.optBoolean("is_public_domain", false)) continue
                val imageId = obj.optString("image_id", "").trim()
                if (imageId.isBlank() || imageId.equals("null", ignoreCase = true)) continue
                val artworkId = obj.optInt("id", i)
                val title = obj.optString("title", "Fine Art Inspiration").trim().ifBlank { "Fine Art Inspiration" }.take(80)
                val artist = obj.optString("artist_title", "Public Domain Artist").trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?.take(60) ?: "Public Domain Artist"

                val thumbUrl = "https://www.artic.edu/iiif/2/$imageId/full/600,/0/default.jpg"
                val sourcePageUrl = "https://www.artic.edu/artworks/$artworkId"

                results.add(
                    VisualReferenceItem(
                        id = "artic_$artworkId",
                        title = title,
                        thumbnailUrl = thumbUrl,
                        sourcePageUrl = sourcePageUrl,
                        licenseName = "CC0 Public Domain",
                        author = artist,
                        provider = "Art Institute Open",
                        width = 600,
                        height = 600,
                        isSelectedByAi = true
                    )
                )
            }
            return results
        }

        fun parseNasaResponse(rawJson: String, maxResults: Int = 5): List<VisualReferenceItem> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val items = root.optJSONObject("collection")?.optJSONArray("items") ?: return emptyList()
            val results = mutableListOf<VisualReferenceItem>()

            for (i in 0 until items.length()) {
                if (results.size >= maxResults) break
                val item = items.optJSONObject(i) ?: continue
                val dataArr = item.optJSONArray("data") ?: continue
                val linksArr = item.optJSONArray("links") ?: continue
                if (dataArr.length() == 0 || linksArr.length() == 0) continue

                val meta = dataArr.optJSONObject(0) ?: continue
                val linkObj = linksArr.optJSONObject(0) ?: continue
                val thumbUrl = linkObj.optString("href", "").trim()
                if (!thumbUrl.startsWith("https://")) continue

                val nasaId = meta.optString("nasa_id", "nasa_$i").trim().ifBlank { "nasa_$i" }
                val title = meta.optString("title", "NASA Visual Reference").trim().ifBlank { "NASA Visual Reference" }.take(80)
                val center = meta.optString("center", "NASA").trim().ifBlank { "NASA" }.take(40)

                results.add(
                    VisualReferenceItem(
                        id = "nasa_$nasaId",
                        title = title,
                        thumbnailUrl = thumbUrl,
                        sourcePageUrl = "https://images.nasa.gov/details/$nasaId",
                        licenseName = "Public Domain (NASA)",
                        author = center,
                        provider = "NASA Open Library",
                        width = 600,
                        height = 450,
                        isSelectedByAi = true
                    )
                )
            }
            return results
        }

        fun parseWikimediaResponse(rawJson: String, maxResults: Int = 5): List<VisualReferenceItem> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val keys = pages.keys()
            val results = mutableListOf<VisualReferenceItem>()

            while (keys.hasNext() && results.size < maxResults) {
                val key = keys.next()
                val page = pages.optJSONObject(key) ?: continue
                val imageInfoArr = page.optJSONArray("imageinfo") ?: continue
                if (imageInfoArr.length() == 0) continue
                val info = imageInfoArr.optJSONObject(0) ?: continue

                val mime = info.optString("mime", "").lowercase()
                if (mime !in ALLOWED_MIMES) continue

                val width = info.optInt("width", 0)
                val height = info.optInt("height", 0)
                if (width < 250 || height < 250) continue

                val thumbUrl = info.optString("thumburl", "").ifBlank { info.optString("url", "") }
                if (!thumbUrl.startsWith("https://")) continue

                val sourcePageUrl = info.optString("descriptionurl", "")
                    .ifBlank { "https://commons.wikimedia.org" }

                val meta = info.optJSONObject("extmetadata")
                val licenseRaw = stripHtmlTags(
                    meta?.optJSONObject("LicenseShortName")?.optString("value").orEmpty()
                )
                if (!isAuthorizedOpenLicense(licenseRaw)) continue

                val artist = stripHtmlTags(
                    meta?.optJSONObject("Artist")?.optString("value").orEmpty()
                ).ifBlank { "Wikimedia Contributor" }.take(60)

                val rawTitle = page.optString("title", "Reference")
                    .removePrefix("File:")
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .trim()
                    .ifBlank { "Visual Reference" }
                    .take(80)

                results.add(
                    VisualReferenceItem(
                        id = "wm_$key",
                        title = rawTitle,
                        thumbnailUrl = thumbUrl,
                        sourcePageUrl = sourcePageUrl,
                        licenseName = licenseRaw.take(36),
                        author = artist,
                        provider = "Wikimedia Commons",
                        width = width,
                        height = height,
                        isSelectedByAi = true
                    )
                )
            }
            return results
        }
    }
}
