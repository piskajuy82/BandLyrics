package com.bandlyrics.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.service.OnServiceConnectionListener
import org.json.JSONObject

class BandLink(private val context: Context, private val status: (String) -> Unit, private val command: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val nodes by lazy { Wearable.getNodeApi(context) }
    private val auth by lazy { Wearable.getAuthApi(context) }
    private val messages by lazy { Wearable.getMessageApi(context) }
    private val service by lazy { Wearable.getServiceApi(context) }
    private var running = false
    private var generation = 0
    private var node: String? = null
    private var prompt = true
    private val retry = Runnable { connect() }
    private val receiver = OnMessageReceivedListener { from, bytes ->
        main.post {
            if (running && from == node && bytes.size < 512) {
                val json = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)) }.getOrNull()
                if (json?.optInt("v") == 2 && json.optString("t") == "cmd") command(json.optString("a"))
            }
        }
    }
    private val listener = object : OnServiceConnectionListener {
        override fun onServiceConnected() { main.post { if (running) connect() } }
        override fun onServiceDisconnected() { main.post { if (running) failed("Mi Fitness отключён") } }
    }
    fun start() {
        running = true
        runCatching { service.registerServiceConnectionListener(listener) }
        connect()
    }
    private fun detach() {
        node?.let { runCatching { messages.removeListener(it) } }
        node = null
    }
    private fun failed(text: String) {
        generation++
        detach()
        status(text)
        main.removeCallbacks(retry)
        if (running) main.postDelayed(retry, 15000)
    }
    private fun current(token: Int, block: () -> Unit) {
        main.post { if (running && token == generation) runCatching(block).onFailure { failed(it.localizedMessage ?: "Ошибка SDK") } }
    }
    private fun connect() {
        if (!running) return
        main.removeCallbacks(retry)
        detach()
        val token = ++generation
        val error: (Throwable) -> Unit = { current(token) { failed(it.localizedMessage ?: "Ошибка Interconnect") } }
        runCatching {
            nodes.connectedNodes.addOnFailureListener { error(it) }.addOnSuccessListener { list -> current(token) {
                val target = list.firstOrNull()
                if (target == null) failed("Браслет не подключён") else {
                    val id = target.id
                    fun attach() {
                        nodes.isWearAppInstalled(id).addOnFailureListener { error(it) }.addOnSuccessListener { installed -> current(token) {
                            if (!installed) failed("Установите BandLyrics на браслет") else {
                                node = id
                                messages.addListener(id, receiver).addOnFailureListener { error(it) }.addOnSuccessListener { current(token) {
                                    status("Подключён · " + target.name)
                                    command("sync")
                                } }
                            }
                        } }
                    }
                    auth.checkPermission(id, Permission.DEVICE_MANAGER).addOnFailureListener { error(it) }.addOnSuccessListener { granted -> current(token) {
                        if (granted) attach() else if (prompt) {
                            prompt = false
                            auth.requestPermission(id, Permission.DEVICE_MANAGER).addOnFailureListener { error(it) }
                                .addOnSuccessListener { current(token) { connect() } }
                        } else failed("Разрешите связь в Mi Fitness")
                    } }
                }
            } }
        }.onFailure(error)
    }
    fun send(frame: JSONObject) {
        val id = node ?: return
        val token = generation
        runCatching {
            messages.sendMessage(id, frame.toString().toByteArray()).addOnFailureListener { current(token) { failed("Ошибка передачи") } }
        }.onFailure { failed("Ошибка передачи") }
    }
    fun stop() {
        running = false
        generation++
        main.removeCallbacksAndMessages(null)
        detach()
        runCatching { service.unregisterServiceConnectionListener(listener) }
    }
}

