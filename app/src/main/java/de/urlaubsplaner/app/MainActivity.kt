package de.urlaubsplaner.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import de.urlaubsplaner.app.ui.Wurzel
import de.urlaubsplaner.app.ui.theme.UrlaubsplanerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UrlaubsplanerTheme {
                Surface(Modifier.fillMaxSize()) {
                    Wurzel()
                }
            }
        }
    }
}

