package com.xeqm.panel.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xeqm.panel.data.PairingLink
import com.xeqm.panel.data.PanelClient
import com.xeqm.panel.data.PanelError
import com.xeqm.panel.data.Server
import com.xeqm.panel.data.ServerStore
import com.xeqm.panel.data.Summary
import com.xeqm.panel.work.CheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The last answer from a server: its summary (kept while a refresh fails) and the error of the last try, if any. */
data class Loaded(val summary: Summary?, val error: String?, val at: Long)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ServerStore(app)

    val servers = mutableStateListOf<Server>().apply { addAll(store.all()) }
    val loaded = mutableStateMapOf<String, Loaded>()
    var refreshing by mutableStateOf(false)
        private set
    var backgroundChecks by mutableStateOf(store.backgroundChecks)
        private set

    /** A pairing link waiting for the user to confirm (from the camera, or pasted). */
    var pendingLink by mutableStateOf<String?>(null)

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            servers.toList().map { s -> async { refreshOne(s) } }.awaitAll()
            refreshing = false
        }
    }

    fun refresh(server: Server) = viewModelScope.launch { refreshOne(server) }

    private suspend fun refreshOne(s: Server) {
        val result = withContext(Dispatchers.IO) {
            try {
                Loaded(PanelClient.fetchSummary(s), null, System.currentTimeMillis())
            } catch (e: PanelError) {
                Loaded(loaded[s.id]?.summary, e.message, System.currentTimeMillis())
            }
        }
        loaded[s.id] = result
    }

    /** Checks the link and the key against the panel, then saves the server. Calls back with an error or null. */
    fun addServer(link: String, done: (String?) -> Unit) = viewModelScope.launch {
        val error = withContext(Dispatchers.IO) {
            try {
                val p = PairingLink.parse(link)
                val summary = PanelClient.fetchSummary(Server("new", p.name, p.url, p.token, p.pin))
                val server = store.add(p, summary.serverName.ifBlank { p.name })
                withContext(Dispatchers.Main) {
                    servers.removeAll { it.url == server.url }
                    servers.add(server)
                    loaded[server.id] = Loaded(summary, null, System.currentTimeMillis())
                }
                null
            } catch (e: IllegalArgumentException) {
                e.message
            } catch (e: PanelError) {
                e.message
            }
        }
        if (error == null) pendingLink = null
        done(error)
    }

    fun removeServer(server: Server) {
        store.remove(server.id)
        servers.removeAll { it.id == server.id }
        loaded.remove(server.id)
    }

    fun setBackground(on: Boolean) {
        store.backgroundChecks = on
        backgroundChecks = on
        CheckWorker.schedule(getApplication(), on)
    }
}
