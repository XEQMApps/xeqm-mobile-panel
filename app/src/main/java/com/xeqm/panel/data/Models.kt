package com.xeqm.panel.data

import org.json.JSONArray
import org.json.JSONObject

/** A paired panel. [pin] is the base64url SHA-256 of the panel's certificate, used only when the phone does not trust it. */
data class Server(
    val id: String,
    val name: String,
    val url: String,
    val token: String,
    val pin: String,
)

data class Node(
    val n: Int,
    val name: String,
    val container: String,      // running, exited, created, restarting, paused or none
    val hasKeys: Boolean,
    val answering: Boolean,
    val synced: Boolean,
    val syncNote: String,
    val height: Long?,
    val target: Long?,
    val peers: Int?,
    val network: String,        // ACTIVE, DOWN, AWAITING, NOT_REGISTERED, FREE or UNKNOWN
    val downtimeBlocks: Int?,
    val sessionRouter: String,
)

data class Master(val container: String, val height: Long?, val target: Long?, val synced: Boolean, val peers: Int?)

data class Rewards(val perBlock: Double?, val perDay: Double?, val activeNodes: Double?, val perNodeDay: Double?)

data class Summary(
    val api: Int,
    val time: Long,
    val serverName: String,
    val version: String,
    val busy: String,
    val master: Master?,
    val nodes: List<Node>,
    val networkOk: Boolean,
    val networkError: String,
    val alertsNow: List<String>,
    val alertsRecent: List<String>,
    val rewards: Rewards?,
) {
    companion object {
        fun parse(j: JSONObject): Summary {
            val server = j.getJSONObject("server")
            val network = j.optJSONObject("network")
            val alerts = j.optJSONObject("alerts")
            return Summary(
                api = j.optInt("api", 0),
                time = j.optLong("time", 0),
                serverName = server.optString("name"),
                version = server.optString("version"),
                busy = j.optString("busy"),
                master = j.optJSONObject("master")?.let {
                    Master(it.optString("container"), it.longOrNull("height"), it.longOrNull("target"),
                        it.optBoolean("synced"), it.intOrNull("peers"))
                },
                nodes = j.optJSONArray("nodes").objects().map {
                    Node(
                        n = it.getInt("n"),
                        name = it.optString("name"),
                        container = it.optString("container", "none"),
                        hasKeys = it.optBoolean("has_keys"),
                        answering = it.optBoolean("answering"),
                        synced = it.optBoolean("synced"),
                        syncNote = it.optString("sync_note"),
                        height = it.longOrNull("height"),
                        target = it.longOrNull("target"),
                        peers = it.intOrNull("peers"),
                        network = it.optString("network", "UNKNOWN"),
                        downtimeBlocks = it.intOrNull("downtime_blocks"),
                        sessionRouter = it.optString("session_router", "none"),
                    )
                },
                networkOk = network?.optBoolean("ok") ?: false,
                networkError = network?.optString("error") ?: "",
                alertsNow = alerts?.optJSONArray("now").strings(),
                alertsRecent = alerts?.optJSONArray("recent").strings(),
                rewards = j.optJSONObject("rewards")?.let {
                    Rewards(it.doubleOrNull("per_block"), it.doubleOrNull("per_day"),
                        it.doubleOrNull("active_nodes"), it.doubleOrNull("per_node_day"))
                },
            )
        }
    }
}

private fun JSONObject.longOrNull(k: String): Long? = if (has(k) && !isNull(k)) optLong(k) else null
private fun JSONObject.intOrNull(k: String): Int? = if (has(k) && !isNull(k)) optInt(k) else null
private fun JSONObject.doubleOrNull(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k) else null
private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }

/** How a node is doing, for its colour and for notifications. */
enum class Health { OK, WARN, BAD, IDLE }

/** Below this much allowed downtime (in blocks, 1 minute each) a node is shown amber: 1440 blocks = 24 hours. */
const val LOW_DOWNTIME = 1440

fun Node.health(): Health = when {
    container == "none" && !hasKeys -> Health.IDLE
    container != "running" && hasKeys -> Health.BAD
    container == "none" -> Health.IDLE
    network == "DOWN" -> Health.BAD
    !synced -> Health.WARN
    network == "NOT_REGISTERED" || network == "AWAITING" -> Health.WARN
    downtimeBlocks != null && downtimeBlocks < LOW_DOWNTIME -> Health.WARN
    else -> Health.OK
}

/** One short line for a node tile. */
fun Node.shortStatus(): String = when {
    container == "none" && !hasKeys -> "Free"
    container == "none" -> "Not started"
    container != "running" -> container.replaceFirstChar { it.uppercase() }
    network == "DOWN" -> "DOWN"
    !synced && height != null && target != null && target > 0 && height < target - 2 -> "Syncing ${height * 100 / target}%"
    !synced -> "Not synced"
    network == "ACTIVE" && downtimeBlocks != null -> "%,d".format(downtimeBlocks)
    network == "NOT_REGISTERED" -> "Not registered"
    network == "AWAITING" -> "Awaiting stake"
    network == "UNKNOWN" -> "Running"
    else -> network.lowercase().replaceFirstChar { it.uppercase() }
}

fun networkText(network: String): String = when (network) {
    "ACTIVE" -> "Active"
    "DOWN" -> "Down (decommissioned)"
    "AWAITING" -> "Registered, awaiting stake"
    "NOT_REGISTERED" -> "Not registered"
    "FREE" -> "Free slot"
    else -> "Not known (no synced node to ask)"
}

/** XEQM blocks are 1 minute (1440 a day): 2880 blocks = 48 hours. */
fun blocksToTime(blocks: Int): String {
    val minutes = blocks.toLong()
    return if (minutes >= 1440) "%.1f days".format(minutes / 1440.0) else "${minutes / 60} h ${minutes % 60} min"
}

/** What is wrong on a server, one line each: the panel's own alerts plus nodes in a bad state. */
fun Summary.problems(): List<String> =
    alertsNow + nodes.filter { it.health() == Health.BAD }.map { "${it.name}: ${it.shortStatus()}" }
