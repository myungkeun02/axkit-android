package dev.axkit.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.axkit.core.ApiClient
import dev.axkit.core.ApiError
import dev.axkit.core.DevApply
import dev.axkit.core.DevDiff
import dev.axkit.core.DevHost
import dev.axkit.core.DevModel
import dev.axkit.core.DevOrg
import dev.axkit.core.DevOrgResult
import dev.axkit.core.DevPR
import dev.axkit.core.DevPRList
import dev.axkit.core.DevPreview
import dev.axkit.core.DevRepo
import dev.axkit.core.DevSession
import dev.axkit.core.DevSessionDetail
import dev.axkit.core.DevStreamEvent
import dev.axkit.core.DevStudioList
import dev.axkit.core.DevTool
import dev.axkit.core.DevToolDetail
import dev.axkit.core.DevTurn
import dev.axkit.core.ProtocolJson
import dev.axkit.core.SSEParser
import dev.axkit.core.await
import dev.axkit.core.friendly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 개발 탭: the sessions on the Mac(s), the open sessions' live turns, PRs, diffs and previews (ax-v2 DevStore).
 * Streams: the list stream only while the tab is on screen, one session stream while a session is open — the server
 * allows three streams per device and the chat already holds one.
 */
class DevStore(private val scope: CoroutineScope, private val client: () -> ApiClient?) {
    var hosts by mutableStateOf<List<DevHost>>(emptyList()); private set
    var models by mutableStateOf<List<DevModel>>(emptyList()); private set
    var repos by mutableStateOf<List<DevRepo>>(emptyList()); private set
    var sessions by mutableStateOf<List<DevSession>>(emptyList()); private set
    var nextCursor by mutableStateOf<String?>(null); private set
    var total by mutableStateOf(0); private set
    var counts by mutableStateOf<Map<String, Int>>(emptyMap()); private set
    var loading by mutableStateOf(false); private set
    var loadedOnce by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)

    var query by mutableStateOf("")
    var sourceFilter by mutableStateOf<String?>(null)

    val details = mutableStateMapOf<String, DevSession>()
    val prs = mutableStateMapOf<String, List<DevPR>>()
    val diffs = mutableStateMapOf<String, DevDiff>()
    var preview by mutableStateOf<DevPreview?>(null); private set
    /** How the owner arranged the list (folders, pinned, archived); empty until `devorg` answers. */
    var org by mutableStateOf(DevOrg()); private set

    val running: List<DevSession> get() = sessions.filter { it.isRunning }
    fun model(id: String): DevModel? = models.firstOrNull { it.id == id }
    fun modelLabel(id: String): String = model(id)?.chipLabel ?: id.substringAfter(':')
    fun host(id: String): DevHost? = hosts.firstOrNull { it.id == id }
    fun hostLabel(id: String): String = host(id)?.label ?: if (id == "server") "서버 맥" else id
    fun isOffline(hostId: String): Boolean = host(hostId)?.online == false
    fun session(id: String): DevSession? = details[id] ?: sessions.firstOrNull { it.id == id }
    fun children(id: String): List<DevSession> = sessions.filter { it.parentId == id }.sortedByDescending { it.sortTime }

    private val streamHttp by lazy { (client()?.http ?: ApiClient.defaultHttp).newBuilder().readTimeout(60, TimeUnit.SECONDS).build() }

    // MARK: list

    private fun listQuery(cursor: String?): Map<String, String> = buildMap {
        put("limit", "60")
        cursor?.let { put("cursor", it) }
        if (query.isNotBlank()) put("q", query.trim())
        sourceFilter?.let { put("source", it) }
    }

    suspend fun reload() {
        val c = client() ?: return
        loading = true
        try {
            apply(c.view(DevStudioList.serializer(), "devstudio", listQuery(null)), append = false)
            error = null
            loadedOnce = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            error = e.friendly
        } finally { loading = false }
    }

    suspend fun loadMore() {
        val c = client() ?: return
        val cursor = nextCursor ?: return
        if (loading) return
        loading = true
        try { apply(c.view(DevStudioList.serializer(), "devstudio", listQuery(cursor)), append = true) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        loading = false
    }

    private fun apply(list: DevStudioList, append: Boolean) {
        if (list.hosts.isNotEmpty()) hosts = list.hosts
        if (list.models.isNotEmpty()) models = list.models
        if (list.repos.isNotEmpty() || !append) repos = list.repos
        sessions = if (append) { val known = sessions.map { it.id }.toSet(); sessions + list.sessions.filter { it.id !in known } } else list.sessions
        nextCursor = list.nextCursor
        total = list.total ?: sessions.size
        if (!append && list.counts.isNotEmpty()) counts = list.counts
    }

    private var listJob: Job? = null

    /** While the 개발 tab is on screen: summaries as they change (status, last line, PR). */
    fun followList(on: Boolean) {
        if (!on) { listJob?.cancel(); listJob = null; return }
        if (listJob?.isActive == true) return
        listJob = scope.launch {
            while (isActive) {
                val c = client() ?: return@launch
                val notFound = runStream(c, null, null) { ev -> onListEvent(ev) }
                // A server without the stream: read the list again, often while something runs.
                if (notFound) { delay(if (running.isEmpty()) 30_000 else 4_000); runCatching { apply(c.view(DevStudioList.serializer(), "devstudio", listQuery(null)), false) } }
                else delay(3_000)
            }
        }
    }

    private fun onListEvent(ev: DevStreamEvent) {
        when (ev) {
            is DevStreamEvent.Session -> {
                sessions = DevApply.upsert(sessions, ev.session)
                details[ev.session.id]?.let { details[ev.session.id] = DevApply.apply(it, ev) }
            }
            is DevStreamEvent.Status -> {
                sessions = sessions.map { if (it.id == ev.sessionId) it.copy(status = ev.status) else it }
                details[ev.sessionId]?.let { details[ev.sessionId] = it.copy(status = ev.status) }
            }
            is DevStreamEvent.Collab -> {
                sessions = sessions.map { if (it.id == ev.sessionId) it.copy(collab = ev.collab) else it }
                details[ev.sessionId]?.let { details[ev.sessionId] = it.copy(collab = ev.collab) }
            }
            else -> {}
        }
    }

    // MARK: one session

    private val sessionJobs = mutableMapOf<String, Job>()

    suspend fun open(id: String) {
        val c = client() ?: return
        try {
            val d = c.view(DevSessionDetail.serializer(), "devstudio", mapOf("session" to id, "limit" to "40"))
            d.session?.let { details[id] = it; sessions = sessions.map { s -> if (s.id == id) s.copy(unreadMessages = 0, status = it.status) else s } }
            if (d.models.isNotEmpty()) models = d.models
            error = null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.friendly }
        follow(id)
    }

    fun close(id: String) { sessionJobs.remove(id)?.cancel() }

    suspend fun loadEarlier(id: String) {
        val c = client() ?: return
        val cur = details[id] ?: return
        val first = cur.firstIndex ?: return
        if (cur.hasMore != true) return
        val d = runCatching { c.view(DevSessionDetail.serializer(), "devstudio", mapOf("session" to id, "before" to "$first", "limit" to "40")) }.getOrNull()?.session ?: return
        val now = details[id] ?: return
        details[id] = now.copy(turns = d.turns.orEmpty() + now.turns.orEmpty(), firstIndex = d.firstIndex, hasMore = d.hasMore)
    }

    suspend fun subagent(session: String, sub: String): DevSession? = client()?.let { c ->
        runCatching { c.view(DevSessionDetail.serializer(), "devstudio", mapOf("session" to session, "subagent" to sub, "limit" to "200")).session }.getOrNull()
    }

    suspend fun fullTool(session: String, toolId: String): DevTool? = client()?.let { c ->
        runCatching { c.view(DevToolDetail.serializer(), "devstudio", mapOf("session" to session, "tool" to toolId)).tool }.getOrNull()
    }

    private fun follow(id: String) {
        if (sessionJobs[id]?.isActive == true) return
        sessionJobs[id] = scope.launch {
            var lastId: String? = details[id]?.streamSeq?.toString()
            while (isActive) {
                val c = client() ?: return@launch
                val notFound = runStream(c, id, lastId, onId = { lastId = it }) { ev ->
                    details[id]?.let { details[id] = DevApply.apply(it, ev) }
                    if (ev is DevStreamEvent.Status) sessions = sessions.map { if (it.id == id) it.copy(status = ev.status) else it }
                    if (ev is DevStreamEvent.Turn) sessions = sessions.map { if (it.id == id) it.copy(lastLine = ev.turn.text.take(100), updatedAt = ev.turn.at ?: it.updatedAt) else it }
                }
                if (notFound) {
                    // v1: read the detail again while it runs.
                    delay(if (details[id]?.isRunning == true) 1_500 else 8_000)
                    runCatching { c.view(DevSessionDetail.serializer(), "devstudio", mapOf("session" to id)).session }.getOrNull()?.let { details[id] = it }
                } else delay(2_000)
            }
        }
    }

    /** Reads one SSE connection to its end. True when the server has no such stream (404). */
    private suspend fun runStream(c: ApiClient, session: String?, lastId: String?, onId: (String) -> Unit = {}, onEvent: (DevStreamEvent) -> Unit): Boolean {
        val call = streamHttp.newCall(c.devStreamRequest(session, lastId))
        try {
            val response = withContext(Dispatchers.IO) { call.await() }
            response.use { r ->
                if (r.code == 404) return true
                if (r.code != 200) return false
                val source = r.body!!.source()
                val parser = SSEParser()
                while (currentCoroutineActive()) {
                    val line = withContext(Dispatchers.IO) { source.readUtf8Line() } ?: break
                    val m = parser.feed(line) ?: continue
                    m.id?.let(onId)
                    DevStreamEvent.parse(m)?.let { withContext(Dispatchers.Main.immediate) { onEvent(it) } }
                }
            }
        } catch (e: CancellationException) { call.cancel(); throw e } catch (_: Exception) {}
        return false
    }

    private suspend fun currentCoroutineActive(): Boolean = kotlin.coroutines.coroutineContext[Job]?.isActive != false

    // MARK: actions

    private suspend fun act(action: String, body: JsonObject): JsonObject? {
        val c = client() ?: return null
        return try { c.devAction(action, body).also { error = null } } catch (e: CancellationException) { throw e } catch (e: Exception) {
            error = (e as? ApiError)?.shown ?: e.friendly
            null
        }
    }

    private fun strings(list: List<String>) = JsonArray(list.map { JsonPrimitive(it) })

    suspend fun create(host: String, repoPath: String, prompt: String, models: List<String>, images: List<String>, worktree: Boolean): String? {
        val r = act("create", buildJsonObject {
            put("host", JsonPrimitive(host)); put("repoPath", JsonPrimitive(repoPath)); put("prompt", JsonPrimitive(prompt))
            put("models", strings(models)); put("model", JsonPrimitive(models.firstOrNull() ?: "claude:opus")); put("worktree", JsonPrimitive(worktree))
            if (images.isNotEmpty()) put("images", strings(images))
        }) ?: return null
        reloadQuietly()
        return r.str("sessionId") ?: (r["session"] as? JsonObject)?.str("id")
    }

    /** `collab`: "discuss" | "build" | "ship" runs the server's multi-AI harness with [targets] as members (order matters). */
    suspend fun send(id: String, prompt: String, targets: List<String>, mode: String, images: List<String>, collab: String? = null): Boolean {
        val local = DevTurn(id = "local-${java.util.UUID.randomUUID()}", role = "user", text = prompt, at = Instant.now(), status = "done")
        details[id]?.let { details[id] = it.copy(turns = it.turns.orEmpty() + local, status = "running") }
        val r = act("send", buildJsonObject {
            put("sessionId", JsonPrimitive(id)); put("prompt", JsonPrimitive(prompt)); put("mode", JsonPrimitive(mode))
            if (targets.isNotEmpty()) { put("targets", strings(targets)); put("model", JsonPrimitive(targets[0])) }
            if (images.isNotEmpty()) put("images", strings(images))
            if (collab != null && targets.size >= 2) put("collab", buildJsonObject { put("kind", JsonPrimitive(collab)); put("members", strings(targets)) })
        })
        if (r == null) {
            details[id]?.let { d -> details[id] = d.copy(turns = d.turns.orEmpty().filter { it.id != local.id }, status = "idle") }
            return false
        }
        (r["session"] as? JsonObject)?.let { s -> runCatching { ProtocolJson.decodeFromJsonElement(DevSession.serializer(), s) }.getOrNull() }?.let { s ->
            // A summary without turns must not wipe what is on screen.
            details[id] = if (s.turns == null) (details[id]?.copy(status = s.status, participants = s.participants, collab = s.collab ?: details[id]?.collab) ?: s) else s
        }
        follow(id)
        return true
    }

    suspend fun stop(id: String) { act("stop", buildJsonObject { put("sessionId", JsonPrimitive(id)) }); details[id]?.let { details[id] = it.copy(status = "idle") } }
    suspend fun rename(id: String, title: String) {
        if (act("rename", buildJsonObject { put("sessionId", JsonPrimitive(id)); put("title", JsonPrimitive(title)) }) != null) {
            details[id]?.let { details[id] = it.copy(title = title) }
            sessions = sessions.map { if (it.id == id) it.copy(title = title) else it }
        }
    }
    suspend fun delete(id: String): Boolean {
        if (act("delete", buildJsonObject { put("sessionId", JsonPrimitive(id)) }) == null) return false
        sessions = sessions.filter { it.id != id }; details.remove(id); close(id)
        return true
    }
    suspend fun invite(id: String, model: String) {
        if (act("invite", buildJsonObject { put("sessionId", JsonPrimitive(id)); put("model", JsonPrimitive(model)) }) != null)
            details[id]?.let { if (model !in it.members) details[id] = it.copy(participants = it.members + model) }
    }
    suspend fun uninvite(id: String, model: String) {
        if (act("uninvite", buildJsonObject { put("sessionId", JsonPrimitive(id)); put("model", JsonPrimitive(model)) }) != null)
            details[id]?.let { details[id] = it.copy(participants = it.members - model) }
    }
    suspend fun review(id: String, reviewer: String, focus: String) {
        act("review", buildJsonObject { put("sessionId", JsonPrimitive(id)); put("reviewerModel", JsonPrimitive(reviewer)); put("focus", JsonPrimitive(focus)) })
        follow(id)
    }
    suspend fun applyReview(id: String, turnId: String) {
        act("applyReview", buildJsonObject { put("sessionId", JsonPrimitive(id)); put("reviewTurnId", JsonPrimitive(turnId)) })
        follow(id)
    }
    suspend fun message(to: String, from: String?, text: String, run: Boolean): Boolean =
        act("message", buildJsonObject {
            put("toSessionId", JsonPrimitive(to)); put("text", JsonPrimitive(text)); put("run", JsonPrimitive(run))
            from?.let { put("fromSessionId", JsonPrimitive(it)) }
        }) != null
    suspend fun fork(parent: String, prompt: String, model: String, worktree: Boolean, title: String?): String? {
        val r = act("fork", buildJsonObject {
            put("parentId", JsonPrimitive(parent)); put("prompt", JsonPrimitive(prompt)); put("model", JsonPrimitive(model)); put("worktree", JsonPrimitive(worktree))
            if (!title.isNullOrBlank()) put("title", JsonPrimitive(title))
        }) ?: return null
        reloadQuietly()
        return r.str("sessionId") ?: (r["session"] as? JsonObject)?.str("id")
    }

    suspend fun attach(bytes: ByteArray, name: String, contentType: String): String? {
        val c = client() ?: return null
        return try { c.devAttach(bytes, name, contentType).id } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.friendly; null }
    }

    suspend fun loadPRs(id: String) {
        val c = client() ?: return
        runCatching { c.view(DevPRList.serializer(), "devprs", mapOf("session" to id)) }.getOrNull()?.let { prs[id] = it.prs }
    }

    suspend fun loadDiff(id: String) {
        val c = client() ?: return
        runCatching { c.view(DevDiff.serializer(), "devstudio", mapOf("diff" to id)) }.getOrNull()?.let { diffs[id] = it }
    }

    suspend fun loadPreview() {
        val c = client() ?: return
        preview = runCatching { c.get(DevPreview.serializer(), "dev/preview") }.getOrNull() ?: preview
    }

    suspend fun simulatorFrame(sim: DevPreview.Simulator): ByteArray? = client()?.let { c -> runCatching { c.file("dev/preview/sim/${sim.host}/${sim.udid}.jpg") }.getOrNull() }
    suspend fun openOnSimulator(sim: DevPreview.Simulator, url: String) {
        client()?.let { c -> runCatching { c.postRaw("dev/preview/sim/${sim.host}/${sim.udid}/open", buildJsonObject { put("url", JsonPrimitive(url)) }) } }
    }
    fun webUrl(web: DevPreview.Web): String? = client()?.url("dev/web/${web.host}/${web.port}/")

    // MARK: folders, pinned, archived (§39.6 devorg)

    suspend fun loadOrg() {
        val c = client() ?: return
        runCatching { c.view(DevOrgResult.serializer(), "devorg") }.getOrNull()?.let { org = it.org }
    }

    /** One `views/devorg/set` op; the answer carries the whole new arrangement. Returns the new folder's id for createFolder. */
    private suspend fun organize(op: String, fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String? {
        val c = client() ?: return null
        return try {
            val body = c.postRaw("views/devorg/set", buildJsonObject { put("op", JsonPrimitive(op)); fill() })
            val obj = ProtocolJson.parseToJsonElement(body) as JsonObject
            val data = (obj["data"] as? JsonObject)?.takeIf { "org" in it } ?: obj
            val result = ProtocolJson.decodeFromJsonElement(DevOrgResult.serializer(), data)
            org = result.org
            error = null
            result.folderId
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            error = (e as? ApiError)?.shown ?: e.friendly
            null
        }
    }

    suspend fun pin(id: String, on: Boolean) { organize("pin") { put("sessionId", JsonPrimitive(id)); put("on", JsonPrimitive(on)) } }
    suspend fun archive(id: String, on: Boolean) { organize("archive") { put("sessionId", JsonPrimitive(id)); put("on", JsonPrimitive(on)) } }
    /** [folder] null puts it back in its repository's folder. */
    suspend fun move(id: String, folder: String?) { organize("move") { put("sessionIds", strings(listOf(id))); folder?.let { put("folder", JsonPrimitive(it)) } } }
    suspend fun createFolder(name: String, sessionIds: List<String> = emptyList()): String? =
        organize("createFolder") { put("name", JsonPrimitive(name)); if (sessionIds.isNotEmpty()) put("sessionIds", strings(sessionIds)) }
    suspend fun renameFolder(key: String, name: String) { organize("renameFolder") { put("key", JsonPrimitive(key)); put("name", JsonPrimitive(name)) } }
    suspend fun deleteFolder(key: String) { organize("deleteFolder") { put("key", JsonPrimitive(key)) } }

    private suspend fun reloadQuietly() {
        val c = client() ?: return
        runCatching { c.view(DevStudioList.serializer(), "devstudio", listQuery(null)) }.getOrNull()?.let { apply(it, false) }
    }

    /** Forget everything (unpaired, another Mac). */
    fun reset() {
        followList(false); sessionJobs.values.forEach { it.cancel() }; sessionJobs.clear()
        hosts = emptyList(); models = emptyList(); repos = emptyList(); sessions = emptyList(); details.clear(); prs.clear(); diffs.clear()
        preview = null; org = DevOrg(); loadedOnce = false; nextCursor = null; counts = emptyMap()
    }
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
