/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、可选内容槽
 * 供工具箱列表页使用等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui.tools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 工具二级页框架：标题栏 + 内容。
 * [content] 为 null 时显示「功能移植中」占位（旧行为）；
 * 传入内容时在标题栏下渲染（工具箱列表页用）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WipScaffold(
    title: String,
    onBack: () -> Unit,
    content: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { inner ->
        if (content == null) {
            Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.Center) {
                Text("「$title」功能移植中，敬请期待后续版本", color = MaterialTheme.colorScheme.outline)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(inner)) { content() }
        }
    }
}
