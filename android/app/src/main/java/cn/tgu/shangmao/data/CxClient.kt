package cn.tgu.shangmao.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 学习通：登录 / 课程列表 / 通知（移植自旧 Android Cx.java） */
object CxClient {
    private const val PASS_KEY = "u2oh6Vu^HWe4_AES"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/118.0.0.0 Mobile Safari/537.36"
    private const val PASSPORT = "https://passport2.chaoxing.com"
    private const val NOTICE = "https://notice.chaoxing.com"
    private const val PREF = "tgu_cx"

    private fun sp(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun cookies(c: Context): String = sp(c).getString("cookies", "") ?: ""
    fun hasSession(c: Context): Boolean = cookies(c).isNotEmpty()
    fun user(c: Context): String = sp(c).getString("user", "") ?: ""
    fun pass(c: Context): String = sp(c).getString("pass", "") ?: ""

    private fun enc(text: String): String {
        val key = PASS_KEY.toByteArray(Charsets.UTF_8)
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key))
        return Base64.encodeToString(c.doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun form(vararg kv: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < kv.size) {
            if (sb.isNotEmpty()) sb.append('&')
            sb.append(URLEncoder.encode(kv[i], "UTF-8")).append('=')
                .append(URLEncoder.encode(kv[i + 1], "UTF-8"))
            i += 2
        }
        return sb.toString()
    }

    private fun saveCookies(ctx: Context, c: HttpURLConnection) {
        try {
            val sb = StringBuilder(cookies(ctx))
            for ((key, values) in c.headerFields) {
                if (key == null || !key.equals("Set-Cookie", true)) continue
                for (raw in values ?: continue) {
                    val kv = raw.split(";")[0].trim()
                    if (kv.isEmpty()) continue
                    val name = if (kv.contains("=")) kv.substring(0, kv.indexOf('=')) else kv
                    val parts = ArrayList<String>()
                    for (p in sb.toString().split("; ")) {
                        if (p.isNotEmpty() && !p.startsWith("$name=")) parts.add(p)
                    }
                    parts.add(kv)
                    sb.setLength(0)
                    sb.append(parts.joinToString("; "))
                }
            }
            sp(ctx).edit().putString("cookies", sb.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    private fun get(url: String, referer: String?, ctx: Context) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            if (referer != null) c.setRequestProperty("Referer", referer)
            val ck = cookies(ctx)
            if (ck.isNotEmpty()) c.setRequestProperty("Cookie", ck)
            val code = c.responseCode
            saveCookies(ctx, c)
            val ins: InputStream? = if (code >= 400) c.errorStream else c.inputStream
            if (ins != null) {
                val buf = ByteArray(8192)
                while (ins.read(buf) > 0) { /* read only */ }
                ins.close()
            }
            c.disconnect()
        } catch (_: Throwable) {
        }
    }

    private fun post(url: String, body: String, referer: String?, ctx: Context, tag: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.doOutput = true
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01")
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        if (referer != null) c.setRequestProperty("Referer", referer)
        val ck = cookies(ctx)
        if (ck.isNotEmpty()) c.setRequestProperty("Cookie", ck)
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        saveCookies(ctx, c)
        val ins: InputStream? = if (code >= 400) c.errorStream else c.inputStream
        val sb = StringBuilder()
        if (ins != null) {
            BufferedReader(InputStreamReader(ins, "UTF-8")).use { r ->
                var line: String?
                while (true) {
                    line = r.readLine() ?: break
                    sb.append(line)
                }
            }
        }
        c.disconnect()
        if (code == 302 || code == 301) throw Exception("学习通登录已失效")
        return sb.toString()
    }

    fun login(ctx: Context, account: String, password: String): JSONObject {
        val out = JSONObject()
        try {
            val page = "$PASSPORT/login?fid=&refer=https%3A%2F%2Fi.chaoxing.com"
            get(page, null, ctx)
            val body = post(
                "$PASSPORT/fanyalogin",
                form(
                    "fid", "-1", "uname", enc(account), "password", enc(password),
                    "refer", "https%3A%2F%2Fi.chaoxing.com", "t", "true", "forbidotherlogin", "0",
                    "validate", "", "doubleFactorLogin", "0", "independentId", "0", "independentNameId", "0"
                ),
                page, ctx, page
            )
            val j = JSONObject(body)
            val ok = j.optBoolean("status", false)
            val msg = j.optString("msg2", if (ok) "登录成功" else "账号或密码错误")
            out.put("ok", ok)
            out.put("msg", msg)
            if (ok) {
                sp(ctx).edit().putString("user", account.trim()).putString("pass", password).apply()
            }
        } catch (t: Throwable) {
            out.put("ok", false)
            out.put("msg", "登录失败：${t.message}")
        }
        return out
    }

    /** 我的课程：name / courseId / clazzid / teacher */
    fun courses(ctx: Context): JSONArray {
        val out = JSONArray()
        try {
            val body = getText(
                "https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&rss=1",
                "https://mooc1.chaoxing.com/", ctx
            )
            val j = JSONObject(body)
            val chs = j.optJSONArray("channelList") ?: return out
            for (i in 0 until chs.length()) {
                val ch = chs.optJSONObject(i) ?: continue
                val content = ch.optJSONObject("content")
                val course = content?.optJSONObject("course") ?: continue
                val data = course.optJSONArray("data") ?: continue
                for (k in 0 until data.length()) {
                    val d = data.optJSONObject(k) ?: continue
                    val name = d.optString("name", "")
                    val cid = d.optString("id", "")
                    if (name.isEmpty() || cid.isEmpty()) continue
                    var clazzid = ""
                    val sq = d.optString("courseSquareUrl", "")
                    val ci = sq.indexOf("classId=")
                    if (ci >= 0) {
                        val end = sq.indexOf('&', ci)
                        clazzid = if (end > 0) sq.substring(ci + 8, end) else sq.substring(ci + 8)
                    }
                    out.put(
                        JSONObject()
                            .put("name", name).put("courseId", cid)
                            .put("clazzid", clazzid)
                            .put("teacher", d.optString("teacherfactor", ""))
                    )
                }
            }
            sp(ctx).edit().putString("courses", out.toString()).apply()
        } catch (_: Throwable) {
        }
        return out
    }

    private fun getText(url: String, referer: String?, ctx: Context): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01")
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        if (referer != null) c.setRequestProperty("Referer", referer)
        val ck = cookies(ctx)
        if (ck.isNotEmpty()) c.setRequestProperty("Cookie", ck)
        val sb = StringBuilder()
        val ins: InputStream? = if (c.responseCode >= 400) c.errorStream else c.inputStream
        if (ins != null) {
            BufferedReader(InputStreamReader(ins, "UTF-8")).use { r ->
                var line: String?
                while (true) {
                    line = r.readLine() ?: break
                    sb.append(line)
                }
            }
        }
        c.disconnect()
        return sb.toString()
    }

    fun notices(ctx: Context): JSONArray {
        val all = JSONArray()
        var lastId = ""
        for (page in 0 until 2) {
            val body = post(
                "$NOTICE/pc/notice/getNoticeList",
                form(
                    "type", "0", "notice_type", "0", "lastValue", lastId, "sort", "0",
                    "folderUUID", "", "kw", "", "startTime", "", "endTime", "", "gKw", "",
                    "gName", "", "year", "", "tag", "", "fidsCode", "",
                    "filterSenderPuids", "", "filterTags", ""
                ),
                "$NOTICE/pc/notice/myNotice", ctx, "$NOTICE/pc/notice/getNoticeList"
            )
            if (body.trim().startsWith("<")) break
            val j = JSONObject(body)
            if (!j.optBoolean("status", false)) break
            val n = j.optJSONObject("notices") ?: break
            val list = n.optJSONArray("list") ?: break
            if (list.length() == 0) break
            for (i in 0 until list.length()) {
                if (all.length() >= 20) break
                val it = list.optJSONObject(i) ?: continue
                val read = it.opt("isread")
                val unread = read == null || read == JSONObject.NULL ||
                    "0" == read.toString() || "false" == read.toString()
                all.put(
                    JSONObject()
                        .put("id", it.optString("idCode", it.optString("id", all.length().toString())))
                        .put("title", strip(it.optString("title", "")).take(140))
                        .put("content", strip(it.optString("content", "")).take(240))
                        .put("sender", strip(it.optString("createrName", "")))
                        .put("time", it.optString("completeTime", ""))
                        .put("unread", unread)
                )
            }
            val next = n.optString("lastGetId", "")
            if (n.optBoolean("lastPage", false) || next.isEmpty() || next == lastId) break
            lastId = next
        }
        return all
    }

    private fun strip(s: String): String = s.replace(Regex("<[^>]+>"), "").trim()
}
