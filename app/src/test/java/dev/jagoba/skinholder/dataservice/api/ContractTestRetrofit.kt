package dev.jagoba.skinholder.dataservice.api

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.jagoba.skinholder.di.NetworkModule
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Retrofit

internal fun contractRetrofit(answer: (Request) -> Pair<Int, String>): Retrofit = Retrofit.Builder()
    .baseUrl("https://skinholder.example/")
    .client(testHttpClient(answer))
    .addConverterFactory(NetworkModule.businessJsonConverter())
    .build()

internal fun testHttpClient(answer: (Request) -> Pair<Int, String>): OkHttpClient = OkHttpClient.Builder()
    .addInterceptor { chain ->
        val request = chain.request()
        val (code, json) = answer(request)
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Test response")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()
    }
    .build()

internal fun Request.jsonBody(): JsonObject {
    val buffer = Buffer()
    checkNotNull(body).writeTo(buffer)
    return JsonParser.parseString(buffer.readUtf8()).asJsonObject
}
