package de.urlaubsplaner.app.ui
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.urlaubsplaner.app.Config
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.ui.theme.Marke

/** Passwort zurücksetzen: Code per E-Mail anfordern, dann Code + neues Passwort eingeben. */
@Composable
internal fun PasswortDialog(vm: AppVM, vorschlag: String, onClose: () -> Unit) {
    var email by remember { mutableStateOf(vorschlag) }
    var gesendet by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var neu by remember { mutableStateOf("") }
    var neu2 by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Passwort vergessen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    email, { email = it.trim() }, label = { Text("E-Mail-Adresse") }, singleLine = true,
                    enabled = !gesendet,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                if (!gesendet) {
                    Text("Du bekommst eine E-Mail mit einem Code.", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                } else {
                    OutlinedTextField(
                        code, { code = it.filter(Char::isDigit).take(10) }, label = { Text("Code aus der E-Mail") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    OutlinedTextField(
                        neu, { neu = it }, label = { Text("Neues Passwort") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    OutlinedTextField(
                        neu2, { neu2 = it }, label = { Text("Neues Passwort wiederholen") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            }
        },
        confirmButton = {
            if (!gesendet) {
                Button(
                    enabled = email.contains("@") && !vm.laedt,
                    onClick = { vm.passwortVergessen(email) { gesendet = true } }
                ) { Text("Code senden") }
            } else {
                Button(
                    enabled = code.length >= 6 && !vm.laedt,
                    onClick = {
                        when {
                            neu.length < 8 -> vm.meldung = "Das Passwort muss mindestens 8 Zeichen haben."
                            neu != neu2 -> vm.meldung = "Die Passwörter stimmen nicht überein."
                            else -> {
                                vm.passwortZuruecksetzen(email, code, neu)
                                onClose()
                            }
                        }
                    }
                ) { Text("Passwort ändern") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}

@Composable
internal fun BeitretenScreen(vm: AppVM) {
    var code by remember { mutableStateOf("") }
    Formular {
        Logo(90.dp)
        Text("Kein Team", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Du bist gerade in keinem Team. Gib den Team-Code von deinem Chef ein.",
            textAlign = TextAlign.Center, color = Marke.TextLeise
        )
        Karte {
            OutlinedTextField(
                code, { code = it.uppercase().take(20) },
                label = { Text("Team-Code") }, singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 4.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = code.isNotBlank() && !vm.laedt,
                onClick = { vm.codeEinloesen(code) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Beitreten") }
        }
        TextButton(onClick = { vm.neuLaden() }) { Text("Aktualisieren") }
        TextButton(onClick = { vm.abmelden() }) { Text("Abmelden") }
    }
}

@Composable
internal fun DeaktiviertScreen(vm: AppVM) {
    Formular {
        Logo(90.dp)
        Text("Konto gesperrt", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Dein Konto wurde deaktiviert. Bitte wende dich an ${Config.ADMIN_EMAIL}.",
            textAlign = TextAlign.Center, color = Marke.TextLeise
        )
        TextButton(onClick = { vm.neuLaden() }) { Text("Erneut prüfen") }
        TextButton(onClick = { vm.abmelden() }) { Text("Abmelden") }
    }
}


