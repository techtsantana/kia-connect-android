package io.github.techtsantana.kiaconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.techtsantana.kiaconnect.ui.PlaceholderScreen
import io.github.techtsantana.kiaconnect.ui.theme.KiaConnectTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KiaConnectTheme {
                PlaceholderScreen()
            }
        }
    }
}
