package org.ssmap

import android.Manifest
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONException
import org.ssmap.design.screens.profile.AssistantScreen

@Composable
internal fun AssistantRoute(
    preferences: SharedPreferences,
    loadContext: suspend () -> AssistantContext,
    close: () -> Unit,
) {
    val store = remember(preferences) { AssistantStore(preferences) }
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<AssistantSession?>(null) }
    var busy by remember { mutableStateOf(false) }
    var stage by remember { mutableIntStateOf(0) }
    var partial by remember { mutableStateOf("") }
    var notice by remember { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }

    fun runTask(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = 0
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: AssistantFailure) {
                notice = error.label
            } catch (_: JSONException) {
                notice = R.string.ai_response
            } catch (_: java.io.IOException) {
                notice = R.string.ai_network
            } catch (_: Exception) {
                notice = R.string.ai_storage
            } finally {
                stage = 0
                partial = ""
                busy = false
            }
        }
    }
    LaunchedEffect(store) { runTask { session = withContext(Dispatchers.IO) { store.load() } } }

    suspend fun save(next: AssistantSession?) {
        withContext(Dispatchers.IO) { store.save(next) }
        session = next
    }

    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke() else notice = R.string.ai_permission
        pending = null
    }
    fun request(connection: AssistantConnection, discovery: Boolean = false, action: suspend () -> Unit) {
        val endpoint = if (discovery) connection.tagsUrl() else connection.endpoint()
        if (endpoint == null) {
            notice = R.string.ai_invalid
        } else if (connection.local && endpoint.host !in setOf("localhost", "127.0.0.1") &&
            Build.VERSION.SDK_INT >= 37 &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            pending = { runTask(action) }
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else runTask(action)
    }

    AssistantScreen(session, settings, busy, notice, question,
        onQuestion = { question = it },
        onSettings = {
            settings = it
            if (notice != R.string.ai_storage) notice = 0
        },
        discover = { connection, show ->
            request(connection, discovery = true) {
                val models = withContext(Dispatchers.IO) { connection.models() }
                show(models)
                if (models.isEmpty()) notice = R.string.ai_empty
            }
        },
        test = { connection ->
            request(connection) {
                withContext(Dispatchers.IO) { connection.testChat() }
                notice = R.string.ai_success
            }
        },
        configure = { connection ->
            if (connection != null && connection.endpoint() == null) notice = R.string.ai_invalid
            else runTask {
                if (connection != session?.connection || connection == null) {
                    save(connection?.let { AssistantSession(it) })
                    question = ""
                }
                settings = false
            }
        },
        clear = { runTask { save(session?.copy(history = emptyList())) } },
        send = {
            val current = session ?: return@AssistantScreen
            val prompt = question.trim()
            if (prompt.isNotEmpty()) request(current.connection) {
                stage = R.string.ai_planning
                val data = withContext(Dispatchers.Default) { loadContext() }
                val answer = withContext(Dispatchers.IO) {
                    current.reply(prompt, data) { label, text ->
                        stage = label
                        partial = text
                    }
                }
                save(current.copy(history = current.history + Exchange(prompt, answer)))
                question = ""
            }
        }, close = close, stage = stage, partial = partial)
}
