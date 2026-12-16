package com.omchik.omedge

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        Text("OM EDGE", style = MaterialTheme.typography.headlineLarge)
                        Button({ startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }) { Text("1. Allow display over apps") }
                        Button({
                            val wanted = mutableListOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                            if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
                            requestPermissions(wanted.toTypedArray(), 1)
                        }) { Text("2. Allow calendar and notifications") }
                        Button({
                            if (Settings.canDrawOverlays(this@MainActivity))
                                startForegroundService(Intent(this@MainActivity, EdgeOverlayService::class.java))
                        }) { Text("3. Show edge handle") }
                    }
                }
            }
        }
    }
}
