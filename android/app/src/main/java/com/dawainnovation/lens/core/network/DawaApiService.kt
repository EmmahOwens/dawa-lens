package com.dawainnovation.lens.core.network

import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.data.model.AIAction
import com.dawainnovation.lens.core.di.FirebaseClients
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import javax.inject.Inject
import javax.inject.Singleton

class FirebaseAuthInterceptor @Inject constructor(
    private val firebaseClients: FirebaseClients,
) : Interceptor {
    private val apiHost: String? = BuildConfig.API_BASE_URL.toHttpUrlOrNull()?.host

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Authorization") != null ||
            apiHost == null ||
            !original.url.host.equals(apiHost, ignoreCase = true)
        ) {
            return chain.proceed(original)
        }
        val user = firebaseClients.auth?.currentUser ?: return chain.proceed(original)
        val token = runCatching {
            runBlocking { user.getIdToken(false).await()?.token }
        }.getOrNull()

        val req = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(req)
    }
}

@Serializable
data class PillIdRequest(
    val image: String? = null,
    val patientAge: String? = null,
    val ocrText: String = "",
)

@Serializable
data class PillIdMatch(
    val name: String = "",
    val genericName: String? = null,
    val dosage: String? = null,
    val confidence: Double = 0.0,
    val description: String? = null,
    val warnings: List<String> = emptyList(),
    val fdaApproved: Boolean? = null,
    val rxcui: String? = null,
)

@Serializable
data class PillIdResponse(
    val identified: Boolean = false,
    val medicine: PillIdMatch? = null,
    val alternatives: List<PillIdMatch> = emptyList(),
    val rawText: String? = null,
    val provider: String? = null,
)

@Serializable
data class CoachResponse(
    val advice: String = "",
    val patterns: List<String> = emptyList(),
    val adherenceScore: Int = 0,
)

@Serializable
data class HealthDiscoveriesResponse(
    val healthTip: String = "",
    val didYouKnow: String = "",
)

@Serializable
data class EmotionReflectionResponse(
    val reflection: String = "",
    val affirmation: String = "",
    val tip: String = "",
)

@Serializable
data class NutritionalGuidanceResponse(
    val warnings: List<NutritionalWarning> = emptyList(),
    val recommendations: List<NutritionalRecommendation> = emptyList(),
)

@Serializable
data class NutritionalWarning(val explanation: String = "", val food: String = "")

@Serializable
data class NutritionalRecommendation(val food: String = "", val benefit: String = "")

@Serializable
data class ChatResponse(
    val text: String = "",
    val source: String = "Gemini",
    val suggestions: List<String> = emptyList(),
    val action: AIAction? = null,
)

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
    val digest: String? = null,
)

@Serializable
data class GitHubReleaseResponse(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

interface DawaApiService {
    @GET("/api/health")
    suspend fun warmHealth(): JsonObject

    @POST("vision/pill-id")
    suspend fun identifyPill(@Body body: PillIdRequest): JsonObject

    @POST("ai/coach")
    suspend fun getCoachAdvice(@Body body: JsonObject): CoachResponse

    @POST("ai/health-discoveries")
    suspend fun getHealthDiscoveries(): HealthDiscoveriesResponse

    @POST("ai/holistic-safety")
    suspend fun checkHolisticSafety(@Body body: JsonObject): JsonObject

    @POST("ai/travel")
    suspend fun getTravelAdvice(@Body body: JsonObject): JsonObject

    @POST("ai/wellness-insight")
    suspend fun getWellnessInsight(@Body body: JsonObject): JsonObject

    @POST("ai/meal-check")
    suspend fun checkMealSafety(@Body body: JsonObject): JsonObject

    @POST("ai/nutritional-guidance")
    suspend fun getNutritionalGuidance(@Body body: JsonObject): NutritionalGuidanceResponse

    @POST("ai/emotion-reflection")
    suspend fun getEmotionReflection(@Body body: JsonObject): EmotionReflectionResponse

    @POST("ai/chat")
    suspend fun chat(@Body body: JsonObject): ChatResponse

    @GET("fda/drug-profile")
    suspend fun getDrugProfile(
        @Query("query") query: String,
        @Query("age") age: Int? = null,
        @Query("gender") gender: String? = null,
        @Query("conditions") conditions: String? = null,
        @Query("allergies") allergies: String? = null,
    ): JsonObject

    @POST("fda/check-safety")
    suspend fun checkFdaMultiSafety(@Body body: JsonObject): JsonObject

    @POST("fda/ddi-check")
    suspend fun checkDdi(@Body body: JsonObject): JsonObject

    @GET("fda/resolve-concept")
    suspend fun resolveConcept(@Query("query") query: String): JsonObject

    @GET
    suspend fun fetchExternalJson(@Url fullUrl: String): JsonObject

    @POST("doselogs")
    suspend fun createDoseLog(@Body body: JsonObject): JsonObject

    @DELETE("doselogs/{id}")
    suspend fun deleteDoseLog(@Path("id") id: String): JsonObject

    @GET("sync/snapshot")
    suspend fun getSyncSnapshot(): JsonObject

    @POST("medicines")
    suspend fun createMedicine(@Body body: JsonObject): JsonObject

    @PATCH("medicines/{id}")
    suspend fun updateMedicine(@Path("id") id: String, @Body body: JsonObject): JsonObject

    @DELETE("medicines/{id}")
    suspend fun deleteMedicine(@Path("id") id: String): JsonObject

    @POST("reminders")
    suspend fun createReminder(@Body body: JsonObject): JsonObject

    @PATCH("reminders/{id}")
    suspend fun updateReminder(@Path("id") id: String, @Body body: JsonObject): JsonObject

    @DELETE("reminders/{id}")
    suspend fun deleteReminder(@Path("id") id: String): JsonObject

    @POST("patients")
    suspend fun createPatient(@Body body: JsonObject): JsonObject

    @PATCH("patients/{id}")
    suspend fun updatePatient(@Path("id") id: String, @Body body: JsonObject): JsonObject

    @DELETE("patients/{id}")
    suspend fun deletePatient(@Path("id") id: String): JsonObject

    @POST("wellness")
    suspend fun createWellnessLog(@Body body: JsonObject): JsonObject

    @DELETE("wellness/{id}")
    suspend fun deleteWellnessLog(@Path("id") id: String): JsonObject

    @POST("users")
    suspend fun upsertUser(@Body body: JsonObject): JsonObject

    @DELETE("users/{uid}")
    suspend fun deleteUserAccount(@Path("uid") uid: String): JsonObject

    @POST("caregivers/invites")
    suspend fun createCaregiverInvite(@Body body: JsonObject): JsonObject

    @POST("caregivers/claim")
    suspend fun claimCaregiverInvite(@Body body: JsonObject): JsonObject

    @GET("caregivers/links")
    suspend fun getCaregiverLinks(): JsonObject

    @DELETE("caregivers/links/{linkId}")
    suspend fun revokeCaregiverLink(@Path("linkId") linkId: String): JsonObject
}

sealed interface SseChatEvent {
    data class PartialText(val visibleText: String) : SseChatEvent
    data class Complete(
        val text: String,
        val source: String?,
        val suggestions: List<String>,
        val action: AIAction?,
    ) : SseChatEvent
    data class Error(val message: String) : SseChatEvent
}

@Singleton
class SseChatClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val metaDelimRegex = Regex(
        "(?:###\\s*METADATA\\s*###|---\\s*METADATA\\s*---|###METADATA###|---METADATA---)",
        RegexOption.IGNORE_CASE,
    )

    private fun extractVisibleStreamingText(allText: String): String {
        val delimMatch = metaDelimRegex.find(allText)
        var visible = if (delimMatch != null) {
            allText.substring(0, delimMatch.range.first)
        } else {
            allText.replace(Regex("(?:###|---|###\\s*META?D?A?T?A?)\\s*$", RegexOption.IGNORE_CASE), "")
        }
        val trailingJson = Regex(
            "\\n\\s*\\{\\s*\"(?:text|message|response|suggestions|source|action)\"",
            RegexOption.IGNORE_CASE,
        ).find(visible)
        if (trailingJson != null) {
            visible = visible.substring(0, trailingJson.range.first)
        }
        return visible
            .replace(Regex("\\[(?:Previous\\s+)?suggestions(?:\\s+offered)?:\\s*.*?\\]", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("(?:\\r?\\n\\s*[-*_]{3,}\\s*)+$"), "")
    }

    private fun splitFinalStream(allText: String): SseChatEvent.Complete {
        val delimMatch = metaDelimRegex.find(allText)
        var displayText: String
        var rawMeta = ""

        if (delimMatch != null) {
            displayText = extractVisibleStreamingText(allText).trim()
            rawMeta = allText.substring(delimMatch.range.last + 1).trim()
        } else {
            val trailingObj = Regex("(\\{[\\s\\S]*\\})\\s*$").find(allText)
            if (trailingObj != null) {
                val candidateRaw = trailingObj.groupValues[1]
                val parsed = runCatching { json.parseToJsonElement(candidateRaw).jsonObject }.getOrNull()
                if (parsed != null && (parsed.containsKey("suggestions") || parsed.containsKey("action") || parsed.containsKey("source") || parsed.containsKey("text"))) {
                    rawMeta = candidateRaw
                    displayText = extractVisibleStreamingText(allText.substring(0, trailingObj.range.first)).trim()
                    if (displayText.isBlank()) {
                        displayText = parsed["text"]?.jsonPrimitive?.content.orEmpty()
                    }
                } else {
                    displayText = extractVisibleStreamingText(allText).trim()
                }
            } else {
                displayText = extractVisibleStreamingText(allText).trim()
            }
        }

        var source: String? = "Gemini"
        var suggestions: List<String> = emptyList()
        var action: AIAction? = null

        if (rawMeta.isNotBlank()) {
            val cleanJson = rawMeta
                .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*```$"), "")
                .trim()
            runCatching {
                val obj = json.parseToJsonElement(cleanJson).jsonObject
                source = obj["source"]?.jsonPrimitive?.content ?: source
                suggestions = (obj["suggestions"] as? JsonArray)
                    ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                    ?: emptyList()
                action = obj["action"]?.let { actEl ->
                    if (actEl is JsonObject) {
                        runCatching { json.decodeFromJsonElement(AIAction.serializer(), actEl) }.getOrNull()
                    } else null
                }
            }
        }

        return SseChatEvent.Complete(
            text = displayText,
            source = source,
            suggestions = suggestions,
            action = action,
        )
    }

    fun streamChat(payload: JsonObject): Flow<SseChatEvent> = callbackFlow {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/ai/chat/stream"
        val request = Request.Builder()
            .url(url)
            .post(json.encodeToString(payload).toRequestBody(mediaType))
            .header("Accept", "text/event-stream")
            .build()

        val factory = EventSources.createFactory(okHttpClient)
        val buffer = StringBuilder()
        var completed = false

        val source = factory.newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    val trimmed = data.trim()
                    if (trimmed == "[DONE]") {
                        if (!completed) {
                            completed = true
                            trySend(splitFinalStream(buffer.toString()))
                        }
                        close()
                        return
                    }
                    runCatching {
                        val obj = json.parseToJsonElement(trimmed).jsonObject
                        val openAiDelta = (obj["choices"] as? JsonArray)
                            ?.firstOrNull()
                            ?.jsonObject
                            ?.get("delta")
                            ?.jsonObject
                            ?.get("content")
                            ?.jsonPrimitive
                            ?.content
                        val directDelta = obj["delta"]?.jsonPrimitive?.content
                            ?: obj["token"]?.jsonPrimitive?.content

                        val chunk = openAiDelta ?: directDelta
                        if (!chunk.isNullOrEmpty()) {
                            buffer.append(chunk)
                            trySend(SseChatEvent.PartialText(extractVisibleStreamingText(buffer.toString())))
                        } else if (obj.containsKey("text")) {
                            val full = obj["text"]?.jsonPrimitive?.content.orEmpty()
                            buffer.clear()
                            buffer.append(full)
                            completed = true
                            val src = obj["source"]?.jsonPrimitive?.content
                            val suggs = (obj["suggestions"] as? JsonArray)
                                ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                                ?: emptyList()
                            val act = obj["action"]?.let {
                                runCatching { json.decodeFromJsonElement(AIAction.serializer(), it) }.getOrNull()
                            }
                            trySend(SseChatEvent.Complete(full, src, suggs, act))
                        }
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    if (!completed && buffer.isNotEmpty()) {
                        completed = true
                        trySend(splitFinalStream(buffer.toString()))
                    }
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    if (!completed && buffer.isNotEmpty()) {
                        completed = true
                        trySend(splitFinalStream(buffer.toString()))
                    } else {
                        trySend(SseChatEvent.Error(t?.message ?: "Stream error (${response?.code ?: 0})"))
                    }
                    close()
                }
            },
        )

        awaitClose { source.cancel() }
    }
}
