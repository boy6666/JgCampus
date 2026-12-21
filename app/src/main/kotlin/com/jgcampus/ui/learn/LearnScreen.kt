/* Copyright (c) 2026 JgCampus（嘉庚校园） */

/*
 * 学习平台聚合（Phase 12）：学习通/课堂派同一「学习」标签页内切换。
 * 只读聚合红线：不代签、不代交作业、不代刷。
 */
package com.jgcampus.ui.learn

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.jgcampus.JgApplication
import com.jgcampus.core.net.cx.CxCourse
import com.jgcampus.core.net.cx.CxWork
import com.jgcampus.core.net.cx.ChaoxingClient
import com.jgcampus.core.net.cx.ChaoxingException
import com.jgcampus.core.net.cx.ChaoxingSession
import com.jgcampus.core.net.cx.ChaoxingSessionImporter
import com.jgcampus.core.net.ktp.KetangpaiClient
import com.jgcampus.core.net.ktp.KetangpaiException
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.glass.GlassTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 学习 tab：学习通 / 课堂派 聚合（同一标签页内切换，规格 v1.1 §2.11）。
 *
 * 学习通绑定方式（按优先级）：
 * 1. **WebView 内嵌官方登录页**：登录成功瞬间 CookieManager 自动捕获会话，不存密码；
 * 2. 粘贴 Cookie（抓包工具复制，导入器提取白名单键）；
 * 3. 密码登录（DES/fanyalogin，作为前两者不可用时的兜底）。
 * 课堂派：密码绑定（token 会话）；导入模式后续按需补。
 * 作业待办 = 「我的作业」聚合页（mooc-ans/mooc2/work/all-task，实证接口）。
 */
@Composable
fun LearnScreen(onLogout: () -> Unit = {}) {
    var platform by remember { mutableStateOf("cx") } // cx=学习通 / ktp=课堂派

    ScreenScaffold {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            GlassTopBar(title = "学习")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipLite("学习通", platform == "cx") { platform = "cx" }
                FilterChipLite("课堂派", platform == "ktp") { platform = "ktp" }
            }
            when (platform) {
                "cx" -> CxSection()
                else -> KtpSection()
            }
        }
    }
}

@Composable
private fun FilterChipLite(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun CxSection() {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    val scope = rememberCoroutineScope()
    val cx = remember { ChaoxingClient() }

    var cookies by remember { mutableStateOf<String?>(null) } // 绑定的会话 Cookie（加密存储）
    var session by remember { mutableStateOf<ChaoxingSession?>(null) }
    var courses by remember { mutableStateOf<List<CxCourse>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var works by remember { mutableStateOf<List<CxWork>>(emptyList()) }
    var worksLoading by remember { mutableStateOf(false) }
    var worksError by remember { mutableStateOf<String?>(null) }
    var showWebView by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var detailUrl by remember { mutableStateOf<String?>(null) }
    val openWorkDetail: (String) -> Unit = { detailUrl = it }
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    // 已绑定：用存好的 Cookie 建会话直接拉课程；过期则引导重新绑定
    LaunchedEffect(Unit) {
        runCatching {
            val saved = app.store.loadCxCookies()
            if (!saved.isNullOrBlank()) {
                cookies = saved
                val s = ChaoxingSessionImporter.parse(saved)
                if (s != null) {
                    session = s
                    loading = true
                    try {
                        courses = cx.getCourses(s)
                        loaded = true
                    } catch (e: ChaoxingException) {
                        if (e.authFailed) error = "学习通会话已过期，请重新在超星登录页登录"
                        else error = e.message
                    } catch (e: Exception) {
                        error = "网络错误：${e.message ?: e}"
                    }
                    loading = false
                }
            }
        }
    }

    fun loadWithSession(s: ChaoxingSession) {
        loading = true
        error = null
        scope.launch(Dispatchers.IO) {
            try {
                val list = cx.getCourses(s)
                scope.launch {
                    session = s
                    courses = list
                    loaded = true
                    loading = false
                    showWebView = false
                    showPaste = false
                }
            } catch (e: ChaoxingException) {
                scope.launch {
                    error = if (e.authFailed) "会话无效：请重新登录超星" else e.message
                    loading = false
                }
            } catch (e: Exception) {
                scope.launch { error = "网络错误：${e.message ?: e}"; loading = false }
            }
        }
    }

    // 会话就绪 → 拉「我的作业」聚合（一次请求全课程）
    LaunchedEffect(session) {
        val s = session ?: return@LaunchedEffect
        worksLoading = true
        worksError = null
        scope.launch(Dispatchers.IO) {
            try {
                val list = cx.getAllTask(s)
                scope.launch { works = list; worksLoading = false }
            } catch (e: ChaoxingException) {
                scope.launch { worksError = e.message; worksLoading = false }
            } catch (e: Exception) {
                scope.launch { worksError = "网络错误：${e.message ?: e}"; worksLoading = false }
            }
        }
    }

    if (session != null) {
        CourseListCard(
            platformName = "学习通",
            courses = courses.map { it.name },
            extraInfo = courses.map { "课程班 ${it.clazzId}" },
            loaded = loaded,
            onUnbind = {
                scope.launch { runCatching { app.store.clearCxBinding() } }
                session = null
                cookies = null
                courses = emptyList()
                loaded = false
                error = null
            },
        )
        Spacer(Modifier.height(8.dp))
        WorksCard(works = works, loading = worksLoading, error = worksError, onOpen = { openWorkDetail(it) })
    } else {
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("绑定学习通", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "推荐：在官方登录页登录，Cookie 自动捕获（不存密码）",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { showWebView = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("打开超星登录页（自动捕获）")
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { showPaste = !showPaste }) { Text("粘贴 Cookie 导入") }
                if (showPaste) {
                    OutlinedTextField(
                        value = pasteText, onValueChange = { pasteText = it },
                        label = { Text("粘贴抓包到的 Cookie / 请求头") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val s = ChaoxingSessionImporter.parse(pasteText)
                            if (s == null) {
                                error = "未提取到 _uid 会话，请确认粘贴的是登录后的 Cookie"
                            } else {
                                scope.launch { runCatching { app.store.saveCxCookies(s.cookieHeader) } }
                                cookies = s.cookieHeader
                                loadWithSession(s)
                            }
                        },
                        enabled = pasteText.isNotBlank(),
                    ) { Text("导入并验证") }
                }
                TextButton(onClick = { showPassword = !showPassword }) { Text("改用密码登录") }
                if (showPassword) {
                    OutlinedTextField(
                        value = account, onValueChange = { account = it },
                        label = { Text("手机号") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it },
                        label = { Text("密码") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            loading = true
                            error = null
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val s = cx.login(account, password)
                                    runCatching { app.store.saveCxCookies(s.cookieHeader) }
                                    scope.launch {
                                        cookies = s.cookieHeader
                                        showPassword = false
                                    }
                                    loadWithSession(s)
                                } catch (e: ChaoxingException) {
                                    scope.launch { error = e.message; loading = false }
                                } catch (e: Exception) {
                                    scope.launch { error = "网络错误：${e.message ?: e}"; loading = false }
                                }
                            }
                        },
                        enabled = account.isNotBlank() && password.isNotBlank() && !loading,
                    ) { Text("登录并绑定") }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "凭据仅存本机（加密存储）；只读聚合，不代签不代交",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }

    // 作业详情：把存储会话同步进 WebView CookieManager，官方详情页即为已登录态（只读查看）
    detailUrl?.let { url ->
        session?.let { s ->
            s.cookieHeader.split("; ").forEach { pair ->
                val name = pair.substringBefore('=')
                if (name.isNotBlank()) {
                    CookieManager.getInstance().setCookie("https://i.chaoxing.com", "$pair; Path=/")
                }
            }
            CookieManager.getInstance().flush()
        }
        WorkDetailOverlay(url = url, onClose = { detailUrl = null })
    }

    // WebView 内嵌官方登录页：登录成功瞬间自动捕获 Cookie
    if (showWebView) {
        ChaoxingLoginOverlay(
            onCaptured = { s ->
                scope.launch { runCatching { app.store.saveCxCookies(s.cookieHeader) } }
                cookies = s.cookieHeader
                loadWithSession(s)
            },
            onClose = { showWebView = false },
        )
    }
}

/**
 * 超星官方登录页 WebView 覆盖层。轮询 CookieManager：
 * 出现 _uid + vc3（fanyalogin 成功后写入）即认为登录完成，自动捕获关闭。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ChaoxingLoginOverlay(
    onCaptured: (ChaoxingSession) -> Unit,
    onClose: () -> Unit,
) {
    val captured = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (!captured.value) {
            delay(1200)
            val merged = listOf(
                "https://i.chaoxing.com",
                "https://passport2.chaoxing.com",
                "https://mooc2-ans.chaoxing.com",
            ).mapNotNull { CookieManager.getInstance().getCookie(it) }
                .joinToString("; ")
            val s = ChaoxingSessionImporter.parse(merged)
            if (s != null && merged.contains("vc3=")) {
                captured.value = true
                onCaptured(s)
                return@LaunchedEffect
            }
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("超星登录（成功后自动捕获）", fontSize = 14.sp)
                TextButton(onClick = onClose) { Text("关闭") }
            }
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = WebViewClient() // 重定向留在应用内
                        loadUrl(
                            "https://passport2.chaoxing.com/mlogin?fid=-1&newversion=true" +
                                "&refer=https%3A%2F%2Fi.chaoxing.com",
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun KtpSection() {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    val scope = rememberCoroutineScope()
    val ktp = remember { KetangpaiClient() }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            val savedEmail = app.store.loadKtpEmail()
            val savedPwd = app.store.loadKtpPassword()
            if (savedEmail != null && savedPwd != null) {
                email = savedEmail
                password = savedPwd
                loading = true
                try {
                    token = ktp.login(savedEmail, savedPwd)
                    loaded = true
                } catch (e: KetangpaiException) {
                    error = "${e.message}（请重新绑定）"
                } catch (e: Exception) {
                    error = "网络错误：${e.message ?: e}"
                }
                loading = false
            }
        }
    }

    if (token == null) {
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("绑定课堂派（账号 + 密码）", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("邮箱 / 手机号") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    loading = true
                    error = null
                    scope.launch(Dispatchers.IO) {
                        try {
                            val t = ktp.login(email, password)
                            runCatching { app.store.saveKtpEmail(email, password) }
                            scope.launch { token = t; loaded = true; loading = false }
                        } catch (e: KetangpaiException) {
                            scope.launch { error = e.message; loading = false }
                        } catch (e: Exception) {
                            scope.launch { error = "网络错误：${e.message ?: e}"; loading = false }
                        }
                    }
                }, enabled = !loading && email.isNotBlank() && password.isNotBlank()) {
                    Text("绑定")
                }
            }
        }
    } else {
        CourseListCard(
            platformName = "课堂派",
            courses = emptyList(),
            extraInfo = emptyList(),
            loaded = loaded,
            onUnbind = {
                scope.launch { runCatching { app.store.clearKtpEmail() } }
                token = null
                loaded = false
                error = null
                email = ""; password = ""
            },
        )
        Spacer(Modifier.height(8.dp))
        PlaceholderCard("作业聚合：课堂派作业接口现场实测后接入（token 已就绪）")
    }
    if (loading) {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun CourseListCard(
    platformName: String,
    courses: List<String>,
    extraInfo: List<String>,
    loaded: Boolean,
    onUnbind: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$platformName 已绑定", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(onClick = onUnbind) { Text("解绑") }
        }
        Spacer(Modifier.height(6.dp))
        if (courses.isEmpty() && loaded) {
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        "课程列表接口待现场实测接入（登录态已就绪）",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column {
                courses.forEachIndexed { i, name ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(name, style = MaterialTheme.typography.bodyMedium)
                            extraInfo.getOrNull(i)?.let {
                                Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderCard(text: String) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Box(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 「我的作业」卡：待办在前、已完成在后；截止时间聚合页不提供，不造假数据。 */
@Composable
private fun WorksCard(works: List<CxWork>, loading: Boolean, error: String?, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val todo = works.filter { !it.done }
        val doneCount = works.size - todo.size
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("我的作业", style = MaterialTheme.typography.titleSmall)
            Text(
                "待办 ${todo.size} · 已完成 $doneCount",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (loading) {
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@Column
        }
        error?.let {
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
            return@Column
        }
        if (works.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("暂无作业记录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return@Column
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                (todo + works.filter { it.done }).forEach { w ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(w.taskUrl) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(w.title, fontSize = 14.sp)
                            Text(
                                buildString {
                                    w.courseName.takeIf { it.isNotBlank() }?.let { append("《$it》 ") }
                                    append(w.status.ifBlank { "无状态" })
                                },
                                fontSize = 11.sp,
                                color = if (w.done) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(
                            if (w.done) "" else "详情 >",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}


/**
 * 作业详情覆盖层：加载官方 task 页（会话 Cookie 已同步进 WebView，即为登录态）。
 * 只读查看——页面上的任何提交都是用户在超星官方系统的自主行为，App 不代提交。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WorkDetailOverlay(url: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("作业详情（官方页面）", fontSize = 14.sp)
            TextButton(onClick = onClose) { Text("关闭") }
        }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}