package com.example.data.remote

import android.net.Uri
import android.util.Log
import com.example.data.model.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "WebAccessRepository"

class WebAccessRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun shouldFetchLiveWeb(prompt: String): Boolean {
        val lower = prompt.lowercase()
        if (containsUrl(prompt)) return true
        val triggers = listOf(
            "search", "look up", "google", "internet", "online", "web",
            "latest", "news", "today", "current", "weather", "price",
            "stock", "score", "who is", "what is", "where is", "when did",
            "how many", "update on", "trending", "release date", "wiki"
        )
        return triggers.any { it in lower }
    }

    fun extractFirstUrl(text: String): String? {
        val match = Regex("""https?://[^\s\])"'>]+""").find(text)
        return match?.value
    }

    private fun containsUrl(text: String): Boolean =
        text.contains("http://") || text.contains("https://") ||
            Regex("""\b[a-z0-9-]+\.(com|org|net|io|dev|edu|gov)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

    suspend fun searchLiveWeb(query: String): List<WebSource> = withContext(Dispatchers.IO) {
        val cleanedQuery = query
            .replace(Regex("""^(search|look up|find|google|tell me about)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { query.trim() }

        val collected = mutableListOf<WebSource>()

        // 1. DuckDuckGo Instant Answer JSON API (free, no key required)
        runCatching {
            val encoded = Uri.encode(cleanedQuery)
            val ddgRequest = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", "OptimusElitaAssistant/1.0 (Android)")
                .build()
            client.newCall(ddgRequest).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val abstractText = json.optString("AbstractText")
                        val abstractUrl = json.optString("AbstractURL")
                        val heading = json.optString("Heading")
                        if (abstractText.isNotBlank() && abstractUrl.isNotBlank()) {
                            collected.add(
                                WebSource(
                                    title = heading.ifBlank { "Web Answer" },
                                    url = abstractUrl,
                                    snippet = abstractText.take(450)
                                )
                            )
                        }
                        val related = json.optJSONArray("RelatedTopics") ?: JSONArray()
                        for (i in 0 until minOf(related.length(), 4)) {
                            val item = related.optJSONObject(i) ?: continue
                            val text = item.optString("Text")
                            val firstUrl = item.optString("FirstURL")
                            if (text.isNotBlank() && firstUrl.isNotBlank()) {
                                collected.add(
                                    WebSource(
                                        title = text.substringBefore(" - ").take(60),
                                        url = firstUrl,
                                        snippet = text.take(280)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "DDG lookup failed", it) }

        // 2. Wikipedia Search API (high-reliability factual summaries over HTTPS)
        if (collected.size < 3) {
            runCatching {
                val encoded = Uri.encode(cleanedQuery)
                val wikiUrl =
                    "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=3&utf8=&format=json"
                val wikiReq = Request.Builder()
                    .url(wikiUrl)
                    .header("User-Agent", "OptimusElitaAssistant/1.0 (Android)")
                    .build()
                client.newCall(wikiReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val queryObj = JSONObject(body).optJSONObject("query")
                        val results = queryObj?.optJSONArray("search") ?: JSONArray()
                        for (i in 0 until results.length()) {
                            val item = results.optJSONObject(i) ?: continue
                            val title = item.optString("title")
                            val snippet = item.optString("snippet")
                                .replace(Regex("<[^>]*>"), " ")
                                .replace("&quot;", "\"")
                                .replace("&amp;", "&")
                                .replace(Regex("\\s+"), " ")
                                .trim()
                            if (title.isNotBlank()) {
                                val pageUrl = "https://en.wikipedia.org/wiki/${Uri.encode(title.replace(" ", "_"))}"
                                if (collected.none { it.url == pageUrl }) {
                                    collected.add(
                                        WebSource(
                                            title = "$title — Wikipedia",
                                            url = pageUrl,
                                            snippet = snippet.take(320)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "Wikipedia lookup failed", it) }
        }

        collected.take(4)
    }

    suspend fun fetchWebPageSummary(rawUrl: String): WebSource? = withContext(Dispatchers.IO) {
        val normalized = if (rawUrl.startsWith("https://")) {
            rawUrl
        } else if (rawUrl.startsWith("http://")) {
            "https://${rawUrl.removePrefix("http://")}"
        } else {
            "https://$rawUrl"
        }

        runCatching {
            val request = Request.Builder()
                .url(normalized)
                .header("User-Agent", "OptimusElitaAssistant/1.0 (Android)")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val html = response.body?.string().orEmpty().take(80_000)
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)
                val pageTitle = titleMatch?.groupValues?.getOrNull(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    ?.ifBlank { normalized } ?: normalized

                val plainText = html
                    .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(1500)

                if (plainText.isBlank()) null
                else WebSource(title = pageTitle.take(80), url = normalized, snippet = plainText)
            }
        }.onFailure {
            Log.w(TAG, "Failed fetching page $normalized", it)
        }.getOrNull()
    }
}
