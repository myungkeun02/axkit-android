package dev.axkit.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.axkit.app.LocalModel
import dev.axkit.app.ui.design.AgentLogo
import dev.axkit.app.ui.design.AxType
import dev.axkit.app.ui.design.SheetBar
import dev.axkit.app.ui.design.SystemColor
import dev.axkit.app.ui.design.Theme
import dev.axkit.core.DevSession
import dev.axkit.core.Vendor
import kotlinx.coroutines.launch

@Composable
private fun Label(text: String) = Text(text, style = AxType.footnoteBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))

@Composable
private fun SheetBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp), content = content)

/** 새 개발 세션: which Mac and repository, which AIs work together (the first leads), the first instruction. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewDevSessionSheet(onClose: () -> Unit, opened: (String) -> Unit) {
    val dev = LocalModel.current.studio
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(dev.hosts.firstOrNull { it.online }?.id ?: "server") }
    var repo by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf(listOfNotNull(dev.models.firstOrNull()?.id)) }
    var prompt by remember { mutableStateOf("") }
    var worktree by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val repos = dev.repos.filter { (it.host ?: "server") == host }
    LaunchedEffect(host) { if (repos.none { it.path == repo }) repo = repos.firstOrNull()?.path }

    SheetBar("새 개발 세션", leading = { TextButton(onClick = onClose) { Text("취소") } }, trailing = {
        TextButton(enabled = !busy && repo != null && prompt.isNotBlank() && models.isNotEmpty(), onClick = {
            busy = true
            scope.launch {
                val id = dev.create(host, repo!!, prompt.trim(), models, emptyList(), worktree)
                busy = false
                if (id != null) opened(id)
            }
        }) { Text("시작") }
    })
    SheetBody {
        if (dev.hosts.size > 1) {
            Label("맥")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (h in dev.hosts) FilterChip(selected = host == h.id, enabled = h.online, onClick = { host = h.id }, label = { Text(h.label + if (h.online) "" else " (꺼짐)") })
            }
        }
        Label("레포")
        if (repos.isEmpty()) Text("이 맥에서 찾은 레포가 없어요.", style = AxType.subheadline, color = Theme.ax.secondary)
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            for (r in repos) Row(Modifier.fillMaxWidth().clickable { repo = r.path }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = repo == r.path, onClick = { repo = r.path })
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = AxType.body, color = Theme.ax.label)
                    Text(listOfNotNull(r.branch, r.dirtyCount?.takeIf { it > 0 }?.let { "고친 파일 $it" }).joinToString(" · "), style = AxType.caption, color = Theme.ax.secondary)
                }
            }
        }
        Label("함께 일할 AI (처음 고른 AI가 이끌어요)")
        ModelPicker(models) { id -> models = if (id in models) models - id else models + id }
        Label("첫 지시")
        OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth(), minLines = 3, placeholder = { Text("무엇을 만들거나 고칠까요?") })
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("새 브랜치에서 (워크트리)", style = AxType.body, color = Theme.ax.label)
                Text("지금 작업과 섞이지 않게 따로 만들어요", style = AxType.caption, color = Theme.ax.secondary)
            }
            Switch(worktree, { worktree = it })
        }
        if (busy) CircularProgressIndicator(Modifier.padding(top = 16.dp).size(24.dp))
        dev.error?.let { Text(it, style = AxType.footnote, color = SystemColor.red, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelPicker(selected: List<String>, toggle: (String) -> Unit) {
    val dev = LocalModel.current.studio
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in dev.models) {
            val i = selected.indexOf(m.id)
            FilterChip(
                selected = i >= 0, onClick = { toggle(m.id) },
                label = { Text((if (i >= 0) "${i + 1}. " else "") + m.chipLabel, maxLines = 1) },
                leadingIcon = { AgentLogo(m.vendorKind, 16.dp) },
            )
        }
    }
}

/** 하위 세션: split a piece of the work off to its own session (a new branch by default) that reports back here. */
@Composable
fun ForkSheet(parent: String, onClose: () -> Unit, opened: (String) -> Unit) {
    val dev = LocalModel.current.studio
    val scope = rememberCoroutineScope()
    val s = dev.session(parent)
    var model by remember { mutableStateOf(s?.model ?: dev.models.firstOrNull()?.id ?: "claude:opus") }
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var worktree by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    SheetBar("하위 세션", leading = { TextButton(onClick = onClose) { Text("취소") } }, trailing = {
        TextButton(enabled = !busy && prompt.isNotBlank(), onClick = {
            busy = true
            scope.launch { val id = dev.fork(parent, prompt.trim(), model, worktree, title.trim()); busy = false; if (id != null) opened(id) }
        }) { Text("나누기") }
    })
    SheetBody {
        Text("이 세션의 최근 대화를 맥락으로 가져가고, 끝날 때마다 여기에 요약을 보내요.", style = AxType.subheadline, color = Theme.ax.secondary)
        Label("맡길 AI")
        ModelPicker(listOf(model)) { model = it }
        Label("이름 (비워 두면 지시로 정해요)")
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), singleLine = true)
        Label("맡길 일")
        OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth(), minLines = 3)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("새 브랜치에서 (워크트리)", style = AxType.body, color = Theme.ax.label, modifier = Modifier.weight(1f))
            Switch(worktree, { worktree = it })
        }
        dev.error?.let { Text(it, style = AxType.footnote, color = SystemColor.red, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** 세션에 보내기: a note to another session; "답 받기" makes its AI answer, and the answer comes back here. */
@Composable
fun MessageSheet(from: String?, initialTo: String? = null, onClose: () -> Unit) {
    val model = LocalModel.current
    val dev = model.studio
    val scope = rememberCoroutineScope()
    var to by remember { mutableStateOf(initialTo) }
    var search by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var run by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    SheetBar("세션에 보내기", leading = { TextButton(onClick = onClose) { Text("닫기") } }, trailing = {
        TextButton(enabled = !busy && to != null && text.isNotBlank(), onClick = {
            busy = true
            scope.launch {
                val ok = dev.message(to!!, from, text.trim(), run)
                busy = false
                if (ok) { model.toast = if (run) "보냈어요. 답이 오면 이 세션에 붙어요" else "보냈어요"; onClose() }
            }
        }) { Text("보내기") }
    })
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Label("받을 세션")
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("세션 찾기") })
        val candidates = dev.sessions.filter { it.id != from && (search.isBlank() || it.title.contains(search, true) || it.repoName.contains(search, true)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(candidates, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().clickable { to = s.id }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = to == s.id, onClick = { to = s.id })
                    AgentLogo(s.vendor, 18.dp)
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(s.title, style = AxType.body, color = Theme.ax.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(s.repoName, dev.hostLabel(s.host)).filter { it.isNotEmpty() }.joinToString(" · "), style = AxType.caption, color = Theme.ax.secondary)
                    }
                }
            }
        }
        HorizontalDivider()
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 2, placeholder = { Text("메시지") })
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("받은 세션의 AI가 답하게 하기", style = AxType.body, color = Theme.ax.label, modifier = Modifier.weight(1f))
            Switch(run, { run = it })
        }
        dev.error?.let { Text(it, style = AxType.footnote, color = SystemColor.red, modifier = Modifier.padding(bottom = 24.dp)) }
    }
}

/** 교차 리뷰: another AI (ideally another company's) checks this session's changes. */
@Composable
fun ReviewSheet(id: String, onClose: () -> Unit) {
    val dev = LocalModel.current.studio
    val scope = rememberCoroutineScope()
    val s = dev.session(id)
    val mine = s?.let { Vendor.of(it.model) }
    var reviewer by remember { mutableStateOf(dev.models.firstOrNull { it.vendorKind != mine }?.id ?: dev.models.firstOrNull()?.id ?: "") }
    var focus by remember { mutableStateOf("") }
    SheetBar("교차 리뷰", leading = { TextButton(onClick = onClose) { Text("취소") } }, trailing = {
        TextButton(enabled = reviewer.isNotEmpty(), onClick = { scope.launch { dev.review(id, reviewer, focus.trim()); onClose() } }) { Text("맡기기") }
    })
    SheetBody {
        Label("리뷰할 AI")
        ModelPicker(listOf(reviewer)) { reviewer = it }
        Label("특히 볼 것 (선택)")
        OutlinedTextField(focus, { focus = it }, Modifier.fillMaxWidth(), minLines = 2, placeholder = { Text("예: 보안, 테스트 빠진 곳") })
    }
}

/** The subagents a session started; each one's own transcript opens here, apart from the main conversation. */
@Composable
fun SubagentsSheet(s: DevSession, onClose: () -> Unit) {
    val dev = LocalModel.current.studio
    var open by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<DevSession?>(null) }
    LaunchedEffect(open) { detail = null; open?.let { detail = dev.subagent(s.id, it) } }
    SheetBar(if (open == null) "서브에이전트" else (s.subagents.firstOrNull { it.id == open }?.title ?: "서브에이전트"),
        leading = { if (open != null) TextButton(onClick = { open = null }) { Text("목록") } },
        trailing = { TextButton(onClick = onClose) { Text("닫기") } })
    if (open == null) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(s.subagents, key = { it.id }) { a ->
            Row(Modifier.fillMaxWidth().clickable { open = a.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AgentLogo(Vendor.of(a.model ?: s.model), 22.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.title, style = AxType.bodyBold, color = Theme.ax.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (a.isRunning) "작업 중 · " else "") + (a.lastLine ?: "대화 ${a.turnCount ?: 0}개"), style = AxType.footnote, color = Theme.ax.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider()
        }
    } else {
        val d = detail
        if (d == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(d.turns.orEmpty(), key = { it.id }) { t -> DevTurnView(t, d, readOnly = true) }
        }
    }
}
