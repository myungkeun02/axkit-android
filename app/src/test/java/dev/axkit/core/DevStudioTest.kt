package dev.axkit.core

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 개발 탭 (devstudio v2): decoding the ax-hq shapes, live stream events, mentions, grouping, app version headers. */
class DevStudioTest {
    private lateinit var server: MockWebServer
    private val base get() = server.url("/").toString().trimEnd('/')

    @Before fun up() { server = MockWebServer().also { it.start() } }
    @After fun down() { server.shutdown(); ApiClient.appVersion = null }

    private fun client() = ApiClient(ServerCredentials(base, "tok", "d_1", "안드로이드"))
    private fun json(body: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    private val listJson = """
        {"ok":true,"view":"devstudio","version":2,"data":{
          "hosts":[{"id":"server","label":"서버 맥","online":true},{"id":"devmac","label":"개발 맥","online":false}],
          "models":[{"id":"claude:opus","label":"Claude Opus 5.5","vendor":"claude"},{"id":"codex:gpt-6-astra","label":"Codex gpt-6-astra","vendor":"codex"},
                    {"id":"agy:gemini-4-neon-high","label":"Gemini 4 Neon High (agy)","vendor":"agy"}],
          "repos":[{"id":"ax-kit","name":"ax-kit","path":"/Users/t/dev/ax-kit","host":"server","branch":"main","dirtyCount":2}],
          "sessions":[
            {"id":"studio:p1","host":"server","source":"studio","title":"부모","repoName":"ax-kit","repoPath":"/r","model":"claude:opus","participants":["claude:opus","codex:gpt-6-astra"],
             "status":"running","updatedAt":"2026-12-02T10:00:00Z","turnCount":4,"lastLine":"{\"summary\":\"테스트 통과\"}","pr":{"number":12,"state":"OPEN","checks":"failure","url":"u"},"futureField":1},
            {"id":"studio:c1","host":"server","source":"studio","title":"자식","repoName":"ax-kit","repoPath":"/r","model":"codex:gpt-6-astra","participants":["codex:gpt-6-astra"],
             "status":"idle","updatedAt":"2026-12-02T11:00:00Z","turnCount":1,"lastLine":"**끝**","parentId":"studio:p1","worktree":true},
            {"id":"cc:1","source":"claude-code","title":"옛 세션","repoName":"notes-app","updatedAt":"2026-12-01T09:00:00Z"}
          ],
          "nextCursor":"60","total":61,"counts":{"claude-code":1,"codex":0,"antigravity":0,"studio":2}}}
    """.trimIndent()

    @Test fun decodesTheListAndIgnoresUnknownFields() = runBlocking {
        server.enqueue(json(listJson))
        val list = client().view(DevStudioList.serializer(), "devstudio", mapOf("limit" to "60"))
        assertEquals("/m/v1/app/views/devstudio?limit=60", server.takeRequest().path)
        assertEquals(2, list.hosts.size)
        assertFalse(list.hosts[1].online)
        assertEquals(Vendor.Agy, list.models[2].vendorKind)
        assertEquals("agy · Gemini 4 Neon High", list.models[2].chipLabel)
        assertEquals(3, list.sessions.size)
        val p = list.sessions[0]
        assertTrue(p.isRunning)
        assertEquals(12, p.pr?.number)
        assertEquals("테스트 통과", p.displayLine)
        assertEquals("끝", list.sessions[1].displayLine)
        // A v1-ish row with almost nothing still decodes with defaults.
        val old = list.sessions[2]
        assertEquals("server", old.host)
        assertEquals(Vendor.Claude, old.vendor)
        assertEquals(listOf("claude:opus"), old.members)
        assertEquals("60", list.nextCursor)
        assertEquals(2, list.counts["studio"])
    }

    @Test fun groupsByRepoWithChildrenUnderTheirParent() {
        val list = ProtocolJson.decodeFromString(DevStudioList.serializer(), ProtocolJson.parseToJsonElement(listJson).jsonObject["data"].toString())
        val groups = DevGrouping.groups(list.sessions)
        assertEquals(listOf("ax-kit", "notes-app"), groups.map { it.name })
        assertEquals(listOf("studio:p1" to 0, "studio:c1" to 1), groups[0].rows.map { it.first.id to it.second })
    }

    @Test fun vendorFromModelIds() {
        assertEquals(Vendor.Claude, Vendor.of("claude:sonnet"))
        assertEquals(Vendor.Codex, Vendor.of("codex:gpt-6-astra"))
        assertEquals(Vendor.Codex, Vendor.of("gpt-5"))
        assertEquals(Vendor.Agy, Vendor.of("agy:claude-opus-5-5-high"))
        assertEquals(Vendor.Gemini, Vendor.of("gemini-4"))
        assertEquals(Vendor.Codex, Vendor.parse("codex"))
    }

    @Test fun mentionsPickParticipantsFirstThenAnyModel() {
        val models = listOf(DevModel("claude:opus", vendor = "claude"), DevModel("codex:gpt-6-astra", vendor = "codex"), DevModel("agy:gemini-4-neon-high", vendor = "agy"))
        assertEquals(listOf("codex:gpt-6-astra", "claude:sonnet"), DevMentions.targets("@codex 만들고 @claude, 검토해", models, listOf("claude:sonnet", "codex:gpt-6-astra")))
        assertEquals(listOf("agy:gemini-4-neon-high"), DevMentions.targets("@gemini 봐 줘", models, listOf("claude:opus")))
        assertEquals(listOf("claude:opus"), DevMentions.targets("@claude:opus @opus 두 번", models, emptyList()))
        assertTrue(DevMentions.targets("메일 a@b.com 확인", models, emptyList()).isEmpty())
    }

    @Test fun streamEventsBuildTheTranscript() {
        fun ev(event: String, data: String) = DevStreamEvent.parse(SSEMessage(event, "1", data))!!
        var d = DevSession("s1", turns = listOf(DevTurn("local-1", role = "user", text = "고쳐 줘")), streamSeq = 3)
        d = DevApply.apply(d, ev("status", """{"sessionId":"s1","status":"running"}"""))
        assertTrue(d.isRunning)
        // The server's copy of the owner's line replaces the one shown at once.
        d = DevApply.apply(d, ev("turn", """{"sessionId":"s1","turn":{"id":"t1","role":"user","text":"고쳐 줘","at":"2026-12-02T10:00:00Z"}}"""))
        assertEquals(listOf("t1"), d.turns!!.map { it.id })
        d = DevApply.apply(d, ev("turn", """{"sessionId":"s1","turn":{"id":"t2","role":"assistant","model":"codex:gpt-6-astra","text":"","status":"running"}}"""))
        d = DevApply.apply(d, ev("delta", """{"sessionId":"s1","turnId":"t2","text":"파일을 "}"""))
        d = DevApply.apply(d, ev("delta", """{"sessionId":"s1","turnId":"t2","text":"읽어요"}"""))
        d = DevApply.apply(d, ev("tool", """{"sessionId":"s1","turnId":"t2","tool":{"id":"x","name":"Read","summary":"a.kt","status":"running"}}"""))
        d = DevApply.apply(d, ev("tool", """{"sessionId":"s1","turnId":"t2","tool":{"id":"x","name":"Read","summary":"a.kt","status":"done"}}"""))
        val t2 = d.turns!!.last()
        assertEquals("파일을 읽어요", t2.text)
        assertEquals(Vendor.Codex, t2.resolvedVendor)
        assertEquals(1, t2.tools.size)
        assertEquals("done", t2.tools[0].status)
        assertEquals("read", t2.tools[0].kind)
        d = DevApply.apply(d, ev("collab", """{"sessionId":"s1","collab":{"kind":"ship","members":["claude:opus","codex:gpt-6-astra"],"status":"needs_owner","stage":"approval","steps":[{"stage":"implement","status":"done"}]}}"""))
        assertEquals("approval", d.collab?.stage)
        // A list summary keeps the turns already on screen.
        d = DevApply.apply(d, ev("session", """{"session":{"id":"s1","title":"새 이름","status":"idle"}}"""))
        assertEquals("새 이름", d.title)
        assertEquals(2, d.turns!!.size)
        assertEquals(3, d.streamSeq)
        assertNull(DevStreamEvent.parse(SSEMessage("nope", null, "{}")))
        assertNull(DevStreamEvent.parse(SSEMessage("turn", null, "not json")))
    }

    @Test fun reviewAndMessageTurnsDecode() {
        val t = ProtocolJson.decodeFromString(DevTurn.serializer(), """{"id":"r","role":"review","model":"codex:x","text":"","review":{"verdict":"changes_requested","summary":"고칠 곳","issues":[{"severity":"high","file":"a.kt","detail":"널"}]}}""")
        assertEquals("수정 요청", t.review?.verdictLabel)
        assertEquals("a.kt", t.review?.issues?.first()?.file)
        val m = ProtocolJson.decodeFromString(DevTurn.serializer(), """{"id":"m","role":"message","text":"끝났어요","from":{"sessionId":"s2","title":"하위"}}""")
        assertEquals("하위", m.from?.title)
    }

    @Test fun patchIsCutPerFile() {
        val diff = DevDiff(patch = "diff --git a/a.kt b/a.kt\n+one\ndiff --git a/dir/b.kt b/dir/b.kt\n-two\n")
        assertEquals("diff --git a/dir/b.kt b/dir/b.kt\n-two\n", diff.patchFor("dir/b.kt"))
        assertTrue(diff.patchFor("a.kt")!!.contains("+one"))
        assertNull(diff.patchFor("c.kt"))
    }

    @Test fun sendsAppVersionHeadersOnEveryRequest() = runBlocking {
        ApiClient.appVersion = "1.0.60(60)"
        server.enqueue(json("""{"ok":true,"assistant":{"name":"비서"},"lastSeq":1,"server":{"version":"0.9.0","commit":"7a28061"},"latestApp":{"android":{"version":"1.0.61","build":"61"}}}"""))
        val status = client().status()
        val r = server.takeRequest()
        assertEquals("1.0.60(60)", r.getHeader("X-App-Version"))
        assertEquals("android", r.getHeader("X-App-Platform"))
        assertEquals("0.9.0", status.info?.version)
        assertEquals("61", status.latestApp["android"]?.build)
    }

    @Test fun oldStatusWithServerStringStillDecodes() = runBlocking {
        server.enqueue(json("""{"ok":true,"assistant":{"name":"비서"},"lastSeq":5,"server":"ax-kit","serverInfo":{"version":"1.2.0"}}"""))
        val status = client().status()
        assertEquals(5, status.lastSeq)
        assertEquals("1.2.0", status.info?.version)
        assertNull(server.takeRequest().getHeader("X-App-Version"))
    }

    @Test fun attachAndActionsUseTheDevRoutes() = runBlocking {
        server.enqueue(json("""{"ok":true,"id":"abcdefghijklmnop","url":"dev/attach/abcdefghijklmnop"}"""))
        val a = client().devAttach(byteArrayOf(1, 2, 3), "사진 1.jpg", "image/jpeg")
        assertEquals("abcdefghijklmnop", a.id)
        val r1 = server.takeRequest()
        assertEquals("/m/v1/app/dev/attach", r1.path)
        assertEquals("image/jpeg", r1.getHeader("Content-Type"))
        assertEquals("%EC%82%AC%EC%A7%84+1.jpg", r1.getHeader("X-File-Name"))
        server.enqueue(json("""{"ok":true,"view":"devstudio","action":"fork","data":{"ok":true,"sessionId":"studio:new"}}"""))
        val data = client().devAction("fork", buildJsonObject { put("parentId", JsonPrimitive("p")) })
        assertEquals("studio:new", data["sessionId"]?.jsonPrimitive?.content)
        assertEquals("/m/v1/app/views/devstudio/fork", server.takeRequest().path)
        val req = client().devStreamRequest("devmac/studio:1", "42")
        assertEquals("42", req.header("Last-Event-ID"))
        assertTrue(req.url.toString().endsWith("dev/stream?session=devmac%2Fstudio%3A1"))
    }

    @Test fun devicesViewDecodes() {
        val v = ProtocolJson.decodeFromString(DevicesView.serializer(), """{"devices":[{"id":"d1","name":"갤럭시","platform":"android","appVersion":"1.0.60(60)","lastSeenAt":"2026-12-02T10:00:00Z","current":true},{"id":"local","name":"이 맥"}]}""")
        assertTrue(v.devices[0].current)
        assertEquals("이 맥", v.devices[1].name)
    }
    @Test fun orgPutsSessionsInFoldersAndLeavesPinnedAndArchivedOut() {
        val list = ProtocolJson.decodeFromString(DevStudioList.serializer(), ProtocolJson.parseToJsonElement(listJson).jsonObject["data"].toString())
        val org = ProtocolJson.decodeFromString(DevOrgResult.serializer(), """
            {"org":{"folders":[{"id":"f_1","name":"급한 일"}],"names":{"ax-kit":"키트"},"assign":{"cc:1":"f_1","x":"f_gone"},
                    "pinned":[],"archived":[],"order":["f_1"],"updatedAt":"2026-12-02T10:00:00Z"}}
        """.trimIndent()).org
        val groups = DevGrouping.groups(list.sessions, org)
        assertEquals(listOf("급한 일", "키트"), groups.map { it.name })
        assertTrue(org.isCustom("f_1"))
        assertEquals("f_1", groups[0].key)

        val tidy = org.copy(pinned = listOf("studio:p1"), archived = listOf("cc:1"))
        val g2 = DevGrouping.groups(list.sessions, tidy)
        // the pinned parent leaves the folder, so its child shows on its own; the archived one is gone
        assertEquals(listOf(listOf("studio:c1")), g2.map { g -> g.rows.map { it.first.id } })
    }

    @Test fun featuresFollowTheServer() {
        fun caps(features: List<String>, views: List<String>) = Capabilities(features = features, views = views.map { ViewInfo(name = it) })
        assertNull(DevFeatures.of(caps(emptyList(), listOf("work"))))
        val kit = DevFeatures.of(caps(listOf("devstudio", "dev-stream", "dev-collab", "devorg", "devprs", "dev-attach"), listOf("devstudio", "devorg", "devprs")))!!
        assertTrue(kit.collab && kit.org && kit.prs && kit.attach && kit.stream)
        assertFalse(kit.ship)
        assertFalse(kit.preview)
        assertFalse(kit.subagents)
        val hq = DevFeatures.of(caps(emptyList(), listOf("devstudio")))!!
        assertTrue(hq.ship && hq.preview && hq.subagents)
        assertFalse(hq.org)
    }

    @Test fun macSentencesReachTheScreen() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json").setBody("""{"ok":false,"error":"busy","message":"이 세션은 지금 일하는 중이에요."}"""))
        server.enqueue(MockResponse().setResponseCode(415).setHeader("Content-Type", "application/json").setBody("""{"ok":false,"error":"unsupported_type","message":"그림·PDF·글 파일만 붙일 수 있어요."}"""))
        val busy = runCatching { client().devAction("send", buildJsonObject { }) }.exceptionOrNull() as ApiError
        assertTrue(busy.isTransient)
        assertEquals("이 세션은 지금 일하는 중이에요.", busy.shown)
        val type = runCatching { client().devAttach(ByteArray(1), "a.bin", "application/octet-stream") }.exceptionOrNull() as ApiError
        assertEquals("그림·PDF·글 파일만 붙일 수 있어요.", type.shown)
    }
    @Test fun lockWaitFollowsRetryAfterAndCardRefusalKeepsTheSentence() = runBlocking {
        assertEquals(31L, EventStreamClient.lockedWait("30", 60))
        assertEquals(60L, EventStreamClient.lockedWait(null, 60))
        assertEquals(900L, EventStreamClient.lockedWait("99999", 60))
        server.enqueue(MockResponse().setResponseCode(400).setHeader("Content-Type", "application/json").setBody("""{"ok":false,"error":"option","message":"이 선택지는 이제 없어요."}"""))
        val e = runCatching { client().answerCard("c1", CardAnswer.Option("x")) }.exceptionOrNull() as ApiError
        assertFalse(e.isTransient)
        assertEquals("이 선택지는 이제 없어요.", e.shown)
    }
}
