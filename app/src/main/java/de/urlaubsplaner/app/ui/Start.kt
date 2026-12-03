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
    Hintergrund {
        Crossfade(targetState = vm.phase, animationSpec = tween(450), label = "phase") { ph ->
            when (ph) {
                Phase.LADEN -> LadenScreen(vm)
                Phase.LOGIN -> LoginScreen(vm)
                Phase.BEITRETEN -> BeitretenScreen(vm)
                Phase.DEAKTIVIERT -> DeaktiviertScreen(vm)
                Phase.APP -> HauptScreen(vm)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }
}

@Composable
private fun Formular(inhalt: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        inhalt()
    }
}

@Composable
private fun LadenScreen(vm: AppVM) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Logo(110.dp)
            if (!vm.laedt) {
                Text("Verbindung fehlgeschlagen")
                Button(onClick = { vm.start() }) { Text("Erneut versuchen") }
            }
        }
    }
}

@Composable
private fun LoginScreen(vm: AppVM) {
    var registrieren by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var vergessen by remember { mutableStateOf(false) }
    val istAdminMail = email.trim().equals(Config.ADMIN_EMAIL, ignoreCase = true)

    Formular {
        Erscheinen(0) { Logo(104.dp) }
        Erscheinen(1) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Urlaubsplaner", style = MaterialTheme.typography.headlineLarge)
                Text("Urlaub. Team. Überblick.", color = Marke.TextLeise)
            }
        }
        Erscheinen(2) {
            Karte {
                TabRow(selectedTabIndex = if (registrieren) 1 else 0, containerColor = Color.Transparent) {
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
                    if (!istAdminMail) {
                        OutlinedTextField(
                            code, { code = it.uppercase().take(20) },
                            label = { Text("Chef- oder Team-Code") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Button(
                    enabled = !vm.laedt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    onClick = {
                        when {
                            email.isBlank() || pw.isBlank() -> vm.meldung = "Bitte E-Mail und Passwort eingeben."
                            !email.contains("@") -> vm.meldung = "Bitte eine gültige E-Mail-Adresse eingeben."
                            registrieren && name.isBlank() -> vm.meldung = "Bitte deinen Namen eingeben."
                            registrieren && pw.length < 8 -> vm.meldung = "Das Passwort muss mindestens 8 Zeichen haben."
                            registrieren && pw != pw2 -> vm.meldung = "Die Passwörter stimmen nicht überein."
                            registrieren && !istAdminMail && code.isBlank() -> vm.meldung = "Bitte den Code von deinem Chef eingeben."
                            registrieren -> vm.registrieren(name, email, pw, code)
                            else -> vm.anmelden(email, pw)
                        }
                    }
                ) {
                    if (vm.laedt) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text(if (registrieren) "Konto erstellen" else "Anmelden", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Erscheinen(3) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!registrieren) TextButton(onClick = { vergessen = true }) { Text("Passwort vergessen?") }
                Text(
                    if (registrieren) "Mitarbeiter bekommen den Team-Code von ihrem Chef. Chefs bekommen ihren Code vom Admin."
                    else "Du bleibst angemeldet, bis du dich abmeldest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Marke.TextLeise,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
    if (vergessen) PasswortDialog(vm, email, onClose = { vergessen = false })
}

/** Passwort zurücksetzen: Code per E-Mail anfordern, dann Code + neues Passwort eingeben. */
@Composable
private fun PasswortDialog(vm: AppVM, vorschlag: String, onClose: () -> Unit) {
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
private fun BeitretenScreen(vm: AppVM) {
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
private fun DeaktiviertScreen(vm: AppVM) {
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

// ------------------------------------------------------------ Hauptbereich

enum class Bereich(val titel: String, val icon: ImageVector) {
    START("Start", Icons.Default.Home),
    TEAM("Team", Icons.Default.Face),
    ADMIN("Admin", Icons.Default.Settings),
    ANTRAEGE("Anträge", Icons.Default.List),
    KALENDER("Kalender", Icons.Default.DateRange),
    PROFIL("Profil", Icons.Default.Person)
}

/** Eine Seite, die über dem Hauptbereich geöffnet wird. */
sealed class Ansicht {
    data class Formular(val antrag: Antrag?, val fuerId: String?) : Ansicht()
    data class GruppeSeite(val id: Long) : Ansicht()
    data class Person(val id: String) : Ansicht()
    data class Chef(val id: String) : Ansicht()
}

/** Navigation für Unterseiten. */
class Navi(val oeffnen: (Ansicht) -> Unit, val zurueck: () -> Unit, val pdf: (Antrag) -> Unit)

@Composable
private fun HauptScreen(vm: AppVM) {
    val p = vm.profil ?: return
    var stapel by remember { mutableStateOf(listOf<Ansicht>()) }
    var pdfZiel by remember { mutableStateOf<Antrag?>(null) }
    val navi = remember {
        Navi(
            oeffnen = { stapel = stapel + it },
            zurueck = { stapel = stapel.dropLast(1) },
            pdf = { pdfZiel = it }
        )
    }
    val oben = stapel.lastOrNull()
    BackHandler(enabled = oben != null) { stapel = stapel.dropLast(1) }

    AnimatedContent(
        targetState = oben,
        transitionSpec = {
            (slideInHorizontally(tween(320)) { it / 4 } + fadeIn(tween(320))) togetherWith fadeOut(tween(180))
        },
        label = "ansicht"
    ) { ziel ->
        when (ziel) {
            null -> Tabs(vm, navi)
            is Ansicht.Formular -> {
                val fuer = ziel.fuerId?.let { vm.profilVon(it) } ?: p
                AntragFormular(vm, ziel.antrag, fuer, onFertig = navi.zurueck)
            }
            is Ansicht.GruppeSeite -> GruppeScreen(vm, ziel.id, navi)
            is Ansicht.Person -> PersonScreen(vm, ziel.id, navi)
            is Ansicht.Chef -> ChefScreen(vm, ziel.id, navi)
        }
    }
    if (vm.laedt) {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Marke.Gelb, trackColor = Color.Transparent)
    }
    val z = pdfZiel
    if (z != null) PdfDialog(vm, z, onClose = { pdfZiel = null })
}

@Composable
private fun Tabs(vm: AppVM, navi: Navi) {
    val p = vm.profil ?: return
    val bereiche = when {
        p.istAdmin -> listOf(Bereich.START, Bereich.ADMIN, Bereich.ANTRAEGE, Bereich.KALENDER, Bereich.PROFIL)
        p.istChef -> listOf(Bereich.START, Bereich.TEAM, Bereich.ANTRAEGE, Bereich.KALENDER, Bereich.PROFIL)
        else -> listOf(Bereich.START, Bereich.ANTRAEGE, Bereich.KALENDER, Bereich.TEAM, Bereich.PROFIL)
    }
    var bereich by rememberSaveable { mutableStateOf(Bereich.START) }
    if (bereich !in bereiche) bereich = Bereich.START
    val offen = vm.verwalteteAntraege.count { it.status == AntragStatus.BEANTRAGT }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = Marke.Navy2.copy(alpha = 0.96f)) {
                bereiche.forEach { b ->
                    NavigationBarItem(
                        selected = bereich == b,
                        onClick = { bereich = b },
                        icon = {
                            Box {
                                Icon(b.icon, contentDescription = null)
                                if ((b == Bereich.TEAM || b == Bereich.ADMIN) && offen > 0) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Marke.Rot)
                                    )
                                }
                            }
                        },
                        label = { Text(b.titel) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Marke.Navy,
                            indicatorColor = Marke.Gelb,
                            selectedTextColor = Marke.Gelb
                        )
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
            AnimatedContent(
                targetState = bereich,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 18 }) togetherWith fadeOut(tween(160))
                },
                label = "bereich"
            ) { b ->
                when (b) {
                    Bereich.START -> Dashboard(
                        vm, navi,
                        onTeam = { bereich = if (p.istAdmin) Bereich.ADMIN else Bereich.TEAM },
                        onAntraege = { bereich = Bereich.ANTRAEGE }
                    )
                    Bereich.TEAM -> if (p.istChef) TeamChefBereich(vm, p.id, navi) else TeamMitarbeiterBereich(vm)
                    Bereich.ADMIN -> AdminBereich(vm, navi)
                    Bereich.ANTRAEGE -> AntragsListe(vm, navi)
                    Bereich.KALENDER -> Kalender(vm)
                    Bereich.PROFIL -> ProfilScreen(vm)
                }
            }
        }
    }
}

