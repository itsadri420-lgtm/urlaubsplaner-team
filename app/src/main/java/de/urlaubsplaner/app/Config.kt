package de.urlaubsplaner.app

/**
 * Verbindung zum Server (Supabase).
 * Trage hier die "Project URL" und den "Publishable key" aus deinem Supabase-Projekt ein
 * (Supabase -> Project Settings -> API). Dann muss niemand in der App etwas einrichten.
 * Bleiben die Felder leer, fragt die App beim ersten Start danach.
 * Der anon-Key ist kein Geheimnis: Die Daten werden durch die Regeln in der Datenbank geschützt.
 */
object Config {
    const val SUPABASE_URL = "https://rnztoyfcycgmyqkereoz.supabase.co"
    const val SUPABASE_ANON_KEY = "sb_publishable_ptxb6h7y3vRvEpEQep1KHQ_qR8-_D_f"

    /**
     * Firebase für Sofort-Benachrichtigungen (optional). Werte aus der Datei google-services.json:
     * API_KEY = "current_key", APP_ID = "mobilesdk_app_id", PROJECT_ID = "project_id",
     * SENDER_ID = "project_number". Leer lassen = Hintergrund-Prüfung alle ~15 Minuten.
     */
    const val FIREBASE_API_KEY = ""
    const val FIREBASE_APP_ID = ""
    const val FIREBASE_PROJECT_ID = ""
    const val FIREBASE_SENDER_ID = ""

    /** Diese E-Mail wird bei der ersten Registrierung automatisch Admin. */
    const val ADMIN_EMAIL = "itsadri47@gmail.com"
}

