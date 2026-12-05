package com.hurry.voicechat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val API_BASE = "https://zyora-server-emo9.onrender.com"
private const val ROOM_API_BASE = "https://zyora-server-emo9.onrender.com"

data class RoomSyncResult(val rooms: List<HurryRoom>, val serverTime: Long)
data class HomeBanner(val imageUrl: String, val link: String)

object HurryApi {
    suspend fun fetchHomeBanners(): List<HomeBanner>? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL("$API_BASE/api/banners").openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
            try {
                if (connection.responseCode !in 200..299) throw java.io.IOException("Banner request failed")
                val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val rows = root.optJSONArray("banners") ?: JSONArray()
                buildList {
                    for (index in 0 until rows.length()) {
                        val item = rows.optJSONObject(index) ?: continue
                        val image = item.optString("imageUrl").trim()
                        if (image.startsWith("https://")) {
                            add(HomeBanner(image, item.optString("link").trim()))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    suspend fun bindInvite(inviterId: String, targetId: String, idToken: String, source: String = "link"): JSONObject? = inviteRequest("/api/invites/bind", JSONObject().put("inviterId", inviterId).put("targetId", targetId).put("source", source), idToken)
    suspend fun claimInvite(userId: String, idToken: String): JSONObject? = inviteRequest("/api/invites/claim", JSONObject().put("userId", userId), idToken)
    suspend fun recordInviteShare(userId: String, idToken: String, platform: String): JSONObject? = inviteRequest("/api/invites/share", JSONObject().put("userId", userId).put("platform", platform), idToken)
    suspend fun inviteStats(userId: String, idToken: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = java.net.URLEncoder.encode(userId, "UTF-8")
            val c = URL("$API_BASE/api/invites/$encoded").openConnection() as HttpURLConnection
            c.requestMethod = "GET"; c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("Authorization", "Bearer $idToken")
            try { val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream; JSONObject(stream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
        }.getOrNull()
    }
    private suspend fun inviteRequest(path: String, body: JSONObject, idToken: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("$API_BASE$path").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Authorization", "Bearer $idToken")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            try { val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream; JSONObject(stream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
        }.getOrNull()
    }

    suspend fun roomsUpdatedSince(sinceUpdatedAt: Long): RoomSyncResult? = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = "$ROOM_API_BASE/api/rooms?sinceUpdatedAt=$sinceUpdatedAt"
            val c = URL(endpoint).openConnection() as HttpURLConnection
            c.requestMethod = "GET"
            // Render free-tier may need tens of seconds to wake after idle.
            // A 5-second timeout aborts the first cold-start fetch; Home then waits
            // 150 seconds before retrying, making the homepage appear stuck.
            c.connectTimeout = 10_000
            c.readTimeout = 60_000
            // Room state is mutable and server replies are explicitly no-store.
            // Never let HttpURLConnection return an older room snapshot from its cache.
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache")
            c.setRequestProperty("Pragma", "no-cache")
            try {
                val status = c.responseCode
                if (status !in 200..299) throw java.io.IOException("Room sync failed: HTTP $status")
                val root = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val array = root.optJSONArray("rooms") ?: JSONArray()
                val parsedRooms = buildList {
                    for (i in 0 until array.length()) {
                        val o = array.optJSONObject(i) ?: continue
                        val id = o.optString("roomId").takeIf { it.isNotBlank() && it != "null" }
                            ?: o.optString("accountId").takeIf { it.isNotBlank() && it != "null" }
                            ?: o.optString("id").takeIf { it.isNotBlank() && it != "null" }
                            ?: continue
                        val rawImage = sequenceOf("dp", "image", "roomDp", "roomImage", "avatarUrl", "profileImage")
                            .map { key -> o.optString(key, "").trim() }
                            .firstOrNull { it.isNotEmpty() && it != "null" && it != "undefined" }
                            .orEmpty()
                        val roomImage = when {
                            rawImage.startsWith("data:image/", ignoreCase = true) || rawImage.isBlank() ->
                                "$ROOM_API_BASE/api/rooms/image?roomId=${java.net.URLEncoder.encode(id, "UTF-8")}"
                            rawImage.startsWith("/") -> "$ROOM_API_BASE$rawImage"
                            else -> rawImage
                        }
                        add(
                            HurryRoom(
                                id = id,
                                name = o.optString("roomName", o.optString("name", "Room")),
                                image = roomImage,
                                announcement = o.optString("announcement", o.optString("message", "")),
                                country = sequenceOf("countryName", "country", "countryCode", "country_code", "nationality", "location", "flag")
                                    .map { key -> o.optString(key, "").trim() }
                                    .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
                                    .orEmpty(),
                                locked = o.optBoolean("isLocked", false),
                                accountId = o.optString("accountId", id).takeIf { it.isNotBlank() && it != "null" } ?: id
                            )
                        )
                    }
                }
                RoomSyncResult(parsedRooms, root.optLong("serverTime", 0L))
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }
}
