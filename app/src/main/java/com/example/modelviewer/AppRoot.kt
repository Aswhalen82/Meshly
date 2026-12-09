package com.example.modelviewer

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val AppBg = Color(0xFF0B1220)
private val AppSurface = Color(0xFF111A2C)
private val AppNavBar = Color(0xFF0D1524)

/**
 * Akar aplikasi: dua mode dengan navigasi bawah.
 * Lihat = viewer GLB/glTF (perilaku lama), Rakit = bikin objek 3D dan ekspor GLB.
 */
@Composable
fun MeshlyApp(initialUri: Uri?) {
    var mode by rememberSaveable { mutableStateOf(0) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = AppBg,
            surface = AppSurface
        )
    ) {
        Scaffold(
            containerColor = AppBg,
            bottomBar = {
                NavigationBar(containerColor = AppNavBar) {
                    NavigationBarItem(
                        selected = mode == 0,
                        onClick = { mode = 0 },
                        icon = { Text("Lihat", fontWeight = FontWeight.Bold) },
                        label = { Text("Viewer") }
                    )
                    NavigationBarItem(
                        selected = mode == 1,
                        onClick = { mode = 1 },
                        icon = { Text("Bikin", fontWeight = FontWeight.Bold) },
                        label = { Text("Rakit") }
                    )
                }
            }
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (mode) {
                    0 -> ViewerScreen(initialUri = initialUri)
                    else -> BuilderScreen()
                }
            }
        }
    }
}
