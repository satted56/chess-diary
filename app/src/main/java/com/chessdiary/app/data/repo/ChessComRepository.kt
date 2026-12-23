package com.chessdiary.app.data.repo

import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.data.network.ArchiveGamesResponse
import com.chessdiary.app.data.network.ArchivesResponse
import com.chessdiary.app.data.network.ChessComMapper
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

sealed class SyncResult {
    data class Success(val games: List<GameEntity>, val fetchedArchives: Int) : SyncResult()
    data object UserNotFound : SyncResult()
    data class RetryLater(val reason: String) : SyncResult()
}

class ChessComRepository(
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = defaultJson(),
) {

    fun fetchGames(username: String, fullSync: Boolean): SyncResult {
        val user = username.trim().lowercase()
        if (user.isBlank()) return SyncResult.UserNotFound

        val archives = when (val r = getArchives(user)) {
            is ArchivesFetch.Success -> r.urls
            is ArchivesFetch.NotFound -> return SyncResult.UserNotFound
            is ArchivesFetch.Retry -> return SyncResult.RetryLater(r.reason)
        }

        val selected = selectArchives(archives, fullSync)
        if (selected.isEmpty()) return SyncResult.Success(emptyList(), 0)

        val allGames = mutableListOf<GameEntity>()
        for (url in selected) {
            when (val r = getArchiveGames(url, user)) {
                is ArchiveGamesFetch.Success -> allGames.addAll(r.games)
                is ArchiveGamesFetch.NotFound -> { /* skip missing month */ }
                is ArchiveGamesFetch.Retry -> return SyncResult.RetryLater(r.reason)
            }
        }
        return SyncResult.Success(allGames, selected.size)
    }

    private sealed class ArchivesFetch {
        data class Success(val urls: List<String>) : ArchivesFetch()
        data object NotFound : ArchivesFetch()
        data class Retry(val reason: String) : ArchivesFetch()
    }

    private sealed class ArchiveGamesFetch {
        data class Success(val games: List<GameEntity>) : ArchiveGamesFetch()
        data object NotFound : ArchiveGamesFetch()
        data class Retry(val reason: String) : ArchiveGamesFetch()
    }

    private fun getArchives(user: String): ArchivesFetch {
        val url = "https://api.chess.com/pub/player/$user/games/archives"
        val response = executeGet(url) ?: return ArchivesFetch.Retry("No internet connection")
        response.use { resp ->
            return when {
                resp.code == 404 -> ArchivesFetch.NotFound
                resp.code == 429 || resp.code >= 500 -> ArchivesFetch.Retry("Temporary error (${resp.code})")
                !resp.isSuccessful -> ArchivesFetch.Retry("HTTP ${resp.code}")
                else -> {
                    val body = resp.body?.string() ?: return ArchivesFetch.Retry("Empty response")
                    try {
                        val parsed = json.decodeFromString(ArchivesResponse.serializer(), body)
                        ArchivesFetch.Success(parsed.archives)
                    } catch (e: Exception) {
                        ArchivesFetch.Retry("Invalid response")
                    }
                }
            }
        }
    }

    private fun getArchiveGames(url: String, savedUsername: String): ArchiveGamesFetch {
        val response = executeGet(url) ?: return ArchiveGamesFetch.Retry("No internet connection")
        response.use { resp ->
            return when {
                resp.code == 404 -> ArchiveGamesFetch.NotFound
                resp.code == 429 || resp.code >= 500 -> ArchiveGamesFetch.Retry("Temporary error (${resp.code})")
                !resp.isSuccessful -> ArchiveGamesFetch.Retry("HTTP ${resp.code}")
                else -> {
                    val body = resp.body?.string() ?: return ArchiveGamesFetch.Retry("Empty response")
                    try {
                        val parsed = json.decodeFromString(ArchiveGamesResponse.serializer(), body)
                        val mapped = parsed.games.mapNotNull { ChessComMapper.mapToEntity(it, savedUsername) }
                        ArchiveGamesFetch.Success(mapped)
                    } catch (e: Exception) {
                        ArchiveGamesFetch.Retry("Invalid response")
                    }
                }
            }
        }
    }

    private fun executeGet(url: String): okhttp3.Response? {
        val request = Request.Builder().url(url).get().build()
        return try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        fun selectArchives(archives: List<String>, fullSync: Boolean, now: YearMonth = YearMonth.now(ZoneOffset.UTC)): List<String> {
            if (archives.isEmpty()) return emptyList()
            val sorted = archives.sorted() // YYYY/MM lexicographic = chronological
            return if (fullSync) {
                sorted.takeLast(3).reversed() // newest first
            } else {
                val current = String.format("%04d/%02d", now.year, now.monthValue)
                val prev = now.minusMonths(1)
                val prevStr = String.format("%04d/%02d", prev.year, prev.monthValue)
                sorted.filter { it.endsWith("/$current") || it.endsWith("/$prevStr") }.sortedDescending()
            }
        }
    }
}

class UserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request().newBuilder()
            .header("User-Agent", "ChessDiary/1.0 (Android; personal project)")
            .build()
        return chain.proceed(request)
    }
}
