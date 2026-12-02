package dev.axkit.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.axkit.app.LocalModel
import dev.axkit.app.ui.design.AgentLogo
import dev.axkit.app.ui.design.AxSheet
import dev.axkit.app.ui.design.AxType
import dev.axkit.app.ui.design.LocalNav
import dev.axkit.app.ui.design.MarkdownText
import dev.axkit.app.ui.design.RemoteImage
import dev.axkit.app.ui.design.Screen
import dev.axkit.app.ui.design.SystemColor
import dev.axkit.app.ui.design.Theme
import dev.axkit.core.DevCollab
import dev.axkit.core.DevMentions
import dev.axkit.core.DevSession
import dev.axkit.core.DevTool
import dev.axkit.core.DevTurn
import dev.axkit.core.Format
import dev.axkit.core.Vendor
import kotlinx.coroutines.launch

/** One picked photo waiting to go with the next instruction. */
private class Pending(val bitmap: android.graphics.Bitmap?, val bytes: ByteArray, val name: String, val type: String)

/** A coding session: the transcript as it happens (tools folded), who takes part, and a box to tell one or more AIs what to do. */
@Composable
fun DevSessionScreen(id: String) {
    val model = LocalModel.current
    val dev = model.studio
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val s = dev.session(id)
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf(false) }

    LaunchedEffect(id, model.client) { dev.open(id) }
    DisposableEffect(id) { onDispose { dev.close(id) } }
    // The conversation takes the whole height, like a pushed chat on iOS.
    DisposableEffect(Unit) { model.tabBarHiders++; onDispose { model.tabBarHiders-- } }

    Screen(
        s?.title ?: "세션",
        trailing = {
            if (s?.isRunning == true) IconButton(onClick = { scope.launch { dev.stop(id) } }) { Icon(Icons.Rounded.Stop, "멈추기", tint = SystemColor.red) }
            IconButton(onClick = { nav.push("devpanel:$id") { DevPanelScreen(id) } }) { Icon(Icons.Rounded.Difference, "변경 · PR · 미리보기") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "더보기") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("교차 리뷰 맡기기") }, onClick = { menu = false; sheet = "review" })
                    DropdownMenuItem(text = { Text("하위 세션으로 나누기") }, onClick = { menu = false; sheet = "fork" })
                    DropdownMenuItem(text = { Text("다른 세션에 보내기") }, onClick = { menu = false; sheet = "message" })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("이름 바꾸기") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("세션 ID 복사") }, onClick = { menu = false; clipboard.setText(AnnotatedString(id)); model.toast = "세션 ID를 복사했어요" })
                    if (s?.deletable == true) DropdownMenuItem(
                        text = { Text("지우기", color = SystemColor.red) },
                        onClick = { menu = false; scope.launch { if (dev.delete(id)) nav.pop() } },
                    )
                }
            }
        },
    ) {
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Screen
        }
        val offline = dev.isOffline(s.host)
        val turns = s.turns.orEmpty()
        val list = rememberLazyListState()
        // New turns and streamed text keep the end in view while the reader is already near it.
        val lastLen = turns.lastOrNull()?.let { it.text.length + it.tools.size } ?: 0
        LaunchedEffect(turns.size, lastLen) {
            if (turns.isEmpty()) return@LaunchedEffect
            val info = list.layoutInfo
            val nearEnd = (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3
            if (nearEnd || list.firstVisibleItemIndex == 0) list.scrollToItem(info.totalItemsCount.coerceAtLeast(1) - 1)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("head") { SessionHeader(s) }
            if (s.hasMore == true) item("earlier") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { scope.launch { dev.loadEarlier(id) } }) { Text("이전 대화 더 보기") }
                }
            }
            items(turns, key = { it.id }) { t -> DevTurnView(t, s) }
            if (s.isRunning && turns.lastOrNull()?.isRunning != true) item("working") { Working(s) }
        }
        if (offline) Text(
            "${dev.hostLabel(s.host)}이 꺼져 있어서 지금은 이어서 할 수 없어요.", style = AxType.footnote, color = SystemColor.orange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
        DevComposer(s, enabled = !offline)
    }

    when (sheet) {
        "review" -> AxSheet(onDismiss = { sheet = null }) { ReviewSheet(id) { sheet = null } }
        "fork" -> AxSheet(onDismiss = { sheet = null }) { ForkSheet(id, onClose = { sheet = null }) { child -> sheet = null; nav.push("dev:$child") { DevSessionScreen(child) } } }
        "message" -> AxSheet(onDismiss = { sheet = null }) { MessageSheet(from = id) { sheet = null } }
    }
    if (renaming) {
        var title by remember { mutableStateOf(s?.title ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("이름 바꾸기") },
            text = { OutlinedTextField(title, { title = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { renaming = false; scope.launch { dev.rename(id, title.trim()) } }, enabled = title.isNotBlank()) { Text("저장") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("취소") } },
        )
    }
}

/** Repo, branch and Mac; the AIs taking part (add or remove one); the parent; subagents; a collaboration's steps. */
@Composable
private fun SessionHeader(s: DevSession) {
    val model = LocalModel.current
    val dev = model.studio
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var inviting by remember { mutableStateOf(false) }
    var subagentsOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val where = listOfNotNull(s.repoName.ifEmpty { null }, s.branch, dev.hostLabel(s.host), s.sourceLabel).joinToString(" · ")
        Text(where, style = AxType.footnote, color = Theme.ax.secondary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (m in s.members) {
                var open by remember { mutableStateOf(false) }
                Box {
                    AssistChip(onClick = { open = true }, label = { Text(dev.modelLabel(m), maxLines = 1) }, leadingIcon = { AgentLogo(Vendor.of(m), 16.dp) })
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(text = { Text(dev.model(m)?.summary ?: m) }, onClick = { open = false }, enabled = false)
                        if (s.members.size > 1) DropdownMenuItem(text = { Text("이 AI 빼기", color = SystemColor.red) }, onClick = { open = false; scope.launch { dev.uninvite(s.id, m) } })
                    }
                }
            }
            val others = dev.models.filter { it.id !in s.members }
            if (others.isNotEmpty()) Box {
                AssistChip(onClick = { inviting = true }, label = { Text("AI 더하기") })
                DropdownMenu(expanded = inviting, onDismissRequest = { inviting = false }) {
                    for (m in others) DropdownMenuItem(
                        text = { Text(m.chipLabel) }, leadingIcon = { AgentLogo(m.vendorKind, 18.dp) },
                        onClick = { inviting = false; scope.launch { dev.invite(s.id, m.id) } },
                    )
                }
            }
        }
        s.parentId?.let { pid ->
            val parent = dev.session(pid)
            TextButton(onClick = { nav.push("dev:$pid") { DevSessionScreen(pid) } }, contentPadding = PaddingValues(0.dp)) {
                Text("상위 세션: ${parent?.title ?: pid}", style = AxType.footnote)
            }
        }
        val kids = dev.children(s.id)
        if (kids.isNotEmpty()) Text("하위 세션 ${kids.size}개 · 패널의 세션 탭에서 볼 수 있어요", style = AxType.footnote, color = Theme.ax.secondary)
        if (s.subagents.isNotEmpty() && model.devFeatures?.subagents == true) {
            OutlinedButton(onClick = { subagentsOpen = true }) {
                Text("서브에이전트 ${s.subagents.size}" + if (s.subagents.any { it.isRunning }) " · 작업 중" else "")
            }
        }
        s.collab?.let { CollabCard(it) }
        if (!s.gitDiffStat.isNullOrBlank()) Text(s.gitDiffStat, style = AxType.caption.copy(fontFamily = FontFamily.Monospace), color = Theme.ax.secondary)
    }
    if (subagentsOpen) AxSheet(onDismiss = { subagentsOpen = false }) { SubagentsSheet(s) { subagentsOpen = false } }
}

/** A multi-AI run: its kind, members and each step's state. */
@Composable
fun CollabCard(c: DevCollab) {
    val model = LocalModel.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("협업 · " + DevCollab.kindLabel(c.kind), style = AxType.subheadlineBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                for (m in c.members) AgentLogo(Vendor.of(m), 16.dp)
                Spacer(Modifier.weight(1f))
                Text(
                    when (c.status) { "running" -> "진행 중"; "done" -> "끝"; "needs_owner" -> "확인 필요"; "failed" -> "실패"; "stopped" -> "멈춤"; else -> c.status },
                    style = AxType.captionBold, color = if (c.status == "failed") SystemColor.red else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (step in c.steps) {
                    val color = when (step.status) { "done" -> SystemColor.green; "running" -> MaterialTheme.colorScheme.primary; "failed" -> SystemColor.red; else -> Theme.ax.tertiary }
                    DevTag(DevCollab.stageLabel(step.stage), color)
                }
            }
            c.detail?.let { Text(it, style = AxType.footnote, color = MaterialTheme.colorScheme.onSecondaryContainer) }
            if (c.status == "needs_owner" && c.stage == "approval") TextButton(onClick = { model.tab = dev.axkit.app.Tab.Approvals }) { Text("결재에서 합치기 확인") }
            c.prUrl?.let { url ->
                val context = LocalContext.current
                TextButton(onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } }) { Text("PR 열기") }
            }
        }
    }
}

@Composable
private fun Working(s: DevSession) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(if (s.status == "reviewing") "검토하는 중…" else "일하는 중…", style = AxType.footnote, color = Theme.ax.secondary)
    }
}

/** One turn: the owner's words on the right; an AI's answer with its logo, the tools it used folded; reviews and messages as cards. */
@Composable
fun DevTurnView(t: DevTurn, s: DevSession, readOnly: Boolean = false) {
    val model = LocalModel.current
    val dev = model.studio
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    when {
        t.role == "user" -> Column(Modifier.fillMaxWidth().padding(start = 48.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (img in t.images) RemoteImage(img.url, 160.dp)
            if (t.text.isNotBlank()) Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                SelectionContainer { Text(t.text, style = AxType.body, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
            }
            if (t.to.isNotEmpty()) Text("→ " + t.to.joinToString(", ") { dev.modelLabel(it) }, style = AxType.caption2, color = Theme.ax.secondary)
        }
        t.role == "message" -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.CallReceived, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text("  ${t.from?.title ?: "다른 세션"}에서 온 메시지", style = AxType.captionBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                MarkdownText(t.text, style = AxType.subheadline, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        t.review != null -> {
            val r = t.review
            val color = when (r.verdict) { "approved" -> SystemColor.green; "changes_requested" -> SystemColor.orange; else -> MaterialTheme.colorScheme.primary }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AgentLogo(t.resolvedVendor, 18.dp)
                        Text("${dev.modelLabel(t.model ?: "")} 리뷰", style = AxType.subheadlineBold, color = Theme.ax.label)
                        DevTag(r.verdictLabel, color)
                    }
                    if (r.summary.isNotBlank()) MarkdownText(r.summary, style = AxType.subheadline)
                    for (issue in r.issues) {
                        val ic = when (issue.severity) { "high" -> SystemColor.red; "medium" -> SystemColor.orange; else -> Theme.ax.secondary }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.padding(top = 6.dp).size(7.dp).clip(CircleShape).background(ic))
                            Text((issue.file?.let { "$it · " } ?: "") + issue.detail, style = AxType.footnote, color = Theme.ax.label)
                        }
                    }
                    if (!readOnly && r.verdict == "changes_requested" && !s.isRunning)
                        TextButton(onClick = { scope.launch { dev.applyReview(s.id, t.id) } }) { Text("이 리뷰 반영하기") }
                }
            }
        }
        t.role == "system" -> SystemTurn(t)
        else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AgentLogo(t.resolvedVendor, 18.dp)
                Text(t.model?.let { dev.modelLabel(it) } ?: t.resolvedVendor.label, style = AxType.footnoteBold, color = Theme.ax.label)
                t.collabRole?.let { DevTag(collabRoleLabel(it), MaterialTheme.colorScheme.primary) }
                if (t.to.isNotEmpty()) Text("→ " + t.to.joinToString(", ") { dev.modelLabel(it) }, style = AxType.caption2, color = Theme.ax.secondary)
                if (t.agree == true) DevTag("동의", SystemColor.green)
                Spacer(Modifier.weight(1f))
                t.at?.let { Text(Format.clock(it), style = AxType.caption2, color = Theme.ax.tertiary) }
            }
            if (t.tools.isNotEmpty()) ToolsSummary(t.tools, s)
            if (t.text.isNotBlank()) {
                var expanded by rememberSaveable(t.id) { mutableStateOf(false) }
                val long = t.text.length > 2400 && !t.isRunning
                SelectionContainer {
                    MarkdownText(if (long && !expanded) t.text.take(2400) + "…" else t.text, style = AxType.body)
                }
                if (long) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) { Text(if (expanded) "접기" else "전체 보기") }
            }
            for (img in t.images) RemoteImage(img.url, 200.dp)
            if (t.isRunning) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Text("  쓰는 중…", style = AxType.caption, color = Theme.ax.secondary)
            }
            val footer = listOfNotNull(
                t.diffStat,
                t.usage?.durationMs?.let { "${it / 1000}초" },
                t.usage?.costUsd?.takeIf { it > 0 }?.let { Format.dollars(it) },
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (footer.isNotEmpty()) Text(footer, style = AxType.caption2, color = Theme.ax.tertiary, modifier = Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                if (t.text.isNotBlank() && !t.isRunning) TextButton(onClick = { clipboard.setText(AnnotatedString(t.text)); model.toast = "복사했어요" }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("복사", style = AxType.caption)
                }
            }
        }
    }
}

private fun collabRoleLabel(r: String) = when (r) {
    "implement" -> "구현"; "review" -> "검수"; "fix" -> "수정"; "discuss" -> "토론"; "summary" -> "결론"; "test" -> "테스트"; "ship" -> "PR"
    else -> r
}

/** A system line (test result, PR note, the context summary Claude made): one line, open to read. */
@Composable
private fun SystemTurn(t: DevTurn) {
    var open by rememberSaveable(t.id) { mutableStateOf(false) }
    val label = when {
        t.isCompaction -> "이전 대화 요약 (맥락이 길어져 정리함)"
        t.collabRole == "test" -> if (t.status == "error") "테스트 실패" else "테스트 결과"
        t.collabRole == "ship" -> "PR · 합치기"
        else -> t.text.lineSequence().firstOrNull()?.take(80) ?: "알림"
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { open = !open }.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = AxType.footnoteBold, color = if (t.status == "error") SystemColor.red else Theme.ax.secondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = Theme.ax.secondary)
        }
        if (open) SelectionContainer { Text(t.text, style = AxType.footnote, color = Theme.ax.label) }
    }
}

/** "도구 7개 · 파일 읽기 3 · 명령 2" folded; open to see each call, and each call's input and output. */
@Composable
private fun ToolsSummary(tools: List<DevTool>, s: DevSession) {
    var open by rememberSaveable(tools.firstOrNull()?.id) { mutableStateOf(false) }
    val running = tools.count { it.status == "running" }
    val byKind = tools.groupBy { it.kind }.map { (k, v) -> "${toolKindLabel(k)} ${v.size}" }.joinToString(" · ")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (running > 0) { CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp); Spacer(Modifier.width(6.dp)) }
            Text("도구 ${tools.size}개 · $byKind", style = AxType.caption, color = Theme.ax.secondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = Theme.ax.secondary)
        }
        if (open) for (tool in tools) ToolRow(tool, s)
    }
}

private fun toolKindLabel(k: String) = when (k) {
    "read" -> "읽기"; "edit" -> "고치기"; "shell" -> "명령"; "search" -> "찾기"; "web" -> "웹"; "plan" -> "계획"; "agent" -> "서브에이전트"
    else -> "기타"
}

@Composable
private fun ToolRow(tool: DevTool, s: DevSession) {
    val dev = LocalModel.current.studio
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf<DevTool?>(null) }
    val shown = full ?: tool
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val color = when (tool.status) { "error" -> SystemColor.red; "running" -> SystemColor.orange; else -> SystemColor.green }
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Text("  ${tool.name}", style = AxType.captionBold, color = Theme.ax.label)
            Text("  ${tool.summary}", style = AxType.caption, color = Theme.ax.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (open) {
            val mono = AxType.caption2.copy(fontFamily = FontFamily.Monospace)
            shown.input?.takeIf { it.isNotBlank() }?.let { SelectionContainer { Text(it.take(4000), style = mono, color = Theme.ax.label) } }
            shown.output?.takeIf { it.isNotBlank() }?.let { SelectionContainer { Text(it.take(6000), style = mono, color = Theme.ax.secondary) } }
            if (tool.truncated == true && full == null) TextButton(onClick = { scope.launch { full = dev.fullTool(s.id, tool.id) } }, contentPadding = PaddingValues(0.dp)) { Text("전체 불러오기", style = AxType.caption) }
        }
    }
}

/**
 * The box at the bottom: which AIs answer (one or several; several answer in turn or build on each other), a way to run a
 * discussion or build-and-review between AIs, photos for the AI, and the instruction. `@codex` in the text also calls one.
 */
@Composable
private fun DevComposer(s: DevSession, enabled: Boolean) {
    val model = LocalModel.current
    val dev = model.studio
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(s.id) { mutableStateOf("") }
    var targets by remember(s.id) { mutableStateOf(listOf(s.members.first())) }
    var relay by remember(s.id) { mutableStateOf(false) }
    var collab by remember(s.id) { mutableStateOf<String?>(null) }
    var collabMenu by remember { mutableStateOf(false) }
    val features = model.devFeatures
    var sending by remember { mutableStateOf(false) }
    val photos = remember(s.id) { mutableStateListOf<Pending>() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        scope.launch {
            for (uri in uris) {
                val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() } ?: continue
                val (bytes, type) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { PhotoForSending.make(raw) }
                val thumb = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })
                }
                photos.add(Pending(thumb, bytes, "사진-${System.currentTimeMillis() / 1000}.jpg", type))
            }
        }
    }
    // Keep the chosen AIs valid when someone is added or removed.
    LaunchedEffect(s.members) { targets = targets.filter { it in s.members }.ifEmpty { listOf(s.members.first()) } }

    fun send() {
        val prompt = text.trim()
        if (prompt.isEmpty() || sending) return
        val mentioned = DevMentions.targets(prompt, dev.models, s.members)
        val who = mentioned.ifEmpty { targets }
        sending = true
        scope.launch {
            val ids = photos.mapNotNull { p -> dev.attach(p.bytes, p.name, p.type) }
            if (ids.size < photos.size) { model.toast = dev.error ?: "사진을 올리지 못했어요"; sending = false; return@launch }
            val ok = dev.send(s.id, prompt, who, if (relay) "relay" else "each", ids, collab?.takeIf { who.size >= 2 })
            if (ok) { text = ""; photos.clear(); collab = null } else model.toast = dev.error ?: "보내지 못했어요"
            sending = false
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s.members.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (m in s.members) FilterChip(
                    selected = m in targets,
                    onClick = { targets = if (m in targets) (targets - m).ifEmpty { listOf(m) } else targets + m },
                    label = { Text(dev.modelLabel(m), maxLines = 1) }, leadingIcon = { AgentLogo(Vendor.of(m), 16.dp) },
                )
                if (targets.size > 1) {
                    FilterChip(selected = relay, onClick = { relay = !relay }, label = { Text(if (relay) "이어서" else "각자") })
                    if (features?.collab == true) Box {
                        FilterChip(selected = collab != null, onClick = { collabMenu = true }, label = { Text(collab?.let { DevCollab.kindLabel(it) } ?: "협업") })
                        DropdownMenu(expanded = collabMenu, onDismissRequest = { collabMenu = false }) {
                            DropdownMenuItem(text = { Text("그냥 보내기") }, onClick = { collab = null; collabMenu = false })
                            DropdownMenuItem(text = { Text("토론 (서로 답하며 결론)") }, onClick = { collab = "discuss"; collabMenu = false })
                            DropdownMenuItem(text = { Text("만들고 검수 (첫 AI가 만들고 다른 AI가 검토)") }, onClick = { collab = "build"; collabMenu = false })
                            if (features.ship) DropdownMenuItem(text = { Text("만들고 PR까지 (테스트 → PR → 결재)") }, onClick = { collab = "ship"; collabMenu = false })
                        }
                    }
                }
            }
            if (photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                photos.forEachIndexed { i, p ->
                    Box {
                        p.bitmap?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
                        Icon(
                            Icons.Rounded.Close, "빼기",
                            Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface).clickable { photos.removeAt(i) },
                            tint = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (features?.attach == true) IconButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = enabled) {
                    Icon(Icons.Rounded.AddPhotoAlternate, "사진 붙이기")
                }
                OutlinedTextField(
                    text, { text = it }, Modifier.weight(1f), enabled = enabled,
                    placeholder = { Text(if (s.isRunning) "다음 지시 (지금 일이 끝나면 이어서)" else "무엇을 할까요? @codex 처럼 부를 수도 있어요", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 6, shape = RoundedCornerShape(24.dp),
                )
                FilledIconButton(onClick = { send() }, enabled = enabled && text.isNotBlank() && !sending) {
                    if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.AutoMirrored.Rounded.Send, "보내기")
                }
            }
        }
    }
}
