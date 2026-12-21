/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.jgcampus.ui.AppRoot
import com.jgcampus.ui.theme.GmuViewAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GmuViewAppTheme {
                AppRoot()
            }
        }
    }
}
