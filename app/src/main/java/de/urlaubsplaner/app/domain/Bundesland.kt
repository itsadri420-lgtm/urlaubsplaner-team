package de.urlaubsplaner.app.domain

/** Die 16 Bundesländer mit Kürzel und Anzeigename. */
enum class Bundesland(val kuerzel: String, val anzeige: String) {
    BW("BW", "Baden-Württemberg"),
    BY("BY", "Bayern"),
    BE("BE", "Berlin"),
    BB("BB", "Brandenburg"),
    HB("HB", "Bremen"),
    HH("HH", "Hamburg"),
    HE("HE", "Hessen"),
    MV("MV", "Mecklenburg-Vorpommern"),
    NI("NI", "Niedersachsen"),
    NW("NW", "Nordrhein-Westfalen"),
    RP("RP", "Rheinland-Pfalz"),
    SL("SL", "Saarland"),
    SN("SN", "Sachsen"),
    ST("ST", "Sachsen-Anhalt"),
    SH("SH", "Schleswig-Holstein"),
    TH("TH", "Thüringen");

    companion object {
        fun vonKuerzel(kuerzel: String?): Bundesland =
            values().firstOrNull { it.kuerzel == kuerzel } ?: BW
    }
}

