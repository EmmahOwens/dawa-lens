package com.dawainnovation.lens.core.network

import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.data.model.AIAction
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Singleton

class FirebaseAuthInterceptor @Inject constructor(
    private val auth: FirebaseAuth,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val user = auth.currentUser ?: return chain.proceed(original)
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
)

@Serializable
data class GitHubReleaseResponse(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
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
    ): JsonObject

    @GET("fda/resolve-concept")
    suspend fun resolveConcept(@Query("query") query: String): JsonObject

    @POST("doselogs")
    suspend fun createDoseLog(@Body body: JsonObject): JsonObject
}

sealed interface SseChatEvent {
    data class Token(val delta: String) : SseChatEvent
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

        val source = factory.newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (data == "[DONE]") {
                        trySend(SseChatEvent.Complete(buffer.toString(), "Gemini", emptyList(), null))
                        close()
                        return
                    }
                    runCatching {
                        val el: JsonElement = json.parseToJsonElement(data)
                        val obj = el.jsonObject
                        val delta = obj["delta"]?.jsonPrimitive?.content
                            ?: obj["token"]?.jsonPrimitive?.content
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            trySend(SseChatEvent.Token(delta))
                        }
                        if (obj["done"]?.jsonPrimitive?.content == "true" || obj.containsKey("text")) {
                            val fullText = obj["text"]?.jsonPrimitive?.content ?: buffer.toString()
                            val src = obj["source"]?.jsonPrimitive?.content
                            val action = obj["action"]?.let {
                                runCatching { json.decodeFromJsonElement(AIAction.serializer(), it) }.getOrNull()
                            }
                            trySend(SseChatEvent.Complete(fullText, src, emptyList(), action))
                        }
                    }.onFailure {
                        buffer.append(data)
                        trySend(SseChatEvent.Token(data))
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    trySend(SseChatEvent.Error(t?.message ?: "Stream error (${response?.code ?: 0})"))
                    close()
                }
            },
        )

        awaitClose { source.cancel() }
    }
}
