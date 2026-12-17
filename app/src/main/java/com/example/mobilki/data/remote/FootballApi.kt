package com.example.mobilki.data.remote

import com.example.mobilki.domain.FootballFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response as HttpResponse
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

val footballJson = Json { ignoreUnknownKeys = true }

interface FootballDataApi {
    @GET("matches")
    suspend fun dayMatches(@Query("dateFrom") from: String, @Query("dateTo") to: String): Response<JsonObject>
    @GET("teams/{id}") suspend fun team(@Path("id") id: Int): Response<JsonObject>
    @GET("competitions") suspend fun competitions(): Response<JsonObject>
    @GET("competitions/{id}/teams")
    suspend fun teams(@Path("id") competition: Int): Response<JsonObject>
    @GET("competitions/{id}/matches")
    suspend fun matches(@Path("id") competition: Int, @Query("season") season: Int?): Response<JsonObject>
    @GET("competitions/{id}/standings")
    suspend fun standings(@Path("id") competition: Int, @Query("season") season: Int?): Response<JsonObject>
}

class ApiTokenInterceptor(private val token: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): HttpResponse {
        val secret = token().trim()
        if (secret.isEmpty()) throw java.io.IOException("Football data token not configured")
        return chain.proceed(chain.request().newBuilder().header("X-Auth-Token", secret).build())
    }
}

fun createFootballDataApi(token: () -> String, baseUrl: String = "https://api.football-data.org/v4/"): FootballDataApi {
    val client = OkHttpClient.Builder()
        .addInterceptor(ApiTokenInterceptor(token))
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS).retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()
    return Retrofit.Builder().baseUrl(baseUrl).client(client)
        .addConverterFactory(footballJson.asConverterFactory("application/json".toMediaType()))
        .build().create(FootballDataApi::class.java)
}

inline fun <reified T> decodeFootballData(body: JsonObject): T {
    // Do not surface provider messages, which can echo request details.
    body["errorCode"]?.jsonPrimitive?.intOrNull?.let { throw FootballFailure.Http(it) }
    return try { footballJson.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), body) }
    catch (_: kotlinx.serialization.SerializationException) { throw FootballFailure.InvalidPayload() }
    catch (_: IllegalArgumentException) { throw FootballFailure.InvalidPayload() }
}
