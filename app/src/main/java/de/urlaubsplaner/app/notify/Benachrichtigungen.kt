package de.urlaubsplaner.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.urlaubsplaner.app.MainActivity
import de.urlaubsplaner.app.R

/** Benachrichtigungen mit Ton und Zähler am App-Symbol. */
object Benachrichtigungen {

    const val KANAL = "urlaub_team"
    private const val PREFS = "benachrichtigung"

    fun kanalAnlegen(c: Context) {
        val m = c.getSystemService(NotificationManager::class.java) ?: return
        val kanal = NotificationChannel(KANAL, "Urlaub & Team", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Neue Anträge, Entscheidungen und neue Teammitglieder"
            setShowBadge(true)
            enableVibration(true)
            enableLights(true)
        }
        m.createNotificationChannel(kanal)
    }

    fun erlaubt(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun zeigen(c: Context, titel: String, text: String) {
        if (!erlaubt(c)) return
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val anzahl = prefs.getInt("ungelesen", 0) + 1
        prefs.edit().putInt("ungelesen", anzahl).apply()

        val oeffnen = Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            c, 0, oeffnen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, KANAL)
            .setSmallIcon(R.drawable.ic_benachrichtigung)
            .setColor(0xFF2F6BFF.toInt())
            .setContentTitle(titel)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setNumber(anzahl)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(c).notify(prefs.getInt("naechsteId", 1).also {
                prefs.edit().putInt("naechsteId", it + 1).apply()
            }, n)
        } catch (e: SecurityException) {
            // Erlaubnis wurde inzwischen entzogen
        }
    }

    /** Beim Öffnen der App: Zähler zurücksetzen und Hinweise entfernen. */
    fun gelesen(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("ungelesen", 0).apply()
        NotificationManagerCompat.from(c).cancelAll()
    }

    /** Öffnet die Android-Einstellungen, z. B. um den Ton zu ändern. */
    fun einstellungenOeffnen(c: Context) {
        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }
}


