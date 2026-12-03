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

    /** Diese E-Mail wird bei der ersten Registrierung automatisch Admin. */
    const val ADMIN_EMAIL = "itsadri47@gmail.com"
}

