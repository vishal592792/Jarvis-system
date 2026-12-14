package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.jarvis.core.preferences.RetentionWorker
import com.example.jarvis.data.JarvisContainer
import com.example.jarvis.ui.navigation.JarvisApp
import com.example.jarvis.ui.viewmodel.JarvisViewModel

class MainActivity : ComponentActivity() {
    private lateinit var container: JarvisContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = JarvisContainer(applicationContext)
        RetentionWorker.schedule(applicationContext)

        val viewModel = ViewModelProvider(
            this,
            JarvisViewModel.Factory(container)
        )[JarvisViewModel::class.java]

        setContent {
            JarvisApp(viewModel = viewModel)
        }
    }
}
