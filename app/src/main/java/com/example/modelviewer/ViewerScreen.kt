package com.example.modelviewer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sceneview.ModelLoadState
import io.github.sceneview.SceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoadState
import io.github.sceneview.rememberModelLoader

@Composable
fun ViewerScreen(initialUri: Uri?) {
    var modelUri by remember { mutableStateOf(initialUri) }
    var retry by remember { mutableIntStateOf(0) }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            modelUri = it
            retry++
        }
    }

    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    // rememberModelLoadState menerima path asset, content://, file://, atau URL https.
    val loadState = modelUri?.toString()?.let { location ->
        key(retry) { rememberModelLoadState(modelLoader, location) }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    SceneView(
                        modifier = Modifier.fillMaxSize(),
                        engine = engine,
                        modelLoader = modelLoader,
                        // Orbit on drag, zoom on pinch, pan on two fingers: bawaan 4.x.
                    ) {
                        // ModelNode adalah member dari blok ini: TIDAK perlu import.
                        if (loadState is ModelLoadState.Ready) {
                            ModelNode(
                                modelInstance = loadState.instance,
                                scaleToUnits = 1f, // fit model ke kotak 1 meter agar selalu terlihat
                                autoAnimate = true,
                            )
                        }
                    }

                    when (loadState) {
                        is ModelLoadState.Loading -> CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                        )
                        is ModelLoadState.Failed -> Text(
                            text = "Gagal memuat model.",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                        null -> Text(
                            text = "Belum ada model. Tekan tombol di bawah untuk membuka file GLB, STL, atau OBJ.",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        is ModelLoadState.Ready -> Unit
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
