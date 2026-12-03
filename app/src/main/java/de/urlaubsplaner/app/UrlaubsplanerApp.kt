package de.urlaubsplaner.app

import android.app.Application
import de.urlaubsplaner.app.notify.Benachrichtigungen
import de.urlaubsplaner.app.notify.Push

class UrlaubsplanerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Benachrichtigungen.kanalAnlegen(this)
        Push.starten(this)
    }
}


