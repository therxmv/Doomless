package com.therxmv.doomless

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.therxmv.doomless.settings.SettingsStore
import com.therxmv.doomless.ui.MainScreen
import com.therxmv.doomless.ui.theme.AntispoilerTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { AntispoilerTheme(dynamicColor = true) { MainScreen(SettingsStore.get(this)) } }
  }
}
