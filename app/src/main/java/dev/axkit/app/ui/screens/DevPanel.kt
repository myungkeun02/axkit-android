package dev.axkit.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.axkit.app.LocalModel
import dev.axkit.app.ui.design.AxSheet
import dev.axkit.app.ui.design.AxType
import dev.axkit.app.ui.design.LocalNav
import dev.axkit.app.ui.design.Screen
import dev.axkit.app.ui.design.SystemColor
import dev.axkit.app.ui.design.Theme
import dev.axkit.core.DevDiff
import dev.axkit.core.DevPR
import dev.axkit.core.DevPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


/** What a session changed, its pull requests, a live look at the app it builds, and the sessions around it. */
@Composable
fun DevPanelScreen(id: String) {
    val model = LocalModel.current
    val dev = model.studio
    val features = model.devFeatures
    // Only the pieces this Mac offers (ax-kit has no 미리보기; PRs need `devprs`).
    val tabs = buildList {
        add("변경")
        if (features?.prs == true) add("PR")
        if (features?.preview == true) add("미리보기")
        add("세션")
    }
    var tab by rememberSaveable { mutableStateOf(0) }
    val current = tabs.getOrElse(tab) { tabs.first() }
    Screen(dev.session(id)?.title ?: "패널") {
        PrimaryTabRow(selectedTabIndex = tabs.indexOf(current)) {
            tabs.forEachIndexed { i, label -> Tab(selected = label == current, onClick = { tab = i }, text = { Text(label) }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (current) {
                "변경" -> ChangesPanel(id)
                "PR" -> PRPanel(id)
                "미리보기" -> PreviewPanel()
                else -> SessionsPanel(id)
            }
        }
    }
}

@Composable
private fun ChangesPanel(id: String) {
    val dev = LocalModel.current.studio
    val nav = LocalNav.current
    LaunchedEffect(id) { dev.loadDiff(id) }
    val diff = dev.diffs[id]
    MoreRefresh({ dev.loadDiff(id) }) {
        if (diff == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (diff.files.isEmpty()) Empty("바뀐 파일이 없어요")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            diff.stat?.takeIf { it.isNotBlank() }?.let { st -> item("stat") { Text(st, style = AxType.footnote.copy(fontFamily = FontFamily.Monospace), color = Theme.ax.secondary, modifier = Modifier.padding(16.dp)) } }
            items(diff.files, key = { it.path }) { f ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.push("patch:${f.path}") { PatchScreen(diff, f.path) } }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val c = when (f.status) { "A", "?" -> SystemColor.green; "D" -> SystemColor.red; "R" -> SystemColor.purple; else -> SystemColor.orange }
                    DevTag(f.status ?: "M", c)
                    Text(f.path, style = AxType.subheadline.copy(fontFamily = FontFamily.Monospace), color = Theme.ax.label, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    f.additions?.let { Text("+$it", style = AxType.caption, color = SystemColor.green) }
                    f.deletions?.let { Text("-$it", style = AxType.caption, color = SystemColor.red) }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp))
            }
            if (diff.truncated == true) item("cut") { Text("변경이 커서 일부만 보여요", style = AxType.footnote, color = Theme.ax.secondary, modifier = Modifier.padding(16.dp)) }
        }
    }
}

/** One file's patch, + lines green and - lines red, scrolled sideways for long lines. */
@Composable
fun PatchScreen(diff: DevDiff, path: String) {
    val lines = remember(diff, path) { (diff.patchFor(path) ?: "이 파일의 변경 내용이 없어요").lines() }
    Screen(path.substringAfterLast('/')) {
        LazyColumn(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()), contentPadding = PaddingValues(12.dp)) {
            items(lines.size) { i ->
                val l = lines[i]
                val (bg, fg) = when {
                    l.startsWith("+") && !l.startsWith("+++") -> SystemColor.green.copy(alpha = 0.14f) to Theme.ax.label
                    l.startsWith("-") && !l.startsWith("---") -> SystemColor.red.copy(alpha = 0.14f) to Theme.ax.label
                    l.startsWith("@@") -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    else -> androidx.compose.ui.graphics.Color.Transparent to Theme.ax.secondary
                }
                Text(l.ifEmpty { " " }, style = AxType.caption.copy(fontFamily = FontFamily.Monospace), color = fg, softWrap = false, modifier = Modifier.background(bg).padding(horizontal = 4.dp))
            }
        }
    }
}

@Composable
private fun PRPanel(id: String) {
    val dev = LocalModel.current.studio
    LaunchedEffect(id) { dev.loadPRs(id) }
    val prs = dev.prs[id]
    MoreRefresh({ dev.loadPRs(id) }) {
        if (prs == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (prs.isEmpty()) Empty("이 세션의 브랜치에 열린 PR이 없어요")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(prs, key = { it.number }) { PRCard(it) }
        }
    }
}

/** A pull request: state, branch, checks (each one listed), review, and a link to GitHub. */
@Composable
private fun PRCard(pr: DevPR) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PRBadge(dev.axkit.core.DevPRBadge(pr.number, pr.state, pr.checks?.state))
                DevTag(pr.stateLabel, when (pr.state) { "MERGED" -> SystemColor.purple; "CLOSED" -> SystemColor.gray; else -> SystemColor.green })
                pr.reviewDecision?.let { DevTag(when (it) { "APPROVED" -> "승인됨"; "CHANGES_REQUESTED" -> "수정 요청"; else -> "리뷰 대기" }) }
            }
            Text(pr.title, style = AxType.bodyBold, color = Theme.ax.label)
            Text(listOfNotNull(pr.headRefName?.let { "$it → ${pr.baseRefName ?: "main"}" }, pr.author, pr.additions?.let { "+$it" }, pr.deletions?.let { "-$it" }).joinToString(" · "),
                style = AxType.caption, color = Theme.ax.secondary)
            pr.checks?.let { c ->
                Text("검사 통과 ${c.passed ?: 0} · 실패 ${c.failed ?: 0} · 진행 ${c.pending ?: 0}", style = AxType.footnote,
                    color = when (c.state) { "failure" -> SystemColor.red; "pending" -> SystemColor.orange; "success" -> SystemColor.green; else -> Theme.ax.secondary })
                for (item in c.items) Row(verticalAlignment = Alignment.CenterVertically) {
                    val col = when (item.state) { "success" -> SystemColor.green; "failure" -> SystemColor.red; else -> SystemColor.orange }
                    Box(Modifier.size(6.dp).clip(CircleShape).background(col))
                    Text("  ${item.name}", style = AxType.caption, color = Theme.ax.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (pr.url.isNotEmpty()) TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pr.url))) } }, contentPadding = PaddingValues(0.dp)) { Text("GitHub에서 열기") }
        }
    }
}

/** Dev servers and booted simulators on the Mac(s): open a web app here, or watch a simulator's screen. */
@Composable
private fun PreviewPanel() {
    val dev = LocalModel.current.studio
    val nav = LocalNav.current
    LaunchedEffect(Unit) { dev.loadPreview() }
    val p = dev.preview
    MoreRefresh({ dev.loadPreview() }) {
        if (p == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (p.web.isEmpty() && p.simulators.isEmpty()) Empty("맥에 켜진 개발 서버나 시뮬레이터가 없어요")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            if (p.web.isNotEmpty()) item("wh") { SectionTitle("웹") }
            items(p.web, key = { "w${it.host}/${it.port}" }) { w ->
                PreviewRow(Icons.Rounded.Language, w.title ?: "localhost:${w.port}", "${dev.hostLabel(w.host)} · 포트 ${w.port}") {
                    nav.push("web:${w.host}/${w.port}") { WebPreviewScreen(w) }
                }
            }
            if (p.simulators.isNotEmpty()) item("sh") { SectionTitle("시뮬레이터") }
            items(p.simulators, key = { "s${it.host}/${it.udid}" }) { s ->
                PreviewRow(Icons.Rounded.PhoneIphone, s.name, listOfNotNull(dev.hostLabel(s.host), s.runtime).joinToString(" · ")) {
                    nav.push("sim:${s.udid}") { SimulatorScreen(s) }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(t: String) = Text(t, style = AxType.subheadlineBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun PreviewRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = AxType.body, color = Theme.ax.label)
            Text(detail, style = AxType.caption, color = Theme.ax.secondary)
        }
    }
}

@Composable
private fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
    Text(text, style = AxType.subheadline, color = Theme.ax.secondary)
}

/**
 * A dev server on the Mac through the server's own proxy (`dev/web/<host>/<port>/`). The first load carries the device
 * token; the server answers with a short-lived cookie for that path, which the page's own requests then use.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPreviewScreen(web: DevPreview.Web) {
    val model = LocalModel.current
    val url = model.studio.webUrl(web) ?: return
    val headers = remember { model.client?.webHeaders() ?: emptyMap() }
    var view by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) { model.tabBarHiders++; onDispose { model.tabBarHiders-- } }
    Screen(web.title ?: "localhost:${web.port}", trailing = { IconButton(onClick = { view?.reload() }) { Icon(Icons.Rounded.Refresh, "새로고침") } }) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { ctx ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = object : WebViewClient() {
                        // Links stay inside the proxy; anything else opens in the browser.
                        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                            val u = r.url.toString()
                            if (u.startsWith(url.substringBefore("/m/v1/app/"))) return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                            return true
                        }
                        override fun onPageFinished(v: WebView?, u: String?) { loading = false }
                    }
                    loadUrl(url, headers)
                    view = this
                }
            }, modifier = Modifier.fillMaxSize(), onRelease = { it.destroy() })
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
}

/** A booted simulator's screen, refreshed about twice a second; a deep link can be opened on it. */
@Composable
fun SimulatorScreen(sim: DevPreview.Simulator) {
    val dev = LocalModel.current.studio
    val scope = rememberCoroutineScope()
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var link by remember { mutableStateOf("") }
    val model = LocalModel.current
    androidx.compose.runtime.DisposableEffect(Unit) { model.tabBarHiders++; onDispose { model.tabBarHiders-- } }
    LaunchedEffect(sim.udid) {
        while (isActive) {
            dev.simulatorFrame(sim)?.let { b -> android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.let { frame = it.asImageBitmap() } }
            delay(600)
        }
    }
    Screen(sim.name) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            val f = frame
            if (f == null) CircularProgressIndicator() else Image(f, sim.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(link, { link = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("딥 링크 (예: myapp://home)") })
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = { scope.launch { dev.openOnSimulator(sim, link.trim()) } }, enabled = link.isNotBlank()) { Text("열기") }
        }
    }
}

/** The parent, the children it split off, messages other sessions sent, and a way to message one. */
@Composable
private fun SessionsPanel(id: String) {
    val dev = LocalModel.current.studio
    val nav = LocalNav.current
    var messaging by remember { mutableStateOf(false) }
    val s = dev.session(id)
    val parent = s?.parentId?.let { dev.session(it) }
    val kids = dev.children(id)
    val messages = s?.turns.orEmpty().filter { it.role == "message" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        if (parent != null) {
            item("ph") { SectionTitle("상위 세션") }
            item("p") { DevSessionRow(parent, 0, showRepo = true) { nav.push("dev:${parent.id}") { DevSessionScreen(parent.id) } } }
        }
        item("kh") { SectionTitle("하위 세션 ${kids.size}") }
        if (kids.isEmpty()) item("k0") { Text("아직 없어요. 세션 메뉴의 '하위 세션으로 나누기'로 만들 수 있어요.", style = AxType.footnote, color = Theme.ax.secondary, modifier = Modifier.padding(horizontal = 16.dp)) }
        items(kids, key = { "k" + it.id }) { k -> DevSessionRow(k, 0) { nav.push("dev:${k.id}") { DevSessionScreen(k.id) } } }
        item("mh") { SectionTitle("받은 메시지 ${messages.size}") }
        items(messages, key = { "m" + it.id }) { m ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(m.from?.title ?: "다른 세션", style = AxType.footnoteBold, color = Theme.ax.label)
                Text(m.text, style = AxType.footnote, color = Theme.ax.secondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        item("send") { TextButton(onClick = { messaging = true }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) { Text("다른 세션에 메시지 보내기") } }
    }
    if (messaging) AxSheet(onDismiss = { messaging = false }) { MessageSheet(from = id) { messaging = false } }
}
