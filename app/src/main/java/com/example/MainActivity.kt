package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gimp.ui.GimpStudioScreen
import com.example.gimp.viewmodel.GimpViewModel
import com.example.ui.theme.GimpStudioTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      GimpStudioTheme(darkTheme = true) {
        val gimpViewModel: GimpViewModel = viewModel()
        GimpStudioScreen(viewModel = gimpViewModel)
      }
    }
  }
}
