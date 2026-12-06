package com.example.modelviewer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sceneview.SceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.loaders.*
import io.github.sceneview.node.*
import io.github.sceneview.model.*

@Composable
fun ViewerScreen(initialUri: Uri?) {
    var modelUri by remember { mutableStateOf(initialUri) }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { modelUri = it }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                val engine = rememberEngine()
                val modelLoader = rememberModelLoader(engine)

                Box(modifier = Modifier.weight(1f)) {
                    SceneView(
                        modifier = Modifier.fillMaxSize(),
                        engine = engine,
                        modelLoader = modelLoader,
                        cameraManipulator = rememberCameraManipulator(), // orbit, pinch zoom, pan
                    ) {
                        modelUri?.toString()?.let { uri ->
                            rememberModelInstance(modelLoader, uri)?.let { model ->
                                ModelNode(
                                    modelInstance = model,
                                    scaleToUnits = 2.0f, // auto-scale agar model pas di layar
                                    autoAnimate = true,
                                )
                            }
                        }
                    }

                    if (modelUri == null) {
                        Text(
                            text = "Belum ada model. Tekan tombol di bawah untuk membuka file GLB, STL, atau OBJ.",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }

                Button(
                    onClick = {
                        openDocument.launch(
                            arrayOf(
                                "model/gltf-binary",
                                "model/gltf+json",
                                "model/stl",
                                "model/obj",
                                "application/octet-stream",
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Text(if (modelUri == null) "BUKA FILE 3D" else "GANTI FILE")
                }
            }
        }
    }
}
