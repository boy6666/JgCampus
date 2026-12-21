/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.app.vm.AppViewModel
import com.jgcampus.app.vm.PwFlow
import com.jgcampus.app.vm.QrFlow
import com.jgcampus.core.logic.CaptchaPoints
import com.jgcampus.data.pref.SettingsStore
import kotlinx.coroutines.launch

/** 登录页：扫码登录（主） + 账密登录兜底（点击式验证码，规格 v1.1 Phase 3.5） */
@Composable
fun LoginScreen(vm: AppViewModel, store: SettingsStore) {
    val qr by vm.qr.collectAsState()
    val state by vm.state.collectAsState()
    var mode by rememberSaveable { mutableStateOf("qr") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("嘉庚校园", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(if (mode == "qr") "综合教务系统 · 扫码登录" else "综合教务系统 · 账号密码登录",
            style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))

        if (mode == "qr") {
            QrSection(vm, qr, onSwitch = { mode = "password" })
        } else {
            PasswordSection(vm, store, onSwitchQr = { mode = "qr" })
        }

        Spacer(Modifier.height(16.dp))
        when (val s = state) {
            is com.jgcampus.app.vm.UiState.Loading -> CircularProgressIndicator()
            is com.jgcampus.app.vm.UiState.Error -> Text("⚠ ${s.message}")
            is com.jgcampus.app.vm.UiState.Done -> Text(s.info)
            else -> {}
        }
    }
}

@Composable
private fun QrSection(vm: AppViewModel, qr: QrFlow, onSwitch: () -> Unit) {
    when (val q = qr) {
        is QrFlow.Waiting -> {
            Image(q.qrPng.asImageBitmap(), "二维码", Modifier.size(260.dp))
            Spacer(Modifier.height(12.dp))
            Text("请用微信扫码（需已认证嘉庚微服务）")
            Spacer(Modifier.height(4.dp))
            // 倒计时从拿到 ticket 链接起算，到期自动换新码
            Text(
                "${q.secondsLeft}s 后自动刷新",
                style = MaterialTheme.typography.bodySmall,
                color = if (q.secondsLeft <= 10) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        is QrFlow.Failed -> {
            Text(q.msg, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.startQrLogin() }) { Text("重新获取二维码") }
        }
        QrFlow.Confirming -> CircularProgressIndicator()
        QrFlow.Idle -> {
            Button(onClick = { vm.startQrLogin() }, modifier = Modifier.fillMaxWidth()) {
                Text("微信扫码登录")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    TextButton(onClick = onSwitch) { Text("改用账号密码登录") }
}

@Composable
private fun PasswordSection(vm: AppViewModel, store: SettingsStore, onSwitchQr: () -> Unit) {
    val pw by vm.password.flow.collectAsState()
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var rememberPw by rememberSaveable { mutableStateOf(false) }
    val points = remember { mutableStateListOf<Pair<Float, Float>>() }

    // 预填：开关开着且有存过的凭据；首次进入自动取验证码
    LaunchedEffect(Unit) {
        runCatching {
            rememberPw = store.loadRememberPassword()
            if (rememberPw) store.loadCredentials()?.let {
                username = it.username
                password = it.password ?: ""
            }
        }
        if (vm.password.flow.value is PwFlow.Idle) vm.password.fetchCaptcha()
    }

    when (val p = pw) {
        is PwFlow.CaptchaReady -> {
            val bitmap = remember(p.image) { BitmapFactory.decodeByteArray(p.image, 0, p.image.size) }
            // 显示 300dp 宽、按 350×200 原始比例；点击坐标记录 dp 值，提交时换算回原始坐标系
            val imgW = 300.dp
            val imgH = imgW * 200 / 350
            val density = LocalDensity.current

            OutlinedTextField(
                value = username, onValueChange = { username = it },
                label = { Text("学号") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text("密码") }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            Box(
                Modifier
                    .width(imgW)
                    .height(imgH)
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            with(density) { points += off.x.toDp().value to off.y.toDp().value }
                        }
                    },
            ) {
                Image(
                    bitmap.asImageBitmap(), "验证码",
                    Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                )
                // 已点位置画圆点标记
                points.forEach { (x, y) ->
                    Box(
                        Modifier
                            .offset { androidx.compose.ui.unit.IntOffset((x.dp.toPx() - 14).toInt(), (y.dp.toPx() - 14).toInt()) }
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("请依次点击：${p.hint.replace(",", "").toCharArray().joinToString(" ")}（已点 ${points.size} 个）", fontSize = 13.sp)
            TextButton(onClick = { points.clear() }) { Text("重置点选") }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    vm.password.submit(username, password, CaptchaPoints.buildImgInfo(points.toList(), imgW.value, imgH.value))
                },
                enabled = username.isNotBlank() && password.isNotBlank() && points.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("登录") }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = rememberPw, onCheckedChange = { rememberPw = it })
                Spacer(Modifier.width(8.dp))
                Text("记住密码（下次免输入，不会自动登录）", fontSize = 12.sp)
            }
        }
        is PwFlow.Failed -> {
            Text(p.msg, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                points.clear()
                vm.password.fetchCaptcha()
            }) { Text("换新码重试") }
        }
        PwFlow.LoadingCaptcha, PwFlow.Submitting -> CircularProgressIndicator()
        PwFlow.Idle -> {}
        PwFlow.Success -> {}
    }

    // 成功：按开关决定是否保存/清除凭据，然后翻转全局状态进门
    LaunchedEffect(pw) {
        if (pw is PwFlow.Success) {
            runCatching {
                store.saveRememberPassword(rememberPw)
                if (rememberPw) store.saveCredentials(username, password) else store.clearCredentials()
            }
            vm.notifyLoginSuccess()
        }
    }

    Spacer(Modifier.height(12.dp))
    TextButton(onClick = {
        vm.password.reset()
        onSwitchQr()
    }) { Text("改用微信扫码登录") }
}
