package dev.axkit.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant

/**
 * 개발 탭 (devstudio v2): every coding session on the Mac(s), live turns, PRs, diffs and previews.
 * Same shapes as ax-hq's devstudio v2 (side-session notes `ax-v2-devstudio-contract.md`). Every field is optional so a
 * v1 server (or a newer one) still decodes.
 */
enum class Vendor(val label: String) {
    Claude("Claude"), Codex("Codex"), Agy("Antigravity"), Gemini("Gemini");

    companion object {
        /** `claude:opus` → Claude, `codex:gpt-…` → Codex, `agy:…` → Antigravity, `gemini…` → Gemini. */
        fun of(model: String?): Vendor {
            val m = (model ?: "").lowercase()
            return when {
                m.startsWith("codex") || m.contains("gpt") || m.startsWith("openai") -> Codex
                m.startsWith("agy") || m.contains("antigravity") -> Agy
                m.contains("gemini") -> Gemini
                else -> Claude
            }
        }

        fun parse(raw: String?): Vendor = when (raw?.lowercase()) {
            "claude" -> Claude; "codex" -> Codex; "agy" -> Agy; "gemini" -> Gemini
            else -> of(raw)
        }
    }
}

@Serializable data class DevHost(val id: String, val label: String = id, val online: Boolean = true, val lastSeenAt: String? = null)

@Serializable
data class DevModel(val id: String, val label: String = id, val vendor: String? = null, val model: String? = null, val summary: String? = null) {
    val vendorKind: Vendor get() = if (vendor != null) Vendor.parse(vendor) else Vendor.of(id)
    /** agy models lead with "agy" so the seat stays clear even when the chip is cut short. */
    val chipLabel: String get() = if (vendorKind != Vendor.Agy) label
        else "agy · " + label.replace(" (agy)", "").replace("agy ", "")
}

@Serializable
data class DevRepo(val id: String = "", val name: String = "", val path: String = "", val host: String? = null, val branch: String? = null, val dirtyCount: Int? = null, val remote: String? = null)

@Serializable data class DevPRBadge(val number: Int = 0, val state: String = "OPEN", val checks: String? = null, val url: String? = null)

@Serializable
data class DevCollab(
    val kind: String = "discuss",
    val members: List<String> = emptyList(),
    val status: String = "running",
    val round: Int? = null,
    val stage: String? = null,
    val steps: List<Step> = emptyList(),
    val prUrl: String? = null,
    val cardId: String? = null,
    val detail: String? = null,
) {
    @Serializable data class Step(val stage: String, val status: String = "pending", val detail: String? = null, val at: String? = null)

    val isRunning: Boolean get() = status == "running"

    companion object {
        fun stageLabel(s: String): String = when (s) {
            "implement" -> "구현"; "review" -> "검수"; "fix" -> "수정"; "test" -> "테스트"; "commit" -> "커밋"; "pr" -> "PR"
            "approval" -> "승인 대기"; "merged" -> "합침"; "discuss" -> "토론"; "summary" -> "결론"
            else -> s
        }
        fun kindLabel(k: String): String = when (k) { "discuss" -> "토론"; "build" -> "만들고 검수"; "ship" -> "만들고 PR까지"; else -> k }
    }
}

@Serializable
data class DevSubagent(val id: String, val title: String = "서브에이전트", val model: String? = null, val status: String? = null, val turnCount: Int? = null, val lastLine: String? = null) {
    val isRunning: Boolean get() = status == "running"
}

@Serializable
data class DevTool(
    val id: String,
    val name: String = "",
    val summary: String = "",
    val input: String? = null,
    val output: String? = null,
    val status: String = "done",
    val truncated: Boolean? = null,
    val subagentId: String? = null,
) {
    /** Which kind of tool it was, for a small icon. */
    val kind: String get() {
        val n = name.lowercase()
        return when {
            listOf("read", "view", "cat").any { n.contains(it) } -> "read"
            listOf("edit", "write", "patch", "apply").any { n.contains(it) } -> "edit"
            listOf("bash", "shell", "exec", "command").any { n.contains(it) } -> "shell"
            listOf("grep", "glob", "search", "find").any { n.contains(it) } -> "search"
            listOf("web", "fetch", "browser").any { n.contains(it) } -> "web"
            listOf("todo", "plan").any { n.contains(it) } -> "plan"
            listOf("agent", "task").any { n.contains(it) } -> "agent"
            else -> "tool"
        }
    }
}

@Serializable data class DevImageRef(val id: String, val url: String, val name: String? = null)
@Serializable data class DevFrom(val sessionId: String, val title: String = "다른 세션", val host: String? = null)
@Serializable
data class DevReview(val verdict: String = "comment", val summary: String = "", val issues: List<Issue> = emptyList()) {
    @Serializable data class Issue(val severity: String = "low", val file: String? = null, val detail: String = "")
    val verdictLabel: String get() = when (verdict) { "approved" -> "승인"; "changes_requested" -> "수정 요청"; else -> "의견" }
}
@Serializable data class DevUsage(val inputTokens: Int? = null, val outputTokens: Int? = null, val costUsd: Double? = null, val durationMs: Int? = null)

@Serializable
data class DevTurn(
    val id: String,
    val role: String = "assistant",
    val model: String? = null,
    val vendor: String? = null,
    val text: String = "",
    val at: IsoInstant? = null,
    val status: String? = null,
    val diffStat: String? = null,
    val tools: List<DevTool> = emptyList(),
    val images: List<DevImageRef> = emptyList(),
    val from: DevFrom? = null,
    val review: DevReview? = null,
    val usage: DevUsage? = null,
    val collabRole: String? = null,
    val to: List<String> = emptyList(),
    val agree: Boolean? = null,
) {
    val isRunning: Boolean get() = status == "running"
    val resolvedVendor: Vendor get() = if (vendor != null) Vendor.parse(vendor) else Vendor.of(model)
    /** Claude Code folds a long context into a summary turn; it reads as noise in full. */
    val isCompaction: Boolean get() = role == "system" && (text.startsWith("This session is being continued") || text.contains("summary of the conversation", ignoreCase = true))
}

@Serializable
data class DevSession(
    val id: String,
    val host: String = "server",
    val source: String = "studio",
    val title: String = "개발 세션",
    val repoName: String = "",
    val repoPath: String = "",
    val repoRemote: String? = null,
    val branch: String? = null,
    val model: String = "claude:opus",
    val participants: List<String> = emptyList(),
    val status: String = "idle",
    val updatedAt: IsoInstant? = null,
    val createdAt: IsoInstant? = null,
    val turnCount: Int = 0,
    val lastLine: String = "",
    val parentId: String? = null,
    val worktree: Boolean? = null,
    val pr: DevPRBadge? = null,
    val unreadMessages: Int? = null,
    val deletable: Boolean? = null,
    // detail only
    val turns: List<DevTurn>? = null,
    val firstIndex: Int? = null,
    val hasMore: Boolean? = null,
    val gitStatus: String? = null,
    val gitDiffStat: String? = null,
    val streamSeq: Int? = null,
    val subagents: List<DevSubagent> = emptyList(),
    val collab: DevCollab? = null,
) {
    val isRunning: Boolean get() = status == "running" || status == "reviewing"
    val members: List<String> get() = participants.ifEmpty { listOf(model) }
    val vendor: Vendor get() = when (source) {
        "codex" -> Vendor.Codex; "antigravity" -> Vendor.Agy; "claude-code" -> Vendor.Claude
        else -> Vendor.of(model)
    }
    val sourceLabel: String get() = sourceLabel(source)
    /** Groups the same repository on both Macs. */
    val repoKey: String get() = repoRemote ?: repoName.ifEmpty { "기타" }
    val sortTime: Instant get() = updatedAt ?: Instant.EPOCH

    /** The last line as a person would say it: raw JSON becomes its summary, Markdown marks go away. */
    val displayLine: String get() = DevText.preview(lastLine, turnCount)

    companion object {
        fun sourceLabel(source: String): String = when (source) {
            "claude-code" -> "Claude Code"; "codex" -> "Codex"; "antigravity" -> "Antigravity"
            else -> "AX 스튜디오"
        }
    }
}

object DevText {
    fun preview(raw: String, turnCount: Int = 0): String {
        val t = raw.trim()
        if (t.isEmpty()) return "대화 ${turnCount}개"
        if (t.startsWith("{") || t.startsWith("[")) {
            val v = runCatching { ProtocolJson.parseToJsonElement(t) }.getOrNull()
            if (v != null) for (k in listOf("summary", "message", "text", "title", "result")) firstString(v, k)?.let { return it }
            return "구조화된 결과를 돌려줬어요"
        }
        return t.replace("**", "").replace("`", "").replace(Regex("^#+\\s*"), "")
    }

    private fun firstString(v: JsonElement, key: String): String? = when (v) {
        is JsonObject -> (v[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotEmpty() }
            ?: v.values.firstNotNullOfOrNull { firstString(it, key) }
        is JsonArray -> v.firstNotNullOfOrNull { firstString(it, key) }
        else -> null
    }
}

@Serializable
data class DevStudioList(
    val hosts: List<DevHost> = emptyList(),
    val models: List<DevModel> = emptyList(),
    val repos: List<DevRepo> = emptyList(),
    val sessions: List<DevSession> = emptyList(),
    val nextCursor: String? = null,
    val total: Int? = null,
    val counts: Map<String, Int> = emptyMap(),
)

@Serializable data class DevSessionDetail(val session: DevSession? = null, val models: List<DevModel> = emptyList())
@Serializable data class DevToolDetail(val tool: DevTool? = null)

@Serializable
data class DevDiff(val stat: String? = null, val files: List<File> = emptyList(), val patch: String? = null, val truncated: Boolean? = null) {
    @Serializable data class File(val path: String, val status: String? = null, val additions: Int? = null, val deletions: Int? = null)

    /** The patch cut into one piece per file (`diff --git a/x b/x` headers). */
    fun patchFor(path: String): String? {
        val p = patch ?: return null
        val parts = p.split(Regex("(?m)^(?=diff --git )"))
        return parts.firstOrNull { it.startsWith("diff --git") && (it.lineSequence().first().endsWith(" b/$path") || it.lineSequence().first().contains(" a/$path ")) }
    }
}

@Serializable
data class DevPR(
    val number: Int,
    val title: String = "",
    val state: String = "OPEN",
    val isDraft: Boolean? = null,
    val url: String = "",
    val headRefName: String? = null,
    val baseRefName: String? = null,
    val author: String? = null,
    val reviewDecision: String? = null,
    val mergeable: String? = null,
    val updatedAt: String? = null,
    val additions: Int? = null,
    val deletions: Int? = null,
    val checks: Checks? = null,
) {
    @Serializable
    data class Checks(val state: String = "none", val passed: Int? = null, val failed: Int? = null, val pending: Int? = null, val items: List<Item> = emptyList()) {
        @Serializable data class Item(val name: String, val state: String = "pending", val url: String? = null)
    }

    val stateLabel: String get() = when {
        isDraft == true && state == "OPEN" -> "초안"
        state == "OPEN" -> "열림"; state == "MERGED" -> "합쳐짐"; state == "CLOSED" -> "닫힘"
        else -> state
    }
}

@Serializable data class DevPRList(val prs: List<DevPR> = emptyList())

@Serializable
data class DevPreview(val simulators: List<Simulator> = emptyList(), val web: List<Web> = emptyList()) {
    @Serializable data class Simulator(val host: String = "server", val udid: String, val name: String = "시뮬레이터", val runtime: String? = null, val state: String? = null)
    @Serializable data class Web(val host: String = "server", val port: Int, val url: String? = null, val title: String? = null)
}

@Serializable data class DevAttachResult(val id: String, val url: String = "")

/** Events on `GET dev/stream` (list) and `GET dev/stream?session=` (one session). */
sealed interface DevStreamEvent {
    data class Status(val sessionId: String, val status: String) : DevStreamEvent
    data class Turn(val sessionId: String?, val turn: DevTurn) : DevStreamEvent
    data class Delta(val sessionId: String?, val turnId: String, val text: String) : DevStreamEvent
    data class Tool(val sessionId: String?, val turnId: String, val tool: DevTool) : DevStreamEvent
    data class Session(val session: DevSession) : DevStreamEvent
    data class Collab(val sessionId: String, val collab: DevCollab) : DevStreamEvent

    companion object {
        @Serializable private data class S(val sessionId: String = "", val status: String = "idle")
        @Serializable private data class T(val sessionId: String? = null, val turn: DevTurn)
        @Serializable private data class D(val sessionId: String? = null, val turnId: String, val text: String = "")
        @Serializable private data class To(val sessionId: String? = null, val turnId: String, val tool: DevTool)
        @Serializable private data class Se(val session: DevSession)
        @Serializable private data class C(val sessionId: String = "", val collab: DevCollab)

        fun parse(m: SSEMessage): DevStreamEvent? = runCatching {
            val j = ProtocolJson
            when (m.event) {
                "status" -> j.decodeFromString<S>(m.data).let { Status(it.sessionId, it.status) }
                "turn" -> j.decodeFromString<T>(m.data).let { Turn(it.sessionId, it.turn) }
                "delta" -> j.decodeFromString<D>(m.data).let { Delta(it.sessionId, it.turnId, it.text) }
                "tool" -> j.decodeFromString<To>(m.data).let { Tool(it.sessionId, it.turnId, it.tool) }
                "session" -> j.decodeFromString<Se>(m.data).let { Session(it.session) }
                "collab" -> j.decodeFromString<C>(m.data).let { Collab(it.sessionId, it.collab) }
                else -> null
            }
        }.getOrNull()
    }
}

/** `@claude`, `@codex`, `@agy`, `@gemini` or `@<model id>` in a prompt → the models it calls. */
object DevMentions {
    fun targets(prompt: String, models: List<DevModel>, participants: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        val words = prompt.split(Regex("\\s+")).filter { it.startsWith("@") }.map { it.drop(1).trimEnd(',', '.', '!', '?').lowercase() }
        for (w in words) {
            models.firstOrNull { it.id.lowercase() == w }?.let { out.add(it.id); continue }
            val vendor = when (w) {
                "claude", "opus", "sonnet" -> Vendor.Claude
                "codex", "gpt", "openai" -> Vendor.Codex
                "agy", "antigravity", "gemini" -> Vendor.Agy
                else -> null
            } ?: continue
            val pick = participants.firstOrNull { Vendor.of(it) == vendor } ?: models.firstOrNull { it.vendorKind == vendor }?.id
            if (pick != null) out.add(pick)
        }
        return out.toList()
    }
}

/** Applies stream events to an open session (pure, so it is unit-tested). */
object DevApply {
    fun apply(detail: DevSession, ev: DevStreamEvent): DevSession = when (ev) {
        is DevStreamEvent.Status -> detail.copy(status = ev.status)
        is DevStreamEvent.Turn -> {
            val turns = detail.turns.orEmpty().toMutableList()
            val i = turns.indexOfFirst { it.id == ev.turn.id }
            if (i >= 0) turns[i] = ev.turn else {
                // The server's copy of the owner's line replaces the one the app showed at once.
                val local = if (ev.turn.role == "user") turns.indexOfLast { it.id.startsWith("local-") && it.text.trim() == ev.turn.text.trim() } else -1
                if (local >= 0) turns[local] = ev.turn else turns.add(ev.turn)
            }
            detail.copy(turns = turns, lastLine = ev.turn.text.take(100).ifEmpty { detail.lastLine }, updatedAt = ev.turn.at ?: detail.updatedAt)
        }
        is DevStreamEvent.Delta -> detail.copy(turns = detail.turns?.map { if (it.id == ev.turnId) it.copy(text = it.text + ev.text) else it })
        is DevStreamEvent.Tool -> detail.copy(turns = detail.turns?.map { t ->
            if (t.id != ev.turnId) t else {
                val tools = t.tools.toMutableList()
                val j = tools.indexOfFirst { it.id == ev.tool.id }
                if (j >= 0) tools[j] = ev.tool else tools.add(ev.tool)
                t.copy(tools = tools)
            }
        })
        is DevStreamEvent.Session -> ev.session.copy(turns = detail.turns, firstIndex = detail.firstIndex, hasMore = detail.hasMore, streamSeq = detail.streamSeq,
            subagents = ev.session.subagents.ifEmpty { detail.subagents })
        is DevStreamEvent.Collab -> detail.copy(collab = ev.collab)
    }

    /** List rows: a summary from the list stream keeps its place; a new one goes on top. */
    fun upsert(list: List<DevSession>, s: DevSession): List<DevSession> {
        val i = list.indexOfFirst { it.id == s.id }
        return if (i >= 0) list.toMutableList().also { it[i] = s.copy(turns = null) } else listOf(s.copy(turns = null)) + list
    }
}

/**
 * How the owner arranges the 개발 list (server view `devorg`, one copy on the Mac so every device shows the same):
 * own folders, renamed folders, sessions moved into a folder, pinned and archived sessions.
 */
@Serializable
data class DevOrg(
    val folders: List<Folder> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val assign: Map<String, String> = emptyMap(),
    val pinned: List<String> = emptyList(),
    val archived: List<String> = emptyList(),
    val order: List<String> = emptyList(),
) {
    @Serializable data class Folder(val id: String, val name: String = "새 폴더")

    fun folderKey(s: DevSession): String {
        val k = assign[s.id]
        if (k != null && (!k.startsWith("f_") || folders.any { it.id == k })) return k
        return s.repoKey
    }
    fun isCustom(key: String) = folders.any { it.id == key }
    fun name(key: String, fallback: String): String = names[key]?.takeIf { it.isNotEmpty() } ?: folders.firstOrNull { it.id == key }?.name ?: fallback
    fun isPinned(id: String) = id in pinned
    fun isArchived(id: String) = id in archived
}

@Serializable data class DevOrgResult(val org: DevOrg = DevOrg(), val folderId: String? = null)

/** What the Mac's 개발 offers. ax-kit lists each piece in `features`; a server that only lists the view (ax-hq) has them all. */
data class DevFeatures(val stream: Boolean, val collab: Boolean, val ship: Boolean, val org: Boolean, val prs: Boolean, val attach: Boolean, val preview: Boolean, val subagents: Boolean) {
    companion object {
        fun of(c: Capabilities): DevFeatures? {
            val flagged = c.has("devstudio")
            if (!flagged && !c.hasView("devstudio")) return null
            if (!flagged) return DevFeatures(stream = true, collab = true, ship = true, org = c.hasView("devorg"), prs = c.hasView("devprs"), attach = true, preview = true, subagents = true)
            return DevFeatures(
                stream = c.has("dev-stream"), collab = c.has("dev-collab"), ship = c.has("dev-ship"), org = c.has("devorg"),
                prs = c.has("devprs"), attach = c.has("dev-attach"), preview = c.has("dev-preview"),
                // ax-kit reads no `?subagent=`: the list is shown only where the Mac says it can open one.
                subagents = c.has("dev-subagents"),
            )
        }
    }
}

/** One repository's sessions: roots newest first, each followed by its forked children (a tree, one level deep shown). */
data class DevRepoGroup(val key: String, val name: String, val rows: List<Pair<DevSession, Int>>)

object DevGrouping {
    /**
     * The list as the owner arranged it: groups by folder (own folders and renamed ones from [org]), pinned and archived
     * sessions left out (they get their own sections).
     */
    fun groups(sessions: List<DevSession>, org: DevOrg): List<DevRepoGroup> {
        val shown = sessions.filter { !org.isPinned(it.id) && !org.isArchived(it.id) }
        val ids = shown.map { it.id }.toSet()
        val children = shown.filter { it.parentId != null && it.parentId in ids }.groupBy { it.parentId!! }
        val roots = shown.filter { it.parentId == null || it.parentId !in ids }
        return roots.groupBy { org.folderKey(it) }.map { (key, rs) ->
            val rows = mutableListOf<Pair<DevSession, Int>>()
            fun add(s: DevSession, depth: Int) {
                rows.add(s to depth)
                if (depth < 4) children[s.id].orEmpty().sortedByDescending { it.sortTime }.forEach { add(it, depth + 1) }
            }
            rs.sortedByDescending { it.sortTime }.forEach { add(it, 0) }
            val fallback = if (org.isCustom(key)) "새 폴더" else rs.first().repoName.ifEmpty { "기타" }
            DevRepoGroup(key, org.name(key, fallback), rows)
        }.sortedWith(compareBy<DevRepoGroup> { g -> org.order.indexOf(g.key).let { if (it < 0) Int.MAX_VALUE else it } }
            .thenByDescending { g -> g.rows.maxOf { it.first.sortTime } })
    }

    fun groups(sessions: List<DevSession>): List<DevRepoGroup> = groups(sessions, DevOrg())
}
