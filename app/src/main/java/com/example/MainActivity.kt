package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import com.example.data.ai.configureAppCheck
import com.example.di.AppContainer
import com.example.presentation.mvi.StudioViewModel
import com.example.presentation.ui.KathaReelApp
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer
    private lateinit var studioViewModel: StudioViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before any UI or ViewModel
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)
        studioViewModel = ViewModelProvider(
            this,
            appContainer.provideStudioViewModelFactory()
        )[StudioViewModel::class.java]

        setContent {
            KathaReelApp(
                viewModel = studioViewModel,
                onShareVideo = ::shareExportedVideo,
                onOpenVideo = ::openExportedVideo
            )
        }
    }

    private fun shareExportedVideo(filePath: String, projectName: String) {
        val file = File(filePath)
        if (!file.exists()) {
            Toast.makeText(this, "Exported video file not found.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(
            this,
            "${applicationContext.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, projectName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share KathaReel Video"))
    }

    private fun openExportedVideo(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) {
            Toast.makeText(this, "Exported video file not found.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(
            this,
            "${applicationContext.packageName}.fileprovider",
            file
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(viewIntent)
        } catch (_: Exception) {
            shareExportedVideo(filePath, "KathaReel Video")
        }
    }
}
