package dev.axkit.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.axkit.app.LocalModel
import dev.axkit.app.ui.design.AgentBadge
import dev.axkit.app.ui.design.AgentLogo
import dev.axkit.core.DevCollab
import dev.axkit.app.ui.design.AgentStack
import dev.axkit.app.ui.design.AxSheet
import dev.axkit.app.ui.design.AxType
import dev.axkit.app.ui.design.LocalNav
import dev.axkit.app.ui.design.Screen
import dev.axkit.app.ui.design.SystemColor
import dev.axkit.app.ui.design.Theme
import dev.axkit.core.DevGrouping
import dev.axkit.core.DevPRBadge
import dev.axkit.core.DevSession
import dev.axkit.core.Format
import dev.axkit.core.Vendor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val sourceFilters = listOf(null to "전체", "claude-code" to "Claude Code", "codex" to "Codex", "antigravity" to "Antigravity", "studio" to "AX 스튜디오")

/** 개발: every coding session on the Mac(s) by repository, the running ones on top, search and a filter per tool. */
@Composable
fun DevListScreen() {
    val model = LocalModel.current
    val dev = model.studio
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(dev.query.isNotEmpty()) }

    val features = model.devFeatures
    val canOrganize = features?.org == true
    var archiveOpen by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<NameAsk?>(null) }
    val askName: (String, String, suspend (String) -> Unit) -> Unit = { title, initial, done -> ask = NameAsk(title, initial, done) }

    LaunchedEffect(model.client) { if (model.client != null) { dev.reload(); if (canOrganize) dev.loadOrg() } }
    // A new search waits for the typing to settle.
    LaunchedEffect(dev.query, dev.sourceFilter) { if (dev.loadedOnce) { delay(300); dev.reload() } }
    DisposableEffect(Unit) { dev.followList(true); onDispose { dev.followList(false) } }

    Screen(
        "개발", large = true,
        trailing = {
            IconButton(onClick = { searching = !searching; if (!searching) dev.query = "" }) {
                Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, if (searching) "찾기 닫기" else "찾기")
            }
            IconButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, "새 세션") }
        },
    ) {
        if (searching) {
            OutlinedTextField(
                dev.query, { dev.query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("세션, 레포, 내용 찾기") }, singleLine = true, shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((key, label) in sourceFilters) {
                val count = if (key == null) null else dev.counts[key]
                if (key != null && count == 0) continue
                FilterChip(
                    selected = dev.sourceFilter == key, onClick = { dev.sourceFilter = key },
                    label = { Text(if (count != null) "$label $count" else label) },
                    leadingIcon = when (key) {
                        "claude-code" -> ({ AgentLogo(Vendor.Claude, 16.dp) })
                        "codex" -> ({ AgentLogo(Vendor.Codex, 16.dp) })
                        "antigravity" -> ({ AgentLogo(Vendor.Agy, 16.dp) })
                        else -> null
                    },
                )
            }
        }
        val offline = dev.hosts.filter { !it.online }
        for (h in offline) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, null, Modifier.size(16.dp), tint = SystemColor.orange)
                Text("  ${h.label}이 꺼져 있어요. 목록은 마지막으로 본 그대로예요.", style = AxType.footnote, color = Theme.ax.secondary)
            }
        }
        dev.error?.let { Text(it, style = AxType.footnote, color = SystemColor.red, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

        MoreRefresh({ dev.reload() }, Modifier.weight(1f)) {
            val org = dev.org
            val groups = remember(dev.sessions, org) { DevGrouping.groups(dev.sessions, org) }
            val pinned = remember(dev.sessions, org) { dev.sessions.filter { org.isPinned(it.id) && !org.isArchived(it.id) } }
            val archived = remember(dev.sessions, org) { dev.sessions.filter { org.isArchived(it.id) } }
            val running = dev.running.filter { !org.isArchived(it.id) }
            val open: (DevSession) -> Unit = { s -> nav.push("dev:${s.id}") { DevSessionScreen(s.id) } }
            val organize = if (canOrganize) askName else null
            if (!dev.loadedOnce && dev.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (dev.sessions.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(if (dev.query.isNotEmpty()) "찾는 세션이 없어요" else "아직 개발 세션이 없어요", style = AxType.headline, color = Theme.ax.label)
                    Text("맥에서 Claude Code, Codex, Antigravity로 일한 세션이 여기에 모여요.", style = AxType.subheadline, color = Theme.ax.secondary, modifier = Modifier.padding(top = 6.dp))
                    TextButton(onClick = { creating = true }) { Text("새 세션 시작") }
                }
            } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                if (running.isNotEmpty() && dev.query.isEmpty()) {
                    item("running-h") { GroupHeader("작업 중", running.size) }
                    items(running, key = { "r-" + it.id }) { s -> DevSessionRow(s, depth = 0, showRepo = true, organize = organize) { open(s) } }
                }
                if (pinned.isNotEmpty()) {
                    item("pinned-h") { GroupHeader("고정", pinned.size) }
                    items(pinned, key = { "p-" + it.id }) { s -> DevSessionRow(s, depth = 0, showRepo = true, organize = organize) { open(s) } }
                }
                for (g in groups) {
                    item("g-" + g.key) {
                        GroupHeader(g.name, g.rows.size, menu = if (!canOrganize) null else ({ close ->
                            DropdownMenuItem(text = { Text("폴더 이름 바꾸기") }, onClick = {
                                close(); askName("폴더 이름", g.name) { dev.renameFolder(g.key, it) }
                            })
                            if (org.isCustom(g.key)) DropdownMenuItem(text = { Text("폴더 지우기", color = SystemColor.red) }, onClick = {
                                close(); scope.launch { dev.deleteFolder(g.key) }
                            })
                        }))
                    }
                    items(g.rows, key = { "s-" + it.first.id }) { (s, depth) -> DevSessionRow(s, depth, organize = organize) { open(s) } }
                }
                if (archived.isNotEmpty()) {
                    item("archived-h") {
                        Row(
                            Modifier.fillMaxWidth().clickable { archiveOpen = !archiveOpen }.padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("보관함", style = AxType.subheadlineBold, color = Theme.ax.secondary)
                            Text("  ${archived.size}", style = AxType.footnote, color = Theme.ax.secondary, modifier = Modifier.weight(1f))
                            Icon(if (archiveOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (archiveOpen) "보관함 접기" else "보관함 펼치기", tint = Theme.ax.secondary)
                        }
                    }
                    if (archiveOpen) items(archived, key = { "a-" + it.id }) { s -> DevSessionRow(s, depth = 0, showRepo = true, organize = organize) { open(s) } }
                }
                if (dev.nextCursor != null) item("more") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        if (dev.loading) CircularProgressIndicator(Modifier.size(24.dp))
                        else TextButton(onClick = { scope.launch { dev.loadMore() } }) { Text("더 보기 (${dev.sessions.size}/${dev.total})") }
                    }
                }
            }
        }
    }
    ask?.let { a -> NameDialog(a) { ask = null } }
    if (creating) AxSheet(onDismiss = { creating = false }) {
        NewDevSessionSheet(onClose = { creating = false }) { id -> creating = false; nav.push("dev:$id") { DevSessionScreen(id) } }
    }
}

/** A name the screen asks for (new folder, renamed folder); [done] runs with what was typed. */
class NameAsk(val title: String, val initial: String, val done: suspend (String) -> Unit)

@Composable
private fun NameDialog(ask: NameAsk, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(ask.initial) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(ask.title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("이름") }) },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { val name = text.trim(); onClose(); scope.launch { ask.done(name) } }) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("취소") } },
    )
}

@Composable
private fun GroupHeader(title: String, count: Int, menu: (@Composable (close: () -> Unit) -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = if (menu != null) 4.dp else 20.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AxType.subheadlineBold, color = MaterialTheme.colorScheme.primary)
        Text("  $count", style = AxType.footnote, color = Theme.ax.secondary, modifier = Modifier.weight(1f))
        if (menu != null) Box {
            IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.MoreVert, "폴더 메뉴", tint = Theme.ax.secondary) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
        }
    }
}

/** One session: the tool's logo, title, PR, the last line, repo · branch · Mac · when. Children are indented under their parent. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DevSessionRow(
    s: DevSession, depth: Int, showRepo: Boolean = false,
    /** Set when the Mac keeps the arrangement (`devorg`): pin, archive, move to a folder. Asks a name for a new folder. */
    organize: ((String, String, suspend (String) -> Unit) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val model = LocalModel.current
    val dev = model.studio
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    var folders by remember { mutableStateOf(false) }
    val org = dev.org
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menu = true })
                .padding(start = (16 + depth * 22).dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (depth > 0) Icon(Icons.AutoMirrored.Rounded.CallSplit, "하위 세션", Modifier.padding(top = 8.dp).size(14.dp), tint = Theme.ax.tertiary)
            Box {
                AgentBadge(s.vendor, size = 38.dp)
                if (s.isRunning) CircularProgressIndicator(Modifier.size(38.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(s.title, style = AxType.bodyBold, color = Theme.ax.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        s.pr?.let { PRBadge(it) }
                        if ((s.unreadMessages ?: 0) > 0) Badge { Text("${s.unreadMessages}") }
                    }
                    s.updatedAt?.let { Text(Format.relative(it), style = AxType.caption, color = Theme.ax.secondary) }
                }
                Text(
                    if (s.isRunning) (s.collab?.stage?.let { "협업 · " + DevCollab.stageLabel(it) } ?: "작업 중…") + " " + s.displayLine else s.displayLine,
                    style = AxType.subheadline, color = Theme.ax.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (s.members.size > 1) AgentStack(s.members.map { Vendor.of(it) }, 16.dp)
                    val bits = buildList {
                        if (showRepo && s.repoName.isNotEmpty()) add(s.repoName)
                        s.branch?.takeIf { it.isNotEmpty() }?.let { add(it) }
                        if (dev.hosts.size > 1) add(dev.hostLabel(s.host))
                        if (s.worktree == true) add("워크트리")
                    }
                    if (bits.isNotEmpty()) Text(bits.joinToString(" · "), style = AxType.caption, color = Theme.ax.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("열기") }, onClick = { menu = false; onClick() })
            DropdownMenuItem(text = { Text("세션 ID 복사") }, onClick = { menu = false; clipboard.setText(AnnotatedString(s.id)); model.toast = "세션 ID를 복사했어요" })
            if (s.isRunning) DropdownMenuItem(text = { Text("멈추기") }, onClick = { menu = false; scope.launch { dev.stop(s.id) } })
            if (organize != null) {
                HorizontalDivider()
                val pinnedNow = org.isPinned(s.id)
                val archivedNow = org.isArchived(s.id)
                DropdownMenuItem(text = { Text(if (pinnedNow) "고정 풀기" else "위에 고정") }, onClick = { menu = false; scope.launch { dev.pin(s.id, !pinnedNow) } })
                DropdownMenuItem(text = { Text("폴더로 옮기기…") }, onClick = { menu = false; folders = true })
                DropdownMenuItem(text = { Text(if (archivedNow) "보관함에서 꺼내기" else "보관함으로") }, onClick = { menu = false; scope.launch { dev.archive(s.id, !archivedNow) } })
                HorizontalDivider()
            }
            if (s.deletable == true) DropdownMenuItem(text = { Text("지우기", color = SystemColor.red) }, onClick = { menu = false; scope.launch { if (dev.delete(s.id)) model.toast = "세션을 지웠어요" } })
        }
        if (organize != null) DropdownMenu(expanded = folders, onDismissRequest = { folders = false }) {
            val current = org.folderKey(s)
            for (f in org.folders) {
                DropdownMenuItem(text = { Text(org.name(f.id, f.name) + if (f.id == current) "  ✓" else "") }, onClick = { folders = false; scope.launch { dev.move(s.id, f.id) } })
            }
            if (org.assign.containsKey(s.id)) DropdownMenuItem(text = { Text("레포 폴더로 되돌리기") }, onClick = { folders = false; scope.launch { dev.move(s.id, null) } })
            DropdownMenuItem(text = { Text("새 폴더…") }, onClick = { folders = false; organize("새 폴더", "") { name -> dev.createFolder(name, listOf(s.id)) } })
        }
    }
}

/** `#123` in the PR's colour: green open, purple merged, grey closed; a red dot when checks fail. */
@Composable
fun PRBadge(pr: DevPRBadge) {
    val color = when (pr.state) { "MERGED" -> SystemColor.purple; "CLOSED" -> SystemColor.gray; else -> SystemColor.green }
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("#${pr.number}", style = AxType.captionBold, color = color)
        val check = when (pr.checks) { "failure" -> SystemColor.red; "pending" -> SystemColor.orange; "success" -> SystemColor.green; else -> null }
        if (check != null) { Spacer(Modifier.width(4.dp)); Box(Modifier.size(6.dp).clip(CircleShape).background(check)) }
    }
}

/** A small rounded label ("검수", "→ Codex"). */
@Composable
fun DevTag(text: String, color: Color = Theme.ax.secondary) {
    Text(
        text, style = AxType.caption2.copy(fontWeight = FontWeight.SemiBold), color = color,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
