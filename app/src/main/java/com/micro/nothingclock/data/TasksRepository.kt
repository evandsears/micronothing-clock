package com.micro.nothingclock.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class GoogleTaskItem(
    val id: String,
    val title: String,
    val dueMillis: Long? = null,
    val isCompleted: Boolean = false,
    val notes: String = "",
    val listTitle: String = ""
)

class NeedsRemoteConsentException(val consentIntent: Intent) :
    Exception("Additional Google Tasks permission consent required")

@Suppress("DEPRECATION")
class TasksRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("nothing_tasks_cache", Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "TasksRepository"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks.readonly"
        private const val OAUTH_SCOPE_PREFIX = "oauth2:"
        private const val API_BASE_URL = "https://tasks.googleapis.com/tasks/v1"
    }

    private data class HttpResponseResult(
        val code: Int,
        val json: JSONObject?,
        val errorBody: String? = null
    )

    fun getGoogleSignInClient(activity: Activity): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(TASKS_SCOPE))
            .build()
        return GoogleSignIn.getClient(activity, gso)
    }

    fun getSignedInAccount(): GoogleSignInAccount? {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        return if (account != null && GoogleSignIn.hasPermissions(account, Scope(TASKS_SCOPE))) {
            account
        } else {
            null
        }
    }

    fun isConnected(): Boolean {
        return getSignedInAccount() != null
    }

    fun getConnectedAccountEmail(): String? {
        return getSignedInAccount()?.email ?: prefs.getString("connected_email", null)
    }

    fun getLastSyncTime(): Long {
        return prefs.getLong("last_sync_time", 0L)
    }

    fun handleSignInResult(data: Intent?): Result<GoogleSignInAccount> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            if (account != null) {
                prefs.edit()
                    .putString("connected_email", account.email)
                    .putBoolean("is_connected", true)
                    .apply()
                Log.d(TAG, "Google Sign-In succeeded for ${account.email}")
                Result.success(account)
            } else {
                Result.failure(Exception("Sign-in failed: Account was null"))
            }
        } catch (e: ApiException) {
            Log.e(TAG, "Google Sign-In ApiException statusCode=${e.statusCode}", e)
            Result.failure(Exception("Sign-in error (code ${e.statusCode}): ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    fun disconnect(activity: Activity, onComplete: () -> Unit) {
        val client = getGoogleSignInClient(activity)
        // Revoke access as well as sign out so re-connecting shows the full OAuth consent screen
        client.revokeAccess().addOnCompleteListener {
            client.signOut().addOnCompleteListener {
                clearCache()
                invalidateCalendarCache()
                onComplete()
            }
        }
    }

    fun clearCache() {
        prefs.edit().clear().apply()
    }

    private fun invalidateCalendarCache() {
        try {
            context.getSharedPreferences("nothing_calendar_cache", Context.MODE_PRIVATE)
                .edit()
                .remove("cached_date")
                .apply()
        } catch (_: Exception) {}
    }

    suspend fun syncTasks(): Result<List<GoogleTaskItem>> = withContext(Dispatchers.IO) {
        val account = getSignedInAccount()
            ?: return@withContext Result.failure(Exception("Not signed in or tasks permission not granted"))
        val androidAccount = account.account
            ?: return@withContext Result.failure(Exception("No system Google account available"))

        try {
            val scopeStr = "$OAUTH_SCOPE_PREFIX$TASKS_SCOPE"
            var token = GoogleAuthUtil.getToken(context, androidAccount, scopeStr)
            if (token.isNullOrEmpty()) {
                return@withContext Result.failure(Exception("Unable to acquire OAuth token"))
            }

            // 1. Fetch task lists (with automatic token refresh on 401)
            val listsUrl = URL("$API_BASE_URL/users/@me/lists?maxResults=20")
            var listsResp = httpGet(listsUrl, token)
            if (listsResp.code == 401) {
                Log.w(TAG, "OAuth token expired (401), clearing and refreshing token...")
                GoogleAuthUtil.clearToken(context, token)
                token = GoogleAuthUtil.getToken(context, androidAccount, scopeStr)
                listsResp = httpGet(listsUrl, token)
            }

            if (listsResp.code !in 200..299 && listsResp.json == null) {
                val errMsg = "Tasks API HTTP ${listsResp.code}: ${listsResp.errorBody ?: "Request failed"}"
                Log.e(TAG, errMsg)
                return@withContext Result.failure(Exception(errMsg))
            }

            val listItems = mutableListOf<Pair<String, String>>() // (id, title)
            val listsJson = listsResp.json
            if (listsJson != null) {
                val itemsArr = listsJson.optJSONArray("items")
                if (itemsArr != null) {
                    for (i in 0 until itemsArr.length()) {
                        val obj = itemsArr.getJSONObject(i)
                        val id = obj.optString("id")
                        val title = obj.optString("title", "Tasks")
                        if (id.isNotEmpty()) {
                            listItems.add(Pair(id, title))
                        }
                    }
                }
            }

            if (listItems.isEmpty()) {
                listItems.add(Pair("@default", "My Tasks"))
            }

            Log.d(TAG, "Found ${listItems.size} task lists: ${listItems.map { it.second }}")

            // 2. Fetch uncompleted tasks across all lists (up to 10 lists)
            val allTasks = mutableListOf<GoogleTaskItem>()
            for ((listId, listTitle) in listItems.take(10)) {
                val encodedListId = URLEncoder.encode(listId, "UTF-8")
                val tasksUrl = URL("$API_BASE_URL/lists/$encodedListId/tasks?showCompleted=false&showHidden=false&maxResults=100")
                val tasksResp = httpGet(tasksUrl, token)
                val tasksJson = tasksResp.json ?: continue
                val itemsArr = tasksJson.optJSONArray("items") ?: continue

                for (i in 0 until itemsArr.length()) {
                    val taskObj = itemsArr.getJSONObject(i)
                    val id = taskObj.optString("id")
                    val title = taskObj.optString("title").trim()
                    val status = taskObj.optString("status")
                    val dueStr = taskObj.optString("due")
                    val notes = taskObj.optString("notes")
                    val deleted = taskObj.optBoolean("deleted", false)

                    // Only keep non-empty, uncompleted, non-deleted tasks
                    if (title.isNotEmpty() && status != "completed" && !deleted) {
                        val dueMillis = parseRfc3339Date(dueStr)
                        allTasks.add(
                            GoogleTaskItem(
                                id = id,
                                title = title,
                                dueMillis = dueMillis,
                                isCompleted = false,
                                notes = notes,
                                listTitle = listTitle
                            )
                        )
                    }
                }
            }

            Log.d(TAG, "Synced ${allTasks.size} uncompleted tasks: ${allTasks.map { it.title }}")
            saveCachedTasks(allTasks)
            invalidateCalendarCache()
            Result.success(allTasks)
        } catch (e: UserRecoverableAuthException) {
            Log.w(TAG, "UserRecoverableAuthException: remote consent needed", e)
            val consentIntent = e.intent
            if (consentIntent != null) {
                return@withContext Result.failure(NeedsRemoteConsentException(consentIntent))
            }
            Result.failure(Exception("Consent required: please tap Disconnect then Connect Google Tasks again"))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync Google Tasks", e)
            Result.failure(e)
        }
    }

    private fun httpGet(url: URL, bearerToken: String): HttpResponseResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $bearerToken")
                setRequestProperty("Accept", "application/json")
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                HttpResponseResult(code = code, json = JSONObject(body))
            } else {
                val errBody = try {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
                Log.w(TAG, "HTTP GET $url returned $code: $errBody")
                HttpResponseResult(code = code, json = null, errorBody = errBody)
            }
        } catch (e: Exception) {
            Log.e(TAG, "HTTP GET exception for $url", e)
            HttpResponseResult(code = -1, json = null, errorBody = e.message)
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseRfc3339Date(dateStr: String?): Long? {
        if (dateStr.isNullOrEmpty()) return null
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd"
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(dateStr)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return null
    }

    private fun saveCachedTasks(tasks: List<GoogleTaskItem>) {
        val arr = JSONArray()
        for (t in tasks) {
            val obj = JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                t.dueMillis?.let { put("dueMillis", it) }
                put("isCompleted", t.isCompleted)
                put("notes", t.notes)
                put("listTitle", t.listTitle)
            }
            arr.put(obj)
        }
        prefs.edit()
            .putString("cached_tasks_json", arr.toString())
            .putLong("last_sync_time", System.currentTimeMillis())
            .apply()
    }

    fun getCachedTasks(): List<GoogleTaskItem> {
        val jsonStr = prefs.getString("cached_tasks_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<GoogleTaskItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    GoogleTaskItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        dueMillis = if (obj.has("dueMillis")) obj.getLong("dueMillis") else null,
                        isCompleted = obj.optBoolean("isCompleted", false),
                        notes = obj.optString("notes", ""),
                        listTitle = obj.optString("listTitle", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Finds the next most relevant task for today.
     * Note: Google Tasks API stores task due dates as UTC midnight (e.g. 2026-11-30T00:00:00.000Z),
     * so we compare dueMillis against today's local Year/Month/Day converted to UTC midnight.
     * Priority:
     * 1. Tasks due today
     * 2. Overdue tasks (due before today and still open)
     * 3. Undated tasks
     * 4. Next upcoming future task
     */
    fun getTopPriorityTask(): GoogleTaskItem? {
        val tasks = getCachedTasks()
        if (tasks.isEmpty()) return null

        val localNow = Calendar.getInstance()
        val todayUtcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localNow.get(Calendar.YEAR),
                localNow.get(Calendar.MONTH),
                localNow.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
        }
        val startOfTodayUtc = todayUtcCal.timeInMillis
        val endOfTodayUtc = startOfTodayUtc + 24 * 60 * 60 * 1000L - 1L

        // 1. Tasks due today (in UTC date representation)
        val dueToday = tasks.firstOrNull { it.dueMillis != null && it.dueMillis in startOfTodayUtc..endOfTodayUtc }
        if (dueToday != null) return dueToday

        // 2. Overdue tasks (sorted by most recent due date first)
        val overdue = tasks
            .filter { it.dueMillis != null && it.dueMillis < startOfTodayUtc }
            .maxByOrNull { it.dueMillis ?: 0L }
        if (overdue != null) return overdue

        // 3. Undated tasks
        val undated = tasks.firstOrNull { it.dueMillis == null }
        if (undated != null) return undated

        // 4. Nearest upcoming task
        return tasks.minByOrNull { it.dueMillis ?: Long.MAX_VALUE }
    }
}
