package com.antispoiler.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.antispoiler.app.settings.SettingsStore
import com.antispoiler.app.ui.MainScreen
import com.antispoiler.app.ui.theme.AntispoilerTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { AntispoilerTheme(dynamicColor = true) { MainScreen(SettingsStore.get(this)) } }
  }
}
