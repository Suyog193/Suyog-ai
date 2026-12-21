package com.example.data.research

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "GoogleImageRefResearcher"

/**
 * Verified real-world subject reference discovered via Google / Wikipedia / DuckDuckGo
 * before generating an AI image so likeness, outfit, architecture, and iconic details are accurate.
 */
data class GoogleSubjectReference(
    val queryUsed: String,
    val canonicalTitle: String,
    val shortIdentity: String,
    val visualContextSummary: String,
    val sourceBadge: String,
    val thumbnailUrl: String? = null
)

/**
 * Pre-generation "Search Google to identify who/what this is" engine for AI Image Generation.
 *
 * Flow:
 * 1. Extracts the clean subject/entity from English, Hindi, or Hinglish prompts
 *    (e.g., "Virat Kohli stadium me batting photo banao" -> "Virat Kohli").
 * 2. Runs parallel live lookups within a tight ~2.4s latency budget:
 *    - LiveWebSearchService (Google Custom Search API when configured + DuckDuckGo + Wikipedia Search)
 *    - Wikipedia REST Summary API (canonical entity title, short identity, clean visual extract)
 * 3. Validates relevance so unrelated subjects are NEVER injected into the image prompt.
 * 4. Produces a crisp visual identity grounding string that preserves the user's exact pose/scene/style
 *    while giving image models accurate real-world subject details.
 */
object GoogleImageReferenceResearcher {

    private const val RESEARCH_TIMEOUT_MS = 2_400L
    private const val CONNECT_TIMEOUT_MS = 1_500
    private const val READ_TIMEOUT_MS = 1_900
    private const val MAX_CACHE_ENTRIES = 40

    private val referenceCache = ConcurrentHashMap<String, GoogleSubjectReference>()

    private val FILLER_PHRASES = listOf(
        "generate an image of", "generate image of", "create an image of", "create image of",
        "make an image of", "make a photo of", "draw a picture of", "draw an image of",
        "photo banao", "photo bana do", "image banao", "image generate karo", "tasveer banao",
        "picture banao", "pic banao", "wallpaper banao", "portrait banao", "drawing banao",
        "ki photo", "ka photo", "ke photo", "ki image", "ka image", "ki tasveer",
        "ultra realistic", "photorealistic", "hyper realistic", "highly detailed", "cinematic lighting",
        "studio lighting", "8k uhd", "4k uhd", "ultra hd", "masterpiece", "best quality",
        "high quality", "full hd", "real photo", "dslr photo"
    )

    private val FILLER_TOKENS = setOf(
        "a", "an", "the", "of", "in", "on", "at", "with", "and", "or", "for", "to", "from", "by",
        "make", "create", "generate", "draw", "paint", "show", "give", "me", "please", "pls",
        "image", "photo", "picture", "pic", "wallpaper", "poster", "portrait", "art", "artwork",
        "banao", "bana", "karo", "dikhao", "chahiye", "ek", "mein", "me", "par", "pe", "ke", "ki", "ka",
        "sath", "saath", "hua", "hue", "hui", "wali", "wala", "wale",
        "4k", "8k", "hd", "uhd", "hdr", "raw", "dslr", "cinematic", "realistic", "hyperrealistic",
        "photorealistic", "detailed", "stunning", "beautiful", "epic", "amazing", "best", "cool",
        "looking", "standing", "sitting", "smiling", "posing", "wearing", "holding", "playing",
        "batting", "bowling", "flying", "running", "walking", "riding", "fighting", "dancing",
        "sunset", "sunrise", "night", "morning", "stadium", "background", "style", "anime", "cartoon",
        "3d", "render", "digital", "oil", "painting", "sketch", "cyberpunk", "neon", "studio"
    )

    private val GENERIC_NON_ENTITY_SUBJECTS = setOf(
        "boy", "girl", "man", "woman", "person", "kid", "child", "baby", "family", "couple",
        "cat", "dog", "bird", "tree", "flower", "mountain", "river", "ocean", "sky", "cloud",
        "house", "room", "car", "bike", "city", "street", "forest", "garden", "abstract", "pattern",
        "gradient", "texture", "circle", "square", "shape", "logo", "icon"
    )

    /**
     * Pure helper: extracts the primary searchable real-world subject/entity from an English/Hindi/Hinglish
     * image prompt (e.g., "Virat Kohli batting in cricket stadium 4K photo banao" -> "Virat Kohli").
     */
    fun extractPrimarySubjectQuery(rawPrompt: String): String {
        var cleaned = rawPrompt
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("[,;|/()\\[\\]{}\"'!?]+"), " ")
            .trim()
        if (cleaned.isBlank()) return ""

        // Strip known multi-word generation command phrases (case-insensitive)
        for (phrase in FILLER_PHRASES) {
            cleaned = cleaned.replace(Regex("\\b${Regex.escape(phrase)}\\b", RegexOption.IGNORE_CASE), " ")
        }

        // Split on scene/action prepositions to isolate the main subject when prompt has a scene clause
        val subjectClause = cleaned
            .split(
                Regex(
                    "\\s+(?:in\\s+a|in\\s+the|at\\s+a|at\\s+the|on\\s+a|on\\s+the|with\\s+a|wearing|holding|playing|batting|bowling|standing|sitting|riding|flying|fighting|dancing|mein|me\\s+batting|ke\\s+sath|ke\\s+saath)\\b",
                    RegexOption.IGNORE_CASE
                ),
                limit = 2
            )
            .firstOrNull()
            .orEmpty()
            .trim()

        val sourceForTokens = if (subjectClause.length >= 3) subjectClause else cleaned
        val tokens = sourceForTokens
            .split(Regex("\\s+"))
            .map { it.trim('.', ':', '-', '_') }
            .filter { it.length >= 2 }

        // Prefer consecutive capitalized proper-noun tokens if present (e.g., "Virat Kohli", "Taj Mahal")
        val properRun = mutableListOf<String>()
        for (token in tokens) {
            val lower = token.lowercase()
            if (lower in FILLER_TOKENS) {
                if (properRun.isNotEmpty()) break
                continue
            }
            val startsUpper = token.first().isUpperCase()
            if (startsUpper) {
                properRun.add(token)
                if (properRun.size >= 4) break
            } else if (properRun.isNotEmpty()) {
                break
            }
        }
        if (properRun.isNotEmpty()) {
            val candidate = properRun.joinToString(" ").trim()
            if (candidate.lowercase() !in GENERIC_NON_ENTITY_SUBJECTS) {
                return candidate
            }
        }

        // Fallback: keep top meaningful non-filler tokens (handles all-lowercase prompts like "virat kohli photo banao")
        val meaningful = tokens
            .filter { it.lowercase() !in FILLER_TOKENS }
            .take(4)

        val candidate = meaningful.joinToString(" ").trim()
        if (candidate.length < 3 || candidate.lowercase() in GENERIC_NON_ENTITY_SUBJECTS) {
            return ""
        }
        return candidate
    }

    /**
     * Pure helper: cleans and condenses raw Google/Wikipedia text snippets into concise, visual-safe
     * identity context (strips URLs, citation brackets, excessive dates, and enforces a crisp length cap).
     */
    fun summarizeReferenceForVisualPrompt(
        canonicalTitle: String,
        shortIdentity: String,
        rawSummary: String
    ): String {
        val cleanedSummary = rawSummary
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("\\[[0-9a-zA-Z]+\\]"), "")
            .replace(Regex("\\([^)]{0,45}\\d{4}[^)]{0,45}\\)"), "") // drop birth/date parentheticals
            .replace(Regex("\\s+"), " ")
            .trim()

        val firstSentence = cleanedSummary
            .split(Regex("(?<=[.!?])\\s+"))
            .firstOrNull { it.length >= 18 }
            ?: cleanedSummary

        val conciseExtract = firstSentence.take(165).trimEnd(',', ';', ':', ' ')
        val identityPart = shortIdentity.trim().take(72)

        return buildString {
            if (canonicalTitle.isNotBlank()) {
                append(canonicalTitle.trim())
            }
            if (identityPart.isNotBlank() && !canonicalTitle.contains(identityPart, ignoreCase = true)) {
                if (isNotEmpty()) append(" (")
                append(identityPart)
                append(")")
            }
            if (conciseExtract.isNotBlank()) {
                if (isNotEmpty()) append(" — ")
                append(conciseExtract)
            }
        }.trim().take(240)
    }

    /**
     * Pure helper: verifies that a discovered title/summary actually relates to the user's extracted subject
     * so we never inject an unrelated Wikipedia/Google article into the image prompt.
     */
    fun isRelevantSubjectMatch(query: String, title: String, summary: String): Boolean {
        val queryWords = query.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in FILLER_TOKENS }
        if (queryWords.isEmpty()) return false
        val haystack = "${title.lowercase()} ${summary.lowercase()}"
        val matchedCount = queryWords.count { haystack.contains(it) }
        return if (queryWords.size == 1) {
            matchedCount == 1
        } else {
            matchedCount >= 1 && (title.lowercase().let { t -> queryWords.any { t.contains(it) } } || matchedCount >= 2)
        }
    }

    /**
     * Pure helper: merges Google/Wikipedia verified subject identity context into the enhanced prompt
     * without overwriting the user's requested scene, action, pose, or artistic style.
     */
    fun buildGroundedVisualPrompt(
        baseEnhancedPrompt: String,
        stylePreset: String,
        reference: GoogleSubjectReference?
    ): String {
        val base = baseEnhancedPrompt.trim()
        if (reference == null || reference.visualContextSummary.isBlank()) return base

        val alreadyMentioned = base.contains("Authentic real-world reference", ignoreCase = true)
        if (alreadyMentioned) return base

        val styleNote = stylePreset.trim().takeIf { it.isNotBlank() && !base.contains(it, ignoreCase = true) }
        return buildString {
            append(base)
            append(". Authentic real-world reference for accurate likeness & iconic details: ")
            append(reference.visualContextSummary)
            if (styleNote != null) {
                append(". Style direction: ")
                append(styleNote)
            }
        }.take(760)
    }

    /**
     * Runs live parallel Google Custom Search + DuckDuckGo + Wikipedia identity research
     * for the image prompt's subject within a strict ~2.4s timeout.
     * Returns `null` gracefully if offline, generic prompt, or no relevant entity found.
     */
    suspend fun researchSubjectOnGoogle(rawPrompt: String): GoogleSubjectReference? {
        val query = extractPrimarySubjectQuery(rawPrompt)
        if (query.isBlank()) return null

        val cacheKey = query.lowercase()
        referenceCache[cacheKey]?.let { return it }

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(RESEARCH_TIMEOUT_MS) {
                coroutineScope {
                    val webDeferred = async {
                        runCatching {
                            LiveWebSearchService.searchQuickContext(
                                rawQuery = "who is $query appearance",
                                forceSearch = true
                            )
                        }.getOrNull()
                    }
                    val wikiDeferred = async {
                        runCatching { fetchWikipediaEntitySummary(query) }.getOrNull()
                    }

                    val wiki = wikiDeferred.await()
                    val web = webDeferred.await()

                    val bestWebSnippet = web?.snippets?.firstOrNull { snippet ->
                        isRelevantSubjectMatch(query, snippet.title, snippet.summary)
                    }
                    val webSourceLabel = web?.sourceSummaryLabel().orEmpty()

                    val reference = when {
                        wiki != null && isRelevantSubjectMatch(query, wiki.title, "${wiki.description} ${wiki.extract}") -> {
                            val combinedSummary = summarizeReferenceForVisualPrompt(
                                canonicalTitle = wiki.title,
                                shortIdentity = wiki.description,
                                rawSummary = wiki.extract.ifBlank { bestWebSnippet?.summary.orEmpty() }
                            )
                            val badge = if (webSourceLabel.contains("Google", ignoreCase = true)) {
                                "Google Search • Wikipedia"
                            } else {
                                "Google Ref • Wikipedia"
                            }
                            GoogleSubjectReference(
                                queryUsed = query,
                                canonicalTitle = wiki.title,
                                shortIdentity = wiki.description.ifBlank { "Verified Subject" },
                                visualContextSummary = combinedSummary,
                                sourceBadge = badge,
                                thumbnailUrl = wiki.thumbnailUrl
                            )
                        }

                        bestWebSnippet != null -> {
                            val combinedSummary = summarizeReferenceForVisualPrompt(
                                canonicalTitle = bestWebSnippet.title.ifBlank { query },
                                shortIdentity = bestWebSnippet.source,
                                rawSummary = bestWebSnippet.summary
                            )
                            GoogleSubjectReference(
                                queryUsed = query,
                                canonicalTitle = bestWebSnippet.title.ifBlank { query },
                                shortIdentity = bestWebSnippet.source,
                                visualContextSummary = combinedSummary,
                                sourceBadge = webSourceLabel.ifBlank { "Google Web Ref" },
                                thumbnailUrl = null
                            )
                        }

                        else -> null
                    }

                    if (reference != null) {
                        if (referenceCache.size >= MAX_CACHE_ENTRIES) {
                            referenceCache.clear()
                        }
                        referenceCache[cacheKey] = reference
                    }
                    reference
                }
            }
        }
    }

    private data class WikiSummaryPayload(
        val title: String,
        val description: String,
        val extract: String,
        val thumbnailUrl: String?
    )

    private fun fetchWikipediaEntitySummary(query: String): WikiSummaryPayload? {
        // Step 1: Search Wikipedia for the exact canonical article title
        val encodedSearch = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedSearch&srlimit=1&utf8=1&format=json"
        val searchRaw = httpGetText(searchUrl) ?: return null
        val searchArr = JSONObject(searchRaw).optJSONObject("query")?.optJSONArray("search") ?: return null
        if (searchArr.length() == 0) return null
        val matchedTitle = searchArr.optJSONObject(0)?.optString("title")?.trim().orEmpty()
        if (matchedTitle.isBlank()) return null

        // Step 2: Fetch REST page summary (canonical title, short description, clean extract, thumbnail)
        val encodedTitle = URLEncoder.encode(matchedTitle.replace(' ', '_'), "UTF-8")
        val summaryUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"
        val summaryRaw = httpGetText(summaryUrl) ?: return null
        val root = JSONObject(summaryRaw)
        if (root.optString("type").equals("disambiguation", ignoreCase = true)) {
            return null
        }
        val title = root.optString("title", matchedTitle).trim()
        val description = root.optString("description", "").trim()
        val extract = root.optString("extract", "").trim()
        val thumb = root.optJSONObject("thumbnail")?.optString("source")?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

        if (extract.isBlank() && description.isBlank()) return null
        return WikiSummaryPayload(
            title = title,
            description = description,
            extract = extract,
            thumbnailUrl = thumb
        )
    }

    private fun httpGetText(urlString: String): String? {
        if (!urlString.startsWith("https://", ignoreCase = true)) return null
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SuyogAIStudio/1.0 (Android; ImageReferenceResearch)")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(2048)
                var total = 0
                while (total < 120_000) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    total += read
                }
                sb.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Reference HTTP fetch skipped: ${e.message}")
            null
        } finally {
            conn.disconnect()
        }
    }
}
