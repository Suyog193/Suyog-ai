package com.example.data.research

import android.util.Log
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
    private const val TOTAL_BUDGET_MS = 1_550L
    private const val CONNECT_TIMEOUT_MS = 1_100
    private const val READ_TIMEOUT_MS = 1_250

    private val GREETING_ONLY_REGEX = Regex(
        "^(hi|hii|hey|hello|helo|namaste|namaskar|good\\s*(morning|afternoon|evening|night)|thanks|thank\\s*you|ok|okay|bye|haan|ha|kya\\s*haal|kaise\\s*ho|how\\s*are\\s*you)[!.?\\s]*$",
        RegexOption.IGNORE_CASE
    )

    fun shouldFetchLiveWeb(prompt: String): Boolean {
        val trimmed = prompt.trim()
        if (trimmed.length < 3) return false
        if (GREETING_ONLY_REGEX.matches(trimmed)) return false
        return true
    }

    suspend fun searchQuickContext(rawQuery: String): LiveWebContext? = withContext(Dispatchers.IO) {
        val query = cleanSearchQuery(rawQuery)
        if (!shouldFetchLiveWeb(query)) return@withContext null

        withTimeoutOrNull(TOTAL_BUDGET_MS) {
            coroutineScope {
                val ddgDeferred = async { fetchDuckDuckGoSnippets(query) }
                val wikiDeferred = async { fetchWikipediaSnippets(query) }

                val combined = buildList {
                    addAll(runCatching { ddgDeferred.await() }.getOrDefault(emptyList()))
                    addAll(runCatching { wikiDeferred.await() }.getOrDefault(emptyList()))
                }
                    .distinctBy { it.summary.take(64).lowercase() }
                    .take(3)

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
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SuyogAIStudio/1.3 (Android)")
            }
            val code = connection.responseCode
            if (code !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection?.disconnect()
        }
    }
}
