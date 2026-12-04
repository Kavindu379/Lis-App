package com.lifecare.lis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** A session is kept in memory only. URLs and tokens are never logged. */
class PatientApi(private val baseUrl: String = BuildConfig.API_BASE_URL) {
    private val root: String = baseUrl.trim().trimEnd('/')
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    val configured: Boolean get() = try {
        val uri = URI(root)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null
    } catch (_: Exception) { false }

    suspend fun request(path: String, method: String = "GET", token: String? = null, body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        if (!configured) throw ApiException("The laboratory server is not configured yet.")
        try {
            val payload = body?.toString()?.toRequestBody("application/json; charset=utf-8".toMediaType())
                ?: if (method in listOf("POST", "PUT", "PATCH")) ByteArray(0).toRequestBody(null) else null
            val builder = Request.Builder().url("$root/$path").header("Accept", "application/json").method(method, payload)
            if (token != null) builder.header("Authorization", "Bearer $token")
            client.newCall(builder.build()).execute().use { result ->
                val response = result.body?.string().orEmpty()
                if (!result.isSuccessful) {
                    val message = try { JSONObject(response).optString("message") } catch (_: Exception) { "" }
                    throw ApiException(if (result.code == 401) "Your session or credentials are invalid. Please sign in again." else message.ifBlank { "Request failed (HTTP ${result.code})." }, result.code)
                }
                response
            }
        } catch (e: ApiException) { throw e }
        catch (e: java.io.IOException) {
            if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException || e is java.net.NoRouteToHostException) throw NetworkUnavailableException()
            throw ApiException("Unable to establish a secure connection to the laboratory server.")
        }
        catch (_: Exception) { throw ApiException("Unable to process the server response.") }
    }
    suspend fun login(email: String, password: String) = JSONObject(request("auth/login", "POST", body = JSONObject().put("email", email).put("password", password)))
    suspend fun verifyTwoFactor(userId: String, code: String) = JSONObject(request("auth/verify-2fa", "POST", body = JSONObject().put("userId", userId).put("code", code)))
    suspend fun resendTwoFactor(userId: String) = request("auth/resend-2fa", "POST", body = JSONObject().put("userId", userId))
    suspend fun setupTwoFactor(token: String, method: String) = JSONObject(request("auth/setup-2fa", "POST", token, JSONObject().put("method", method)))
    suspend fun confirmTwoFactor(token: String, method: String, secret: String, code: String) = request("auth/confirm-2fa", "POST", token, JSONObject().put("method", method).put("secret", secret).put("code", code))
    suspend fun requestDisableTwoFactor(token: String) = request("auth/request-disable-2fa", "POST", token)
    suspend fun disableTwoFactor(token: String, code: String) = request("auth/disable-2fa", "POST", token, JSONObject().put("code", code))
    suspend fun register(body: JSONObject) = JSONObject(request("auth/register", "POST", body = body))
    suspend fun appointments(token: String) = JSONArray(request("appointments", token = token))
    suspend fun tests(token: String) = JSONObject(request("tests", token = token)).getJSONArray("tests")
    suspend fun results(token: String, id: String) = JSONArray(request("results/appointment/${safeId(id)}", token = token))
    suspend fun profile(token: String) = JSONObject(request("profile", token = token))
    suspend fun updateProfile(token: String, profile: JSONObject) = JSONObject(request("profile", "PUT", token, profile))
    suspend fun changePassword(token: String, body: JSONObject) = request("profile/change-password", "PUT", token, body)
    suspend fun book(token: String, body: JSONObject) = request("appointments", "POST", token, body)
    suspend fun cancel(token: String, id: String) = request("appointments/${safeId(id)}/cancel", "PATCH", token)
    suspend fun logout(token: String) = request("auth/logout", "POST", token)
    private fun safeId(id: String): String {
        if (!id.matches(Regex("[A-Za-z0-9_-]+"))) throw ApiException("Invalid record identifier.")
        return id
    }
}
open class ApiException(message: String, val status: Int = 0) : Exception(message)
class NetworkUnavailableException : ApiException("Unable to reach the laboratory server. Check your connection.")
