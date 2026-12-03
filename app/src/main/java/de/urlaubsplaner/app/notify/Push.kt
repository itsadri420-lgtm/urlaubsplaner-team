package de.urlaubsplaner.app.notify

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import de.urlaubsplaner.app.Config
import kotlinx.coroutines.tasks.await

/**
 * Sofort-Benachrichtigungen über Firebase Cloud Messaging.
 * Nur aktiv, wenn die Firebase-Werte in Config.kt eingetragen sind – sonst übernimmt die Hintergrund-Prüfung.
 */
object Push {

    private const val PREFS = "benachrichtigung"

    fun konfiguriert(): Boolean =
        Config.FIREBASE_API_KEY.isNotBlank() && Config.FIREBASE_APP_ID.isNotBlank() &&
            Config.FIREBASE_PROJECT_ID.isNotBlank() && Config.FIREBASE_SENDER_ID.isNotBlank()

    /** Firebase starten (einmal beim App-Start). */
    fun starten(c: Context): Boolean {
        if (!konfiguriert()) return false
        return try {
            if (FirebaseApp.getApps(c).isEmpty()) {
                val o = FirebaseOptions.Builder()
                    .setApiKey(Config.FIREBASE_API_KEY)
                    .setApplicationId(Config.FIREBASE_APP_ID)
                    .setProjectId(Config.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(Config.FIREBASE_SENDER_ID)
                    .build()
                FirebaseApp.initializeApp(c, o)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun token(c: Context): String? = if (starten(c)) FirebaseMessaging.getInstance().token.await() else null

    fun registriert(c: Context, token: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("fcm_token", token).putBoolean("push_aktiv", true).apply()
    }

    fun abgemeldet(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("fcm_token").putBoolean("push_aktiv", false).apply()
    }

    fun gespeicherterToken(c: Context): String? =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("fcm_token", null)

    /** Kommen Ereignisse schon per Push? Dann meldet die Hintergrund-Prüfung sie nicht doppelt. */
    fun aktiv(c: Context): Boolean =
        konfiguriert() && c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("push_aktiv", false)
}

/** Empfängt Push-Nachrichten und zeigt sie als Benachrichtigung mit Ton und Zähler. */
class PushDienst : FirebaseMessagingService() {

    override fun onMessageReceived(m: RemoteMessage) {
        val titel = m.data["titel"] ?: m.notification?.title ?: return
        val text = m.data["text"] ?: m.notification?.body ?: ""
        Benachrichtigungen.zeigen(this, titel, text)
    }

    override fun onNewToken(token: String) {
        // Neuer Token: beim nächsten Öffnen der App wird er beim Server angemeldet.
        getSharedPreferences("benachrichtigung", MODE_PRIVATE).edit().putBoolean("push_aktiv", false).apply()
    }
}


