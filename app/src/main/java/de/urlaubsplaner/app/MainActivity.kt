package de.urlaubsplaner.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import de.urlaubsplaner.app.notify.Benachrichtigungen
import de.urlaubsplaner.app.notify.PruefWorker
import de.urlaubsplaner.app.ui.Wurzel
import de.urlaubsplaner.app.ui.theme.UrlaubsplanerTheme

class MainActivity : ComponentActivity() {

    private val erlaubnis = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Benachrichtigungen.kanalAnlegen(this)
        PruefWorker.planen(this)
        if (Build.VERSION.SDK_INT >= 33 && !Benachrichtigungen.erlaubt(this)) {
            erlaubnis.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            UrlaubsplanerTheme {
                Surface(Modifier.fillMaxSize()) {
                    Wurzel()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Benachrichtigungen.gelesen(this)
        PruefWorker.gesehen(this)
    }
}

