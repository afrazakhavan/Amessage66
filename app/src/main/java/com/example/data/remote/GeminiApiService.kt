package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiPart(
    val text: String
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    val temperature: Double = 0.1,
    val responseMimeType: String = "application/json",
    val responseSchema: GeminiSchema? = null
)

@JsonClass(generateAdapter = true)
data class GeminiSchema(
    val type: String,
    val properties: Map<String, GeminiPropertySchema>? = null,
    val required: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiPropertySchema(
    val type: String,
    val description: String? = null,
    val enum: List<String>? = null,
    val items: GeminiSchema? = null
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    val candidates: List<GeminiCandidate>?
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    val content: GeminiContent?
)

@JsonClass(generateAdapter = true)
data class GeminiSmsVerdict(
    val isAd: Boolean,
    val category: String,
    val confidence: Int,
    val reasonFa: String
)

@JsonClass(generateAdapter = true)
data class GeminiBatchItemVerdict(
    val id: String,
    val isAd: Boolean,
    val category: String,
    val confidence: Int,
    val reasonFa: String
)

@JsonClass(generateAdapter = true)
data class GeminiBatchResponse(
    val results: List<GeminiBatchItemVerdict> = emptyList()
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}
