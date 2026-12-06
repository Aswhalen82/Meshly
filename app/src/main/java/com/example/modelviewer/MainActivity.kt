package com.example.modelviewer

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // URI dari intent "Open with" (ACTION_VIEW), kalau ada.
        val initialUri: Uri? = when (intent?.action) {
            android.content.Intent.ACTION_VIEW -> intent.data
            else -> null
        }

        setContent { ViewerScreen(initialUri = initialUri) }
    }
}
