package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TelegramResponse<T>(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "result") val result: T? = null,
    @Json(name = "description") val description: String? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramBotUser(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "username") val username: String? = null,
    @Json(name = "first_name") val firstName: String? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramUpdate(
    @Json(name = "update_id") val updateId: Long = 0L,
    @Json(name = "message") val message: TelegramMessage? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramMessage(
    @Json(name = "message_id") val messageId: Long = 0L,
    @Json(name = "chat") val chat: TelegramChat? = null,
    @Json(name = "from") val from: TelegramSender? = null,
    @Json(name = "text") val text: String? = null,
    @Json(name = "date") val date: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class TelegramChat(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "type") val type: String? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramSender(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "username") val username: String? = null,
    @Json(name = "first_name") val firstName: String? = null,
)

interface TelegramBotApi {

    @GET("bot{token}/getMe")
    suspend fun getMe(
        @Path("token") token: String,
    ): TelegramResponse<TelegramBotUser>

    @GET("bot{token}/getUpdates")
    suspend fun getUpdates(
        @Path("token") token: String,
        @Query("offset") offset: Long? = null,
        @Query("timeout") timeoutSeconds: Int = 5,
        @Query("limit") limit: Int = 20,
    ): TelegramResponse<List<TelegramUpdate>>

    @FormUrlEncoded
    @POST("bot{token}/sendMessage")
    suspend fun sendMessage(
        @Path("token") token: String,
        @Field("chat_id") chatId: String,
        @Field("text") text: String,
    ): TelegramResponse<TelegramMessage>

    companion object {
        private const val BASE_URL = "https://api.telegram.org/"

        /**
         * Strictly HTTPS client without body/URL logging so bot tokens
         * are never leaked to Logcat or crash reporters.
         */
        fun create(): TelegramBotApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(TelegramBotApi::class.java)
        }
    }
}
