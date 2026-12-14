package com.orbit.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TreeMap
import java.util.concurrent.TimeUnit

const val UA = "Orbit/0.1 (Android)"

/** Some servers block apps they don't know, so we try common player names too. */
val USER_AGENTS = listOf(
    "okhttp/4.12.0",
    "VLC/3.0.20 LibVLC/3.0.20",
    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
    UA,
)

/** The name that worked last; the player uses it too. */
@Volatile var activeUa: String = USER_AGENTS[0]

fun httpErrorText(code: Int): String = when (code) {
    401 -> "Server error 401: the server says the login is wrong, or the account is expired or blocked."
    403 -> "Server error 403: the server blocked this app or this internet connection."
    404 -> "Server error 404: nothing found at this address. Check the server URL and port."
    429 -> "Server error 429: too many tries. Wait a minute and try again."
    in 500..599 -> "Server error $code: the server itself has a problem. Try again later."
    else -> "Server error $code."
}

data class Account(val server: String, val user: String, val pass: String)

enum class Kind { LIVE, MOVIE, SERIES }

data class Category(val id: String, val name: String, val kind: Kind)

data class Item(val id: String, val name: String, val image: String, val ext: String, val kind: Kind)

data class Episode(val id: String, val title: String, val ext: String, val num: String)

data class AccountInfo(
    val status: String,
    val expires: String?,
    val maxConnections: String,
)

/** Reads a field as text; treats missing / null values as [def]. */
private fun JSONObject.s(key: String, def: String = ""): String {
    val v = opt(key)
    if (v == null || v == JSONObject.NULL) return def
    return v.toString().ifBlank { def }
}

/** Talks to an Xtream Codes server (the login type Hydra uses). */
class XtreamApi(private val acc: Account) {
    private var base = acc.server.trimEnd('/')
    private var liveExt = "m3u8"
    private val log = mutableListOf<String>()

    /** The server address that actually worked (http or https). */
    val serverUsed: String get() = base

    private fun shortUa(ua: String) = ua.substringBefore('/').substringBefore(' ')

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun apiUrl(action: String?, extra: String = ""): String {
        val u = URLEncoder.encode(acc.user, "UTF-8")
        val p = URLEncoder.encode(acc.pass, "UTF-8")
        val a = if (action == null) "" else "&action=$action"
        return "$base/player_api.php?username=$u&password=$p$a$extra"
    }

    private fun fetch(url: String, tag: String = "api", peek: Boolean = false): String {
        val order = listOf(activeUa) + USER_AGENTS.filter { it != activeUa }
        var lastCode = 0
        for (ua in order) {
            val req = Request.Builder().url(url).header("User-Agent", ua).build()
            try {
                client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) {
                        activeUa = ua
                        log.add("$tag · ${base.substringBefore("://")} · ${shortUa(ua)} → ${r.code} OK")
                        return if (peek) r.peekBody(200).string() else (r.body?.string() ?: "")
                    }
                    lastCode = r.code
                    log.add("$tag · ${base.substringBefore("://")} · ${shortUa(ua)} → ${r.code}")
                }
            } catch (e: IOException) {
                log.add("$tag · ${base.substringBefore("://")} → ${e.javaClass.simpleName}")
                throw e
            }
            // A server-side crash won't change with another name; stop early.
            if (lastCode >= 500) break
        }
        throw IOException(httpErrorText(lastCode))
    }

    private suspend fun list(action: String, extra: String = ""): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val t = fetch(apiUrl(action, extra)).trim()
            if (!t.startsWith("[")) return@withContext emptyList<JSONObject>()
            val a = JSONArray(t)
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        }

    suspend fun login(): AccountInfo = withContext(Dispatchers.IO) {
        log.clear()
        val first = base
        val other = if (first.startsWith("https://")) first.replaceFirst("https://", "http://")
        else first.replaceFirst("http://", "https://")
        var lastErr: Exception = IOException("Login failed.")
        for (b in listOf(first, other)) {
            base = b
            try {
                return@withContext loginOnce()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (b == first) lastErr = e
                if (e is JSONException) log.add("api · ${b.substringBefore("://")} → reply is not Xtream data")
            }
        }
        // Nothing worked: check whether the M3U address answers, to help find the cause.
        val u = URLEncoder.encode(acc.user, "UTF-8")
        val p = URLEncoder.encode(acc.pass, "UTF-8")
        for (b in listOf(first, other)) {
            base = b
            try {
                val head = fetch("$base/get.php?username=$u&password=$p&type=m3u_plus&output=ts", "m3u", peek = true)
                log.add("m3u starts with: " + head.take(12).replace("\n", " "))
                break
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // already logged
            }
        }
        base = first
        throw IOException(friendlyError(lastErr) + "\n\nDetails:\n" + log.joinToString("\n"))
    }

    private fun loginOnce(): AccountInfo {
        val o = JSONObject(fetch(apiUrl(null)))
        val ui = o.optJSONObject("user_info")
            ?: throw IOException("This doesn't look like an Xtream Codes server. Check the server URL.")
        if (ui.s("auth", "0") != "1") throw IOException("Wrong username or password.")
        val fmts = ui.optJSONArray("allowed_output_formats")
        val formats = (0 until (fmts?.length() ?: 0)).map { fmts!!.optString(it) }
        liveExt = if (formats.isEmpty() || "m3u8" in formats) "m3u8" else "ts"
        val exp = ui.s("exp_date").toLongOrNull()?.let {
            SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(it * 1000))
        }
        return AccountInfo(ui.s("status", "Active"), exp, ui.s("max_connections", "?"))
    }

    suspend fun categories(kind: Kind): List<Category> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_categories"
            Kind.MOVIE -> "get_vod_categories"
            Kind.SERIES -> "get_series_categories"
        }
        return list(action).map { Category(it.s("category_id"), it.s("category_name", "Other"), kind) }
    }

    suspend fun items(kind: Kind, categoryId: String): List<Item> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_streams"
            Kind.MOVIE -> "get_vod_streams"
            Kind.SERIES -> "get_series"
        }
        val extra = "&category_id=" + URLEncoder.encode(categoryId, "UTF-8")
        return list(action, extra).map { o ->
            if (kind == Kind.SERIES) {
                Item(o.s("series_id"), o.s("name", "Untitled"), o.s("cover"), "", kind)
            } else {
                Item(o.s("stream_id"), o.s("name", "Untitled"), o.s("stream_icon"), o.s("container_extension", "mp4"), kind)
            }
        }
    }

    suspend fun seriesEpisodes(seriesId: String): Map<String, List<Episode>> =
        withContext(Dispatchers.IO) {
            val o = JSONObject(fetch(apiUrl("get_series_info", "&series_id=" + URLEncoder.encode(seriesId, "UTF-8"))))
            val eps = o.optJSONObject("episodes") ?: return@withContext emptyMap<String, List<Episode>>()
            val out = TreeMap<String, List<Episode>>(compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it })
            for (k in eps.keys()) {
                val a = eps.optJSONArray(k) ?: continue
                out[k] = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { e ->
                    Episode(e.s("id"), e.s("title"), e.s("container_extension", "mp4"), e.s("episode_num"))
                }
            }
            out
        }

    fun liveUrl(i: Item) = "$base/live/${acc.user}/${acc.pass}/${i.id}.$liveExt"
    fun movieUrl(i: Item) = "$base/movie/${acc.user}/${acc.pass}/${i.id}.${i.ext}"
    fun episodeUrl(e: Episode) = "$base/series/${acc.user}/${acc.pass}/${e.id}.${e.ext}"
}

fun friendlyError(e: Throwable): String = when (e) {
    is javax.net.ssl.SSLException -> "This server port doesn't use https. Use http:// instead."
    is UnknownHostException -> "Can't find that server. Check the server URL."
    is SocketTimeoutException -> "The server took too long to answer. Try again."
    is ConnectException -> "Can't connect to the server. Check the URL and port."
    is JSONException -> "The server sent something unexpected. Check the server URL."
    is IOException -> e.message ?: "Network problem. Check your internet."
    else -> e.message ?: "Something went wrong."
}
