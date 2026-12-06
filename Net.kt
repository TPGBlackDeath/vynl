package com.jakob.cover

import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

class Resp(val code: Int, val body: ByteArray) {
    val text: String get() = String(body, Charsets.UTF_8)
    val ok: Boolean get() = code in 200..299
}

class OEmbed(val title: String, val author: String, val thumb: String)

object Net {
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    fun get(url: String, ms: Int, ua: String = UA): Resp {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = ms
            c.readTimeout = ms
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", ua)
            c.setRequestProperty("Accept-Language", "en")
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            return Resp(code, bytes)
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun oembed(url: String): OEmbed {
        val r = get("https://open.spotify.com/oembed?url=" + enc(url), 9000)
        if (!r.ok) throw Exception("Spotify can't find this link (" + r.code + ").")
        val j = JSONObject(r.text)
        return OEmbed(j.optString("title", ""), j.optString("author_name", ""), j.optString("thumbnail_url", ""))
    }

    /** Full-quality cover: original resolution first, 640 px as fallback. */
    fun cover(thumb: String): ByteArray {
        fun sw(s: String) = thumb.replace(Regex("ab67616d[0-9a-f]{8}"), "ab67616d$s")
        for (u in listOf(sw("000082c1"), sw("0000b273"), thumb)) {
            try {
                val r = get(u, 20000)
                if (r.ok && r.body.isNotEmpty()) return r.body
            } catch (e: Exception) { /* next variant */ }
        }
        throw Exception("Could not download the cover.")
    }

    /* ---------- artists ---------- */
    private fun unescape(raw: String): String = try {
        JSONObject("{\"n\":\"$raw\"}").getString("n")
    } catch (e: Exception) { raw }

    private fun parseStructured(html: String): String {
        val blk = Regex("\"artists\":\\s*\\[(.*?)\\]", RegexOption.DOT_MATCHES_ALL).find(html) ?: return ""
        val names = ArrayList<String>()
        for (m in Regex("\"name\":\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(blk.groupValues[1])) {
            val n = unescape(m.groupValues[1])
            if (n.isNotEmpty() && !names.contains(n)) names.add(n)
        }
        return names.joinToString(", ")
    }

    private fun parseLinks(html: String): String {
        val names = ArrayList<String>()
        for (m in Regex("open\\.spotify\\.com/artist/[A-Za-z0-9]{22}[^\"']*[\"'][^>]*>([^<]{1,80})<").findAll(html)) {
            val n = Html.fromHtml(m.groupValues[1], 0).toString().trim()
            if (n.isNotEmpty() && !names.contains(n)) names.add(n)
        }
        return names.joinToString(", ")
    }

    private fun parseTitle(html: String): String {
        val m = Regex("<title>[^<]*\\sby\\s([^<|]+?)\\s*\\|\\s*Spotify").find(html)
        return if (m != null) Html.fromHtml(m.groupValues[1], 0).toString().trim() else ""
    }

    fun artists(url: String, diag: MutableList<String>): String {
        val page = url.substringBefore("?").replace(Regex("/intl-[a-z-]+/"), "/")
        val mm = Regex("open\\.spotify\\.com/(track|album|episode|show)/([A-Za-z0-9]+)").find(page)
        if (mm != null) {
            val embed = "https://open.spotify.com/embed/" + mm.groupValues[1] + "/" + mm.groupValues[2]
            for (i in 0 until 2) {
                try {
                    val r = get(embed, 9000)
                    if (r.ok) {
                        val h = r.text
                        var n = parseStructured(h)
                        if (n.isEmpty()) n = parseLinks(h)
                        if (n.isNotEmpty() && n.length <= 160) return n
                        diag.add("embed " + r.code + " no artist")
                    } else diag.add("embed " + r.code)
                } catch (e: Exception) {
                    diag.add("embed " + e.javaClass.simpleName + ": " + e.message)
                }
                Thread.sleep(600)
            }
        }
        try {
            val r = get("https://api.song.link/v1-alpha.1/links?userCountry=SI&url=" + enc(page), 9000)
            if (r.ok) {
                val j = JSONObject(r.text)
                val ents = j.optJSONObject("entitiesByUniqueId")
                if (ents != null) {
                    val id = j.optString("entityUniqueId")
                    var name = ents.optJSONObject(id)?.optString("artistName", "") ?: ""
                    if (name.isEmpty()) {
                        val it = ents.keys()
                        while (it.hasNext() && name.isEmpty()) name = ents.optJSONObject(it.next())?.optString("artistName", "") ?: ""
                    }
                    if (name.isNotEmpty()) return name
                }
            } else diag.add("odesli " + r.code)
        } catch (e: Exception) {
            diag.add("odesli " + e.javaClass.simpleName)
        }
        try {
            val r = get(page, 9000)
            if (r.ok) {
                val n = parseTitle(r.text)
                if (n.isNotEmpty()) return n
            }
        } catch (e: Exception) { /* give up */ }
        return ""
    }

    /* ---------- lyrics (LRCLIB) ---------- */
    private fun lnorm(t: String): String {
        var s = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        s = s.replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
        s = s.replace(Regex("\\b(feat|ft|featuring)\\b.*$"), " ")
        return s.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }

    private fun cands(t: String): List<String> =
        listOf(t, t.replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), "").replace(Regex("\\s+-\\s+.*$"), "").trim())
            .filter { it.isNotEmpty() }.distinct()

    private fun lyrText(h: JSONObject?): String {
        if (h == null || h.optBoolean("instrumental", false)) return ""
        val plain = h.optString("plainLyrics", "")
        if (plain.isNotBlank() && plain != "null") return plain.trim()
        val synced = h.optString("syncedLyrics", "")
        if (synced.isBlank() || synced == "null") return ""
        return synced.replace(Regex("\\[[^\\]]*\\]\\s*"), "").trim()
    }

    private const val LUA = "Vynl/1.0 (https://github.com/TPGBlackDeath/vynl)"
    @Volatile var lyrDiag: String = ""

    private fun post(url: String, body: String): String {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 12000; c.readTimeout = 12000
        c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Referer", "https://music.163.com")
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(body.toByteArray()) }
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun json(url: String, diag: MutableList<String>? = null): Any? = try {
        val r = get(url, 12000, LUA)
        if (r.ok) JSONTokener(r.text).nextValue() else { diag?.add("HTTP " + r.code); null }
    } catch (e: Exception) { diag?.add(e.javaClass.simpleName); null }

    private fun q(vararg p: Pair<String, String>): String =
        p.filter { it.second.isNotEmpty() }.joinToString("&") { it.first + "=" + enc(it.second) }

    fun lyrics(title: String, artistFull: String): String {
        val dg = ArrayList<String>()
        lyrDiag = ""
        val artists = (artistFull.split(Regex(",\\s*")) + artistFull).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)
        if (artists.isEmpty()) return ""
        val titles = cands(title)
        val nT = titles.map { lnorm(it) }
        val nA = artists.map { lnorm(it) }
        fun sameTrack(h: JSONObject): Boolean {
            val n = lnorm(h.optString("trackName", ""))
            return n.isNotEmpty() && nT.any { t -> t.isNotEmpty() && (n == t || n.startsWith("$t ") || t.startsWith("$n ")) }
        }
        fun sameArtist(h: JSONObject): Boolean {
            val n = lnorm(h.optString("artistName", ""))
            return n.isNotEmpty() && nA.any { a -> a.isNotEmpty() && (n.contains(a) || a.contains(n)) }
        }
        // 1) exact lookups
        for (t in titles) for (a in artists) {
            val h = json("https://lrclib.net/api/get?" + q("track_name" to t, "artist_name" to a), dg) as? JSONObject
            if (h != null && sameTrack(h)) { val s = lyrText(h); if (s.isNotEmpty()) return s }
        }
        // 2) searches: the result must really be the same song and artist
        var hits = 0
        val loose = ArrayList<JSONObject>()
        var sample = ""
        for (t in titles) {
            val urls = ArrayList<String>()
            urls.add("https://lrclib.net/api/search?" + q("track_name" to t, "artist_name" to artists[0]))
            for (a in artists) urls.add("https://lrclib.net/api/search?" + q("q" to (a + " " + t)))
            urls.add("https://lrclib.net/api/search?" + q("track_name" to t))
            urls.add("https://lrclib.net/api/search?" + q("q" to t))
            for (u in urls) {
                val arr = json(u, dg) as? JSONArray ?: continue
                hits += arr.length()
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    if (sameTrack(h) && sameArtist(h)) { val s = lyrText(h); if (s.isNotEmpty()) return s }
                    if (sample.isEmpty()) sample = h.optString("trackName") + " / " + h.optString("artistName")
                    if (sameTrack(h)) loose.add(h)
                }
            }
        }
        // 3) second source: lyrics.ovh (looked up by exact artist + title)
        for (t in titles) for (a in artists.take(2)) {
            try {
                val r = get("https://api.lyrics.ovh/v1/" + enc(a).replace("+", "%20") + "/" + enc(t).replace("+", "%20"), 12000, LUA)
                if (r.ok) {
                    val l = JSONObject(r.text).optString("lyrics", "").replace("\r", "").trim()
                    if (l.length > 40) return l
                } else dg.add("ovh " + r.code)
            } catch (e: Exception) { dg.add("ovh " + e.javaClass.simpleName) }
        }
        // 4) third source: NetEase (public search + lyric endpoints), strict title and artist match
        try {
            for (t in titles.take(1)) {
                val body = "s=" + enc(artists[0] + " " + t) + "&type=1&offset=0&limit=10"
                val r = post("https://music.163.com/api/search/pc", body)
                val songs = JSONObject(r).optJSONObject("result")?.optJSONArray("songs")
                if (songs != null) for (i in 0 until songs.length()) {
                    val so = songs.optJSONObject(i) ?: continue
                    val nm = lnorm(so.optString("name", ""))
                    val ar = so.optJSONArray("artists")
                    var okA = false
                    if (ar != null) for (j in 0 until ar.length()) {
                        val an = lnorm(ar.optJSONObject(j)?.optString("name", "") ?: "")
                        if (an.isNotEmpty() && nA.any { x -> x.isNotEmpty() && (an.contains(x) || x.contains(an)) }) okA = true
                    }
                    if (okA && nT.any { x -> x.isNotEmpty() && (nm == x || nm.startsWith("$x ")) }) {
                        val lr = get("https://music.163.com/api/song/lyric?id=" + so.optLong("id") + "&lv=1", 12000, LUA)
                        if (lr.ok) {
                            val l = JSONObject(lr.text).optJSONObject("lrc")?.optString("lyric", "") ?: ""
                            val plain = l.replace(Regex("\\[[^\\]]*\\]\\s*"), "").trim()
                            if (plain.length > 40) return plain
                        }
                    }
                }
            }
        } catch (e: Exception) { }
        lyrDiag = "searched ${hits} hits, e.g. ${sample} | ${title} / ${artistFull}" + (if (dg.isEmpty()) "" else "; " + dg.distinct().take(3).joinToString(", "))
        return ""
    }
}
