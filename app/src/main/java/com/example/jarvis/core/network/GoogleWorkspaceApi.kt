package com.example.jarvis.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.jarvis.core.security.PromptSanitizer
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = false)
data class GmailMessageListResponse(
    val messages: List<GmailMessageRef>? = null
)

@JsonClass(generateAdapter = false)
data class GmailMessageRef(
    val id: String,
    val threadId: String? = null
)

@JsonClass(generateAdapter = false)
data class GmailMessageDetailResponse(
    val id: String,
    val threadId: String? = null,
    val snippet: String? = null,
    val internalDate: String? = null,
    val labelIds: List<String>? = null,
    val payload: GmailPayload? = null
)

@JsonClass(generateAdapter = false)
data class GmailPayload(
    val headers: List<GmailHeader>? = null
)

@JsonClass(generateAdapter = false)
data class GmailHeader(
    val name: String,
    val value: String
)

interface GmailRestApi {
    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") bearer: String,
        @Query("maxResults") maxResults: Int = 15,
        @Query("q") query: String? = null
    ): GmailMessageListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") bearer: String,
        @Path("id") id: String,
        @Query("format") format: String = "metadata"
    ): GmailMessageDetailResponse
}

@JsonClass(generateAdapter = false)
data class GoogleCalendarListResponse(
    val items: List<GoogleCalendarEventDto>? = null
)

@JsonClass(generateAdapter = false)
data class GoogleCalendarEventDto(
    val id: String,
    val summary: String? = null,
    val description: String? = null,
    val location: String? = null,
    val start: GoogleCalendarDateTime? = null,
    val end: GoogleCalendarDateTime? = null,
    val attendees: List<GoogleCalendarAttendee>? = null
)

@JsonClass(generateAdapter = false)
data class GoogleCalendarDateTime(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null
)

@JsonClass(generateAdapter = false)
data class GoogleCalendarAttendee(
    val email: String? = null
)

interface GoogleCalendarRestApi {
    @GET("calendar/v3/calendars/primary/events")
    suspend fun listEvents(
        @Header("Authorization") bearer: String,
        @Query("maxResults") maxResults: Int = 25,
        @Query("singleEvents") singleEvents: Boolean = true,
        @Query("orderBy") orderBy: String = "startTime",
        @Query("timeMin") timeMinIso: String
    ): GoogleCalendarListResponse
}

enum class IntegrationConnectionState(val label: String) {
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    PERMISSION_DENIED("Permission Denied"),
    CONFIGURATION_REQUIRED("Configuration Required"),
    UNAVAILABLE("Unavailable")
}

class NetworkMonitor(context: Context) {
    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isOnline(): Boolean {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}

class GoogleWorkspaceNetworkClient {
    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val gmailApi: GmailRestApi = Retrofit.Builder()
        .baseUrl("https://gmail.googleapis.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GmailRestApi::class.java)

    val calendarApi: GoogleCalendarRestApi = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleCalendarRestApi::class.java)

    data class FetchedSource(
        val url: String,
        val title: String,
        val sanitizedExcerpt: String,
        val injectionNeutralized: Boolean,
        val fetchedAtMs: Long
    )

    private var lastFetchMs: Long = 0L

    /**
     * Fetches an explicitly permitted HTTPS URL for Agent 03 (Research),
     * enforcing HTTPS-only, rate limiting, and deterministic prompt-injection sanitization.
     */
    suspend fun fetchPermittedHttpsUrl(url: String): Result<FetchedSource> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS permitted sources are allowed."))
        }
        val now = System.currentTimeMillis()
        if (now - lastFetchMs < 1_000L) {
            return@withContext Result.failure(IllegalStateException("Rate limit active. Please wait a second before fetching again."))
        }
        lastFetchMs = now

        runCatching {
            val req = Request.Builder()
                .url(trimmed)
                .header("User-Agent", "JarvisAndroidOS/1.0")
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} from source")
                val rawBody = resp.body?.string().orEmpty().take(32_000)
                val titleMatch = Regex("(?i)<title[^>]*>(.*?)</title>").find(rawBody)
                val title = titleMatch?.groupValues?.getOrNull(1)?.trim()?.take(120) ?: trimmed
                val sanitized = PromptSanitizer.sanitizeUntrustedData(rawBody, trimmed)
                FetchedSource(
                    url = trimmed,
                    title = title,
                    sanitizedExcerpt = sanitized.sanitizedText.take(1_200),
                    injectionNeutralized = sanitized.injectionDetected,
                    fetchedAtMs = System.currentTimeMillis()
                )
            }
        }
    }
}
