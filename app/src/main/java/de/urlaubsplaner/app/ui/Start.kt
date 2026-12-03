package de.urlaubsplaner.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.urlaubsplaner.app.Config
import de.urlaubsplaner.app.domain.Antrag

@Composable
fun Wurzel(vm: AppVM = viewModel()) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.meldung) {
        val m = vm.meldung
        if (m != null) {
            snackbar.showSnackbar(m)
            vm.meldung = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        when (vm.phase) {
            Phase.LADEN -> LadenScreen(vm)
            Phase.KONFIG -> KonfigScreen(vm)
            Phase.LOGIN -> LoginScreen(vm)
            Phase.WARTEN -> WartenScreen(vm)
            Phase.DEAKTIVIERT -> DeaktiviertScreen(vm)
            Phase.APP -> HauptScreen(vm)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}

@Composable
private fun Formular(inhalt: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        inhalt()
    }
}

@Composable
private fun LadenScreen(vm: AppVM) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (vm.laedt) {
            CircularProgressIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Verbindung fehlgeschlagen")
                Button(onClick = { vm.start() }) { Text("Erneut versuchen") }
                if (!vm.serverFestEingetragen) {
                    TextButton(onClick = { vm.serverAendern() }) { Text("Server-Daten ändern") }
                }
            }
        }
    }
}

@Composable
private fun KonfigScreen(vm: AppVM) {
    var url by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    Formular {
        Text("Server einrichten", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Trage die Project URL und den anon public key aus deinem Supabase-Projekt ein " +
                "(Supabase → Project Settings → API). Das ist nur einmal nötig."
        )
        OutlinedTextField(
            url, { url = it }, label = { Text("Project URL (https://…supabase.co)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            key, { key = it }, label = { Text("anon public key") },
            maxLines = 4, modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.konfigurieren(url, key) }, modifier = Modifier.fillMaxWidth()) { Text("Speichern") }
    }
}

@Composable
private fun LoginScreen(vm: AppVM) {
    var registrieren by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    Formular {
        Text(
            "Urlaubsplaner", style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
        )
        Text("Urlaub planen, beantragen und im Blick behalten.")
        TabRow(selectedTabIndex = if (registrieren) 1 else 0) {
            Tab(selected = !registrieren, onClick = { registrieren = false }, text = { Text("Anmelden") })
            Tab(selected = registrieren, onClick = { registrieren = true }, text = { Text("Registrieren") })
        }
        if (registrieren) {
            OutlinedTextField(
                name, { name = it }, label = { Text("Vor- und Nachname") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            email, { email = it.trim() }, label = { Text("E-Mail-Adresse") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            pw, { pw = it }, label = { Text("Passwort") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        if (registrieren) {
            OutlinedTextField(
                pw2, { pw2 = it }, label = { Text("Passwort wiederholen") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(
            enabled = !vm.laedt,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                when {
                    email.isBlank() || pw.isBlank() -> vm.meldung = "Bitte E-Mail und Passwort eingeben."
                    !email.contains("@") -> vm.meldung = "Bitte eine gültige E-Mail-Adresse eingeben."
                    registrieren && name.isBlank() -> vm.meldung = "Bitte deinen Namen eingeben."
                    registrieren && pw.length < 8 -> vm.meldung = "Das Passwort muss mindestens 8 Zeichen haben."
                    registrieren && pw != pw2 -> vm.meldung = "Die Passwörter stimmen nicht überein."
                    registrieren -> vm.registrieren(name, email, pw)
                    else -> vm.anmelden(email, pw)
                }
            }
        ) {
            if (vm.laedt) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (registrieren) "Konto anlegen" else "Anmelden")
            }
        }
        if (registrieren) {
            Hinweis(
                "Nach der Registrierung prüft der Admin deine Anfrage und schickt dir einen " +
                    "6-stelligen Freischalt-Code. Den gibst du danach hier in der App ein."
            )
        } else {
            Text(
                "Passwort vergessen? Melde dich beim Admin.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (!vm.serverFestEingetragen) {
            TextButton(onClick = { vm.serverAendern() }) { Text("Server-Daten ändern") }
        }
    }
}

@Composable
private fun WartenScreen(vm: AppVM) {
    val p = vm.profil
    val c = LocalContext.current
    var code by remember { mutableStateOf("") }
    Formular {
        Text("Fast geschafft", style = MaterialTheme.typography.headlineMedium)
        Text("Angemeldet als ${p?.email ?: ""}")
        if (p?.status == "freigegeben") {
            Hinweis("Der Admin hat dich freigegeben. Gib jetzt den 6-stelligen Code ein, den du bekommen hast.")
        } else {
            Hinweis(
                "Dein Konto wartet auf Freigabe durch den Admin. Sobald er dich freigibt, " +
                    "bekommst du einen 6-stelligen Code. Du kannst ihn unten benachrichtigen."
            )
        }
        OutlinedTextField(
            code, { code = it.filter(Char::isDigit).take(6) },
            label = { Text("6-stelliger Code") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 6.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = code.length == 6 && !vm.laedt,
            onClick = { vm.codeEinloesen(code) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Freischalten") }
        OutlinedButton(
            onClick = {
                mailSchreiben(
                    c, Config.ADMIN_EMAIL, "Freigabe Urlaubsplaner",
                    "Hallo,\n\nich habe mich im Urlaubsplaner registriert und bitte um Freigabe.\n\n" +
                        "Name: ${p?.name ?: ""}\nE-Mail: ${p?.email ?: ""}\n\nDanke!"
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Admin per E-Mail benachrichtigen") }
        TextButton(onClick = { vm.neuLaden() }) { Text("Status aktualisieren") }
        TextButton(onClick = { vm.abmelden() }) { Text("Abmelden") }
    }
}

@Composable
private fun DeaktiviertScreen(vm: AppVM) {
    Formular {
        Text("Konto deaktiviert", style = MaterialTheme.typography.headlineMedium)
        Text("Dein Konto wurde vom Admin deaktiviert. Bitte wende dich an ${Config.ADMIN_EMAIL}.")
        TextButton(onClick = { vm.neuLaden() }) { Text("Erneut prüfen") }
        TextButton(onClick = { vm.abmelden() }) { Text("Abmelden") }
    }
}

enum class Bereich(val titel: String, val icon: ImageVector) {
    START("Start", Icons.Default.Home),
    ANTRAEGE("Anträge", Icons.Default.List),
    KALENDER("Kalender", Icons.Default.DateRange),
    ADMIN("Admin", Icons.Default.Settings),
    PROFIL("Profil", Icons.Default.Person)
}

private class FormularZiel(val antrag: Antrag?)

@Composable
private fun HauptScreen(vm: AppVM) {
    val p = vm.profil ?: return
    var bereich by rememberSaveable { mutableStateOf(Bereich.START) }
    var formular by remember { mutableStateOf<FormularZiel?>(null) }
    var pdfZiel by remember { mutableStateOf<Antrag?>(null) }

    val f = formular
    if (f != null) {
        BackHandler { formular = null }
        AntragFormular(vm, f.antrag, onFertig = { formular = null })
        return
    }
    if (bereich == Bereich.ADMIN && !p.istAdmin) bereich = Bereich.START

    Scaffold(
        bottomBar = {
            NavigationBar {
                Bereich.values().filter { it != Bereich.ADMIN || p.istAdmin }.forEach { b ->
                    NavigationBarItem(
                        selected = bereich == b,
                        onClick = { bereich = b },
                        icon = { Icon(b.icon, contentDescription = null) },
                        label = { Text(b.titel) }
                    )
                }
            }
        }
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize()
        ) {
            when (bereich) {
                Bereich.START -> Dashboard(
                    vm,
                    onNeu = { formular = FormularZiel(null) },
                    onAdmin = { bereich = Bereich.ADMIN },
                    onAntraege = { bereich = Bereich.ANTRAEGE }
                )
                Bereich.ANTRAEGE -> AntragsListe(
                    vm,
                    onNeu = { formular = FormularZiel(null) },
                    onBearbeiten = { formular = FormularZiel(it) },
                    onPdf = { pdfZiel = it }
                )
                Bereich.KALENDER -> Kalender(vm)
                Bereich.ADMIN -> AdminBereich(vm, onPdf = { pdfZiel = it })
                Bereich.PROFIL -> ProfilScreen(vm)
            }
            if (vm.laedt) {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                )
            }
        }
    }
    val z = pdfZiel
    if (z != null) PdfDialog(vm, z, onClose = { pdfZiel = null })
}


