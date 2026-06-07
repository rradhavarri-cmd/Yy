package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.LearnLensApp
import com.example.ui.theme.LearnLensTheme
import com.example.ui.viewmodel.LearnLensViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LearnLensTheme {
                val viewModel: LearnLensViewModel = viewModel()
                LearnLensApp(viewModel = viewModel)
            }
        }
    }
}
