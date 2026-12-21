/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import com.jgcampus.core.logic.CaptchaPoints
import com.jgcampus.core.net.XyfwException
import com.jgcampus.data.electric.ElectricCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 宿舍用电查询（Phase 9.2，xyfw /home/electric.html）：
 * 余额卡（房间 + 当前余额）+ 时间区间切换 + 明细列表。
 * 数据 6h 低频缓存（ElectricCache）——xyfw「频繁绑定会限登录」；
 * 会话失效（sessionExpired）时展示直登表单（学号+教务密码，密码不落盘）。
 */
private val TYPE_VALUES = listOf("", "1", "2", "3", "4")
private val TYPE_LABELS = listOf("全部", "最近7天", "最近30天", "最近90天", "最近120天")
private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

/** CAS 服务地址（ids 登录成功后带 ticket 回 xyfw 的目标页）。 */
private const val SERVICE = "https://xyfw.xujc.com/home/login/login.html"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElectricScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = remember { JgApplication.deps(ctx) }
    val scope = rememberCoroutineScope()

    var typeIndex by rememberSaveable { mutableIntStateOf(2) } // 默认最近30天
    var cache by remember { mutableStateOf<ElectricCache?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var needLogin by remember { mutableStateOf(false) }
    var xh by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    // CAS 点选验证码（xyfw 登录）
    var captcha by remember { mutableStateOf<com.jgcampus.core.net.XyfwCaptcha?>(null) }
    var captchaLoading by remember { mutableStateOf(false) }
    val captchaPoints = remember { mutableStateListOf<Pair<Float, Float>>() } // 显示 px 坐标
    var capW by remember { mutableIntStateOf(0) }
    var capH by remember { mutableIntStateOf(0) }

    fun loadCaptcha() {
        scope.launch {
            captchaLoading = true
            captchaPoints.clear()
            try {
                captcha = withContext(Dispatchers.IO) { app.xyfw.fetchCasCaptcha(SERVICE) }
            } catch (e: Exception) {
                errorMsg = e.message
            }
            captchaLoading = false
        }
    }

    LaunchedEffect(needLogin) {
        if (needLogin && captcha == null) loadCaptcha()
    }

    /** 查询并落缓存：网络段必须在 IO 线程（XyfwClient 是同步 OkHttp，主线程调 = NetworkOnMainThreadException）。 */
    suspend fun fetchAndCache(type: String) {
        val records = withContext(Dispatchers.IO) { app.xyfw.fetchElectric(type) }
        val fresh = ElectricCache(type, records, System.currentTimeMillis())
        app.store.saveElectricCache(fresh)
        cache = fresh
        needLogin = false
    }

    fun refresh(force: Boolean) {
        val type = TYPE_VALUES[typeIndex]
        scope.launch {
            loading = true
            errorMsg = null
            if (!force) {
                val cached = app.store.loadElectricCache()
                if (cached != null && cached.type == type && ElectricCache.isFresh(cached.fetchedAtEpochMs)) {
                    cache = cached
                    loading = false
                    return@launch
                }
            }
            try {
                fetchAndCache(type)
            } catch (e: XyfwException) {
                if (e.sessionExpired) {
                    // cookie 失效（不一致）→ 有记住的凭据就自动重登刷新 cookie、重试一次；
                    // 没有凭据才亮登录表单（用户拍板 2026-12-20：cookie 本地保留、失效即重登）
                    val creds = runCatching { app.store.loadCredentials() }.getOrNull()
                    if (creds?.password != null) {
                        try {
                            withContext(Dispatchers.IO) { app.xyfw.login(creds.username, creds.password!!) }
                            fetchAndCache(type)
                        } catch (e2: Exception) {
                            needLogin = true
                            errorMsg = e2.message
                        }
                    } else {
                        needLogin = true
                        errorMsg = e.message
                    }
                } else {
                    errorMsg = e.message
                }
            } catch (e: Exception) {
                errorMsg = e.message ?: "查询失败"
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (xh.isEmpty()) {
            xh = runCatching { app.store.loadCredentials()?.username }.getOrNull().orEmpty()
        }
        val cached = app.store.loadElectricCache()
        cache = cached
        if (cached == null || !ElectricCache.isFresh(cached.fetchedAtEpochMs) || cached.type != TYPE_VALUES[typeIndex]) {
            refresh(force = false)
        }
    }

    LaunchedEffect(typeIndex) { refresh(force = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("宿舍用电查询") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (needLogin) {
                Card(colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("xyfw 登录已失效，用教务密码重新绑定", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = xh,
                            onValueChange = { xh = it },
                            label = { Text("学号") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("教务密码") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // CAS 点选验证码（ids.xujc.com，出图 350×200，教务同款）
                        val capBitmap = captcha?.image?.let { bytes ->
                            remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap() }
                        }
                        if (captcha == null || captchaLoading) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(350f / 200f)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator() }
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(350f / 200f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .onSizeChanged { capW = it.width; capH = it.height }
                                    .pointerInput(Unit) {
                                        detectTapGestures { off ->
                                            captchaPoints += off.x to off.y
                                        }
                                    },
                            ) {
                                Image(
                                    capBitmap!!,
                                    "验证码",
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds,
                                )
                                captchaPoints.forEach { (px, py) ->
                                    Box(
                                        Modifier
                                            .offset { IntOffset((px - 14.dp.toPx()).toInt(), (py - 14.dp.toPx()).toInt()) }
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "请依次点击：${captcha?.hint?.replace(",", "")?.toCharArray()?.joinToString(" ")}（已点 ${captchaPoints.size} 个）",
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                                TextButton(onClick = { captchaPoints.clear() }) { Text("重置点选") }
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    errorMsg = null
                                    try {
                                        val imginfo = CaptchaPoints.buildImgInfo(
                                            captchaPoints.map { it.first.toFloat() to it.second.toFloat() },
                                            capW.toFloat(), capH.toFloat(),
                                        )
                                        withContext(Dispatchers.IO) {
                                            app.xyfw.loginCas(xh.trim(), password, imginfo, SERVICE)
                                        }
                                        password = ""
                                        captchaPoints.clear()
                                        refresh(force = true)
                                    } catch (e: XyfwException) {
                                        errorMsg = e.message
                                        captcha = null // 换码重取
                                        captchaPoints.clear()
                                        loadCaptcha()
                                        loading = false
                                    } catch (e: Exception) {
                                        errorMsg = e.message ?: "登录失败"
                                        loading = false
                                    }
                                }
                            },
                            enabled = xh.isNotBlank() && password.isNotBlank() && captchaPoints.isNotEmpty() && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("登录并查询") }
                        Text(
                            "密码不保存；「频繁绑定会限登录」，数据 6 小时内自动复用缓存",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val data = cache
            if (data != null && data.records.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(data.room, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "%.2f".format(data.records.first().balance),
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(" 元", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text(
                            "缴费余额 · 截至 ${data.records.first().date} · 更新于 ${
                                TIME_FMT.format(Instant.ofEpochMilli(data.fetchedAtEpochMs))
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ToolSegmentedChoice(TYPE_LABELS, typeIndex, onSelect = { typeIndex = it })

                Card(colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        data.records.forEachIndexed { i, r ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(r.date, style = MaterialTheme.typography.bodyMedium)
                                Text("用 ${"%.2f".format(r.usageKwh)} 度", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "余 ${"%.2f".format(r.balance)} 元",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            } else if (!needLogin) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            loading -> "查询中…"
                            errorMsg != null -> errorMsg!!
                            else -> "暂无数据"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (loading && (cache != null || needLogin)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(Modifier.padding(8.dp)) }
            }

            errorMsg?.takeIf { needLogin || cache != null }?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
