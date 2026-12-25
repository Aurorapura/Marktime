package com.marktime

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.marktime.ui.MarktimeApp

/** Hosts the Marktime Compose workspace. The window theme stays dark to avoid a launch flash. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { MarktimeApp() }
    }
}
