package com.erhu.erhu.core.network.apple

import com.erhu.erhu.core.common.dispatcher.DispatcherProvider
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.common.result.appResultOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppleMusicTokenProvider
    @Inject
    constructor(
        @AppleWebClient private val client: OkHttpClient,
        private val dispatchers: DispatcherProvider,
    ) {
        private val mutex = Mutex()
        private var cachedToken: String? = null
        private var validUntilMs: Long = 0

        suspend fun getToken(forceRefresh: Boolean = false): AppResult<String> =
            mutex.withLock {
                val now = System.currentTimeMillis()
                if (!forceRefresh && cachedToken != null && now < validUntilMs) {
                    return AppResult.Success(cachedToken!!)
                }

                withContext(dispatchers.io) {
                    appResultOf {
                        val request =
                            Request
                                .Builder()
                                .url("https://music.apple.com/us/browse")
                                .build()

                        val html =
                            client.newCall(request).execute().use { response ->
                                if (!response.isSuccessful) throw Exception("Failed to fetch browse page: ${response.code}")
                                response.body?.string() ?: throw Exception("Empty browse page")
                            }

                        val jsPaths =
                            JS_PATH_REGEX
                                .findAll(html)
                                .map { it.value }
                                .distinct()
                                .filter { "index" in it || "web-client" in it || "apple-music" in it }
                                .toList()

                        var foundToken: String? = null
                        var tokenExpMs: Long? = null

                        for (path in jsPaths) {
                            val jsRequest =
                                Request
                                    .Builder()
                                    .url("https://music.apple.com$path")
                                    .build()
                            val jsContent =
                                client.newCall(jsRequest).execute().use { jsResponse ->
                                    jsResponse.body?.string() ?: ""
                                }

                            val match = JWT_REGEX.find(jsContent)
                            if (match != null) {
                                val token = match.value
                                try {
                                    val payloadBase64 = token.split(".")[1]
                                    val decoded = String(Base64.getUrlDecoder().decode(payloadBase64))
                                    val json = TOKEN_JSON.parseToJsonElement(decoded).jsonObject
                                    val exp = json["exp"]?.jsonPrimitive?.longOrNull
                                    foundToken = token
                                    tokenExpMs = exp?.times(1000L)
                                    break
                                } catch (e: Exception) {
                                    // ignore invalid tokens
                                }
                            }
                        }

                        if (foundToken == null) throw Exception("Could not extract JWT")

                        cachedToken = foundToken
                        if (tokenExpMs != null) {
                            val lifetime = tokenExpMs - now
                            validUntilMs = tokenExpMs - minOf(3600_000L, lifetime / 10)
                        } else {
                            validUntilMs = now + AnimatedArtworkConfig.TTL_NO_ANIMATION_MS
                        }
                        foundToken!!
                    }
                }
            }

        suspend fun invalidate() {
            mutex.withLock {
                cachedToken = null
                validUntilMs = 0
            }
        }

        private companion object {
            val JS_PATH_REGEX = Regex("/assets/[^\"]+\\.js")
            val JWT_REGEX = Regex("(eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)")
            val TOKEN_JSON = Json { ignoreUnknownKeys = true }
        }
    }
