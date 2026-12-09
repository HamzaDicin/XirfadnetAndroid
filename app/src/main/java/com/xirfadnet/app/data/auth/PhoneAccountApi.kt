package com.xirfadnet.app.data.auth

import com.xirfadnet.app.data.supabase.PhoneAccountException
import com.xirfadnet.app.data.supabase.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Calls the existing phone-account Edge Function exactly as the website does
 * (src/lib/phoneAccount.ts). Errors come back as {"error": "<code>"}.
 */
@Singleton
class PhoneAccountApi @Inject constructor(
    private val config: SupabaseConfig,
    private val json: Json,
) {
    private val http by lazy { HttpClient(OkHttp) { expectSuccess = false } }

    suspend fun signUp(phone: String, password: String, fullName: String, lang: String) {
        call(
            buildJsonObject {
                put("action", "signup")
                put("phone", phone)
                put("password", password)
                put("full_name", fullName)
                put("lang", lang)
            },
        )
    }

    private suspend fun call(body: JsonObject): JsonObject {
        val response = http.post("${config.url.trimEnd('/')}/functions/v1/phone-account") {
            header("apikey", config.anonKey)
            header("Authorization", "Bearer ${config.anonKey}")
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = response.bodyAsText()
        val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (!response.status.isSuccess()) {
            throw PhoneAccountException(parsed?.get("error")?.jsonPrimitive?.content ?: "generic")
        }
        return parsed ?: JsonObject(emptyMap())
    }
}
