/*
 * 学习平台聚合（Phase 12）：学习通/课堂派同一「学习」标签页内切换。
 * 只读聚合红线：不代签、不代交作业、不代刷。
 */
package com.jgcampus.ui.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.jgcampus.JgApplication
import com.jgcampus.core.net.cx.CxCourse
import com.jgcampus.core.net.cx.ChaoxingClient
import com.jgcampus.core.net.cx.ChaoxingException
import com.jgcampus.core.net.cx.ChaoxingSession
import com.jgcampus.core.net.ktp.KetangpaiClient
import com.jgcampus.core.net.ktp.KetangpaiException
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.glass.GlassTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 学习 tab：学习通 / 课堂派 聚合（同一标签页内切换，规格 v1.1 §2.11）。
 * 凭据绑定后存本机 EncryptedSharedPreferences；会话过期引导重新绑定。
 * 作业待办聚合为 Phase 12.5（接口现场实测后接入），此处先留占位卡。
 */
@Composable
fun LearnScreen(onLogout: () -> Unit = {}) {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    val scope = rememberCoroutineScope()
    var platform by remember { mutableStateOf("cx") } // cx=学习通 / ktp=课堂派

    ScreenScaffold {
        Column(Modifier.fillMaxSize()) {
            GlassTopBar(title = "学习")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = platform == "cx",
                    onClick = { platform = "cx" },
                    label = { Text("学习通") },
                )
                FilterChip(
                    selected = platform == "ktp",
                    onClick = { platform = "ktp" },
                    label = { Text("课堂派") },
                )
            }
            when (platform) {
                "cx" -> CxSection(app = app, scope = scope)
                else -> KtpSection(app = app, scope = scope)
            }
        }
    }
}

@Composable
private fun CxSection(app: JgApplication, scope: kotlinx.coroutines.CoroutineScope) {
    val cx = remember { ChaoxingClient() }
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var session by remember { mutableStateOf<ChaoxingSession?>(null) }
    var courses by remember { mutableStateOf<List<CxCourse>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    // 已绑定：自动用存好的凭据登录
    LaunchedEffect(Unit) {
        runCatching {
            val savedAccount = app.store.loadCxAccount()
            val savedPwd = app.store.loadCxPassword()
            if (savedAccount != null && savedPwd != null) {
                account = savedAccount
                password = savedPwd
                loading = true
                try {
                    val s = cx.login(savedAccount, savedPwd)
                    session = s
                    courses = cx.getCourses(s)
                    loaded = true
                } catch (e: ChaoxingException) {
                    error = "${e.message}（请重新绑定）"
                } catch (e: Exception) {
                    error = "网络错误：${e.message ?: e}"
                }
                loading = false
            }
        }
    }

    if (session == null) {
        LoginCard(
            title = "绑定学习通（手机号 + 密码）",
            accountLabel = "手机号",
            account = account, onAccount = { account = it },
            password = password, onPassword = { password = it },
            loading = loading, error = error,
            onBind = {
                loading = true
                error = null
                scope.launch(Dispatchers.IO) {
                    try {
                        val s = cx.login(account, password)
                        courses = cx.getCourses(s)
                        scope.launch { session = s; loaded = true; loading = false }
                        runCatching { app.store.saveCxAccount(account, password) }
                    } catch (e: ChaoxingException) {
                        scope.launch { error = e.message; loading = false }
                    } catch (e: Exception) {
                        scope.launch { error = "网络错误：${e.message ?: e}"; loading = false }
                    }
                }
            },
        )
    } else {
        CourseListCard(
            platformName = "学习通",
            courses = courses.map { "${it.name}" },
            extraInfo = courses.map { "课程班 ${it.clazzId}" },
            loaded = loaded,
            onUnbind = {
                scope.launch { runCatching { app.store.clearCxAccount() } }
                session = null
                courses = emptyList()
                loaded = false
                error = null
                account = ""; password = ""
            },
        )
        Spacer(Modifier.height(8.dp))
        // Phase 12.5：作业待办聚合（接口现场实测后接入）
        PlaceholderCard("作业待办聚合：登录打通后现场实测作业接口，随后接入")
    }
    if (loading) {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun KtpSection(app: JgApplication, scope: kotlinx.coroutines.CoroutineScope) {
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
        LoginCard(
            title = "绑定课堂派（账号 + 密码）",
            accountLabel = "邮箱 / 手机号",
            account = email, onAccount = { email = it },
            password = password, onPassword = { password = it },
            loading = loading, error = error,
            onBind = {
                loading = true
                error = null
                scope.launch(Dispatchers.IO) {
                    try {
                        val t = ktp.login(email, password)
                        scope.launch { token = t; loaded = true; loading = false }
                        runCatching { app.store.saveKtpEmail(email, password) }
                    } catch (e: KetangpaiException) {
                        scope.launch { error = e.message; loading = false }
                    } catch (e: Exception) {
                        scope.launch { error = "网络错误：${e.message ?: e}"; loading = false }
                    }
                }
            },
        )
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
private fun LoginCard(
    title: String,
    accountLabel: String,
    account: String,
    onAccount: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    loading: Boolean,
    error: String?,
    onBind: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = account, onValueChange = onAccount,
                label = { Text(accountLabel) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password, onValueChange = onPassword,
                label = { Text("密码") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onBind, enabled = !loading && account.isNotBlank() && password.isNotBlank()) {
                Text("绑定")
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "凭据仅存本机（加密存储）；只读聚合，不代签不代交",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            LazyColumn {
                items(courses.size) { i ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(courses[i], style = MaterialTheme.typography.bodyMedium)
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
