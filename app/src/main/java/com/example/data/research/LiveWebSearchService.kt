package com.example.data.research

import android.util.Log
import com.example.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

data class LiveWebSnippet(
    val title: String,
    val summary: String,
    val source: String
)

data class LiveWebContext(
    val query: String,
    val snippets: List<LiveWebSnippet>
) {
    fun toPromptContextBlock(): String {
        if (snippets.isEmpty()) return ""
        return buildString {
            appendLine("LIVE INTERNET SEARCH CONTEXT (real-time web facts fetched just now — use these to give an accurate, direct answer within 3-5 seconds):")
            snippets.take(3).forEachIndexed { index, item ->
                appendLine("${index + 1}. [${item.source}] ${item.title}: ${item.summary}")
            }
        }.trim()
    }

    fun sourceSummaryLabel(): String {
        val sources = snippets.map { it.source }.distinct().take(2)
        return if (sources.isEmpty()) "" else sources.joinToString(" • ")
    }
}

/**
 * Ultra-fast, zero-key HTTPS live internet lookup engine (DuckDuckGo Instant Answer +
 * Wikipedia Search/Summary REST API) running in parallel within a strict 1.5s budget so
 * chatbot responses stay within 3-5 seconds while still bringing fresh web facts for any topic.
 */
object LiveWebSearchService {

    private const val TAG = "LiveWebSearchService"
    private const val TOTAL_BUDGET_MS = 1_150L
    private const val FORCED_SEARCH_BUDGET_MS = 2_400L
    private const val CONNECT_TIMEOUT_MS = 900
    private const val READ_TIMEOUT_MS = 1_400

    private fun configuredSecret(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) null else trimmed
    }

    private val googleSearchApiKey: String? get() = configuredSecret(BuildConfig.GOOGLE_SEARCH_API_KEY)
    private val googleSearchCx: String? get() = configuredSecret(BuildConfig.GOOGLE_SEARCH_CX)

    private val GREETING_ONLY_REGEX = Regex(
        "^(hi|hii|hiii|hey|hello|helo|namaste|namaskar|good\\s*(morning|afternoon|evening|night)|thanks|thank\\s*you|shukriya|dhanyavaad|ok|okay|bye|haan|ha|kya\\s*haal|kaise\\s*ho|how\\s*are\\s*you|what'?s\\s*up)[!.?\\s]*$",
        RegexOption.IGNORE_CASE
    )

    private val NON_WEB_CREATIVE_OR_UTILITY_HINTS = listOf(
        "story", "kahani", "poem", "kavita", "shayari", "joke", "chutkula", "essay", "nibandh",
        "letter", "application", "email", "caption", "script", "dialogue", "speech", "bhashan",
        "translate", "anuvad", "meaning of", "grammar", "rewrite", "summarize", "paraphrase",
        "recipe", "banane ki vidhi", "code", "kotlin", "python", "java", "javascript", "html", "css",
        "sql", "bug", "error", "debug", "program", "algorithm", "function", "solve", "calculate",
        "math", "equation", "formula", "prompt", "bedtime"
    )

    private val FACTUAL_WEB_TRIGGER_HINTS = listOf(
        "who is", "what is", "when did", "where is", "latest", "news", "today", "current", "2025",
        "2026", "2027", "price", "rate", "weather", "score", "match", "president", "prime minister",
        "pm of", "ceo of", "capital of", "population", "history of", "release date", "kaun hai",
        "kab hua", "kaha hai", "aaj ka", "taza khabar", "batao kya hai", "wiki", "wikipedia"
    )

    fun shouldFetchLiveWeb(prompt: String): Boolean {
        val trimmed = prompt.trim()
        if (trimmed.length < 4) return false
        if (GREETING_ONLY_REGEX.matches(trimmed)) return false
        return needsLiveWebLookup(trimmed)
    }

    /**
     * Returns true ONLY when the prompt likely benefits from real-time factual web lookup.
     * Skips network delay completely for conversational chat, coding, math, stories, recipes,
     * and writing so the chatbot begins streaming immediately (<0.4s TTFT).
     */
    fun needsLiveWebLookup(prompt: String): Boolean {
        val trimmed = prompt.trim()
        if (trimmed.length < 4 || GREETING_ONLY_REGEX.matches(trimmed)) return false
        val lower = trimmed.lowercase()
        if (FACTUAL_WEB_TRIGGER_HINTS.any { it in lower }) return true
        if (NON_WEB_CREATIVE_OR_UTILITY_HINTS.any { it in lower }) return false
        // Pure arithmetic expressions (e.g. "25 * 48", "120 + 45") never need web search
        if (Regex("^[0-9\\s+\\-*/().=%^]+$").matches(trimmed)) return false
        // Short conversational messages (< 4 words) without factual triggers don't need web lookup
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        if (wordCount <= 3 && !trimmed.endsWith("?")) return false
        return trimmed.endsWith("?") || lower.startsWith("tell me about ") || lower.startsWith("about ")
    }

    suspend fun searchQuickContext(
        rawQuery: String,
        forceSearch: Boolean = false
    ): LiveWebContext? = withContext(Dispatchers.IO) {
        val query = cleanSearchQuery(rawQuery)
        if (query.length < 2) return@withContext null
        if (!forceSearch && !shouldFetchLiveWeb(query)) return@withContext null

        val budget = if (forceSearch) FORCED_SEARCH_BUDGET_MS else TOTAL_BUDGET_MS
        withTimeoutOrNull(budget) {
            coroutineScope {
                val googleDeferred = async { fetchGoogleCustomSearchSnippets(query) }
                val ddgDeferred = async { fetchDuckDuckGoSnippets(query) }
                val wikiDeferred = async { fetchWikipediaSnippets(query) }

                val combined = buildList {
                    addAll(runCatching { googleDeferred.await() }.getOrDefault(emptyList()))
                    addAll(runCatching { ddgDeferred.await() }.getOrDefault(emptyList()))
                    addAll(runCatching { wikiDeferred.await() }.getOrDefault(emptyList()))
                }
                    .distinctBy { it.summary.take(64).lowercase() }
                    .take(if (forceSearch) 4 else 3)

                if (combined.isEmpty()) null else LiveWebContext(query = query, snippets = combined)
            }
        }
    }

    internal fun cleanSearchQuery(raw: String): String {
        return raw
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)
    }

    internal fun parseDuckDuckGoJson(jsonText: String): List<LiveWebSnippet> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(jsonText)
            val results = mutableListOf<LiveWebSnippet>()

            val heading = root.optString("Heading").trim()
            val abstractText = root.optString("AbstractText").trim()
            val abstractSource = root.optString("AbstractSource").trim().ifBlank { "Web" }
            if (abstractText.length >= 24) {
                results += LiveWebSnippet(
                    title = heading.ifBlank { abstractSource },
                    summary = abstractText.take(320),
                    source = abstractSource
                )
            }

            val answer = root.optString("Answer").trim()
            if (answer.length >= 4 && results.none { it.summary.contains(answer, ignoreCase = true) }) {
                results += LiveWebSnippet(
                    title = heading.ifBlank { "Direct Answer" },
                    summary = answer.take(260),
                    source = "DuckDuckGo"
                )
            }

            val definition = root.optString("Definition").trim()
            if (definition.length >= 20 && results.size < 2) {
                results += LiveWebSnippet(
                    title = heading.ifBlank { "Definition" },
                    summary = definition.take(260),
                    source = root.optString("DefinitionSource").trim().ifBlank { "DuckDuckGo" }
                )
            }

            val related = root.optJSONArray("RelatedTopics") ?: JSONArray()
            for (i in 0 until related.length()) {
                if (results.size >= 2) break
                val item = related.optJSONObject(i) ?: continue
                val text = item.optString("Text").trim()
                if (text.length >= 30) {
                    val splitTitle = text.substringBefore(" - ", "").trim()
                    results += LiveWebSnippet(
                        title = splitTitle.ifBlank { heading.ifBlank { "Web Result" } }.take(64),
                        summary = text.take(280),
                        source = "DuckDuckGo"
                    )
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    internal fun parseWikipediaSearchJson(jsonText: String): List<LiveWebSnippet> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(jsonText)
            val queryObj = root.optJSONObject("query") ?: return emptyList()
            val searchArray = queryObj.optJSONArray("search") ?: return emptyList()
            val results = mutableListOf<LiveWebSnippet>()
            for (i in 0 until minOf(searchArray.length(), 2)) {
                val item = searchArray.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val rawSnippet = item.optString("snippet").trim()
                val cleanSnippet = stripHtmlTags(rawSnippet)
                if (title.isNotBlank() && cleanSnippet.length >= 20) {
                    results += LiveWebSnippet(
                        title = title.take(72),
                        summary = cleanSnippet.take(300),
                        source = "Wikipedia"
                    )
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    internal fun stripHtmlTags(text: String): String {
        return text
            .replace(Regex("<[^>]+>"), " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun parseGoogleCustomSearchJson(jsonText: String): List<LiveWebSnippet> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(jsonText)
            val items = root.optJSONArray("items") ?: return emptyList()
            val results = mutableListOf<LiveWebSnippet>()
            for (i in 0 until minOf(items.length(), 4)) {
                val item = items.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val snippet = item.optString("snippet").replace(Regex("\\s+"), " ").trim()
                val displayLink = item.optString("displayLink").trim()
                if (title.isNotBlank() && snippet.length >= 16) {
                    val sourceLabel = if (displayLink.isNotBlank()) "Google · $displayLink" else "Google Search"
                    results += LiveWebSnippet(
                        title = title.take(80),
                        summary = snippet.take(320),
                        source = sourceLabel
                    )
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    private fun fetchGoogleCustomSearchSnippets(query: String): List<LiveWebSnippet> {
        val key = googleSearchApiKey ?: return emptyList()
        val cx = googleSearchCx ?: return emptyList()
        return try {
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val encodedKey = URLEncoder.encode(key, "UTF-8")
            val encodedCx = URLEncoder.encode(cx, "UTF-8")
            val endpoint =
                "https://www.googleapis.com/customsearch/v1?key=$encodedKey&cx=$encodedCx&q=$encodedQ&num=4"
            val body = executeGet(endpoint) ?: return emptyList()
            parseGoogleCustomSearchJson(body)
        } catch (t: Throwable) {
            Log.d(TAG, "Google Search lookup skipped: ${t.message}")
            emptyList()
        }
    }

    private fun fetchDuckDuckGoSnippets(query: String): List<LiveWebSnippet> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint =
                "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val body = executeGet(endpoint) ?: return emptyList()
            parseDuckDuckGoJson(body)
        } catch (t: Throwable) {
            Log.d(TAG, "DDG lookup skipped: ${t.message}")
            emptyList()
        }
    }

    private fun fetchWikipediaSnippets(query: String): List<LiveWebSnippet> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint =
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=2&utf8=1&format=json"
            val body = executeGet(endpoint) ?: return emptyList()
            parseWikipediaSearchJson(body)
        } catch (t: Throwable) {
            Log.d(TAG, "Wikipedia lookup skipped: ${t.message}")
            emptyList()
        }
    }

    private fun executeGet(urlString: String): String? {
        if (!urlString.startsWith("https://", ignoreCase = true)) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME} (Android)")
            }
            val code = connection.responseCode
            if (code !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection?.disconnect()
        }
    }
}
