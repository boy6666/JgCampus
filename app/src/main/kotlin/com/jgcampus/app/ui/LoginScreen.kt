package com.jgcampus.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.jgcampus.app.vm.AppViewModel
import com.jgcampus.app.vm.QrFlow

/** 登录页：扫码登录（主） + 账密登录占位（兜底，后续加验证码点击） */
@Composable
fun LoginScreen(vm: AppViewModel) {
    val qr by vm.qr.collectAsState()
    val state by vm.state.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("嘉庚校园", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("综合教务系统 · 扫码登录", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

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

        Spacer(Modifier.height(16.dp))
        when (val s = state) {
            is com.jgcampus.app.vm.UiState.Loading -> CircularProgressIndicator()
            is com.jgcampus.app.vm.UiState.Error -> Text("⚠ ${s.message}")
            is com.jgcampus.app.vm.UiState.Done -> Text(s.info)
            else -> {}
        }
    }
}
