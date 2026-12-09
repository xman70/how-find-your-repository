package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage

/**
 * Words that are never suggested: a short, hand-made list of strong profanity and slurs, which
 * the subtitle-based word lists rank highly (docs/LEXICON_LICENCES.md §5). It only affects
 * suggestions; any word can still be typed letter by letter. It is not exhaustive.
 */
object Blocklist {

    private val english = setOf(
        "fuck", "fucks", "fucked", "fucker", "fuckers", "fucking", "fuckin", "motherfucker",
        "motherfuckers", "motherfucking", "shit", "shits", "shitty", "shitting", "bullshit",
        "bitch", "bitches", "bitching", "bastard", "bastards", "asshole", "assholes", "arsehole",
        "cunt", "cunts", "dick", "dicks", "dickhead", "cock", "cocks", "cocksucker", "pussy",
        "pussies", "whore", "whores", "slut", "sluts", "twat", "wanker", "wankers", "prick",
        "pricks", "nigger", "niggers", "nigga", "niggas", "faggot", "faggots", "fag", "fags",
        "retard", "retards", "retarded", "spic", "chink", "kike", "tranny", "dyke",
    )

    private val greek = setOf(
        "γαμώ", "γαμώτο", "γαμήσου", "γαμημένο", "γαμημένος", "γαμημένη", "γαμημένα", "γαμημένε",
        "γαμημένους", "γαμιέσαι", "γαμιέται", "γαμήθηκε", "γαμήθηκα", "γάμησε", "γάμησα", "γαμάει",
        "γαμάς", "γαμάω", "γαμιόλη", "γαμιόληδες", "μαλάκα", "μαλάκας", "μαλάκες", "μαλάκω",
        "μαλακία", "μαλακίες", "μαλακισμένε", "μαλακισμένη", "μαλακισμένο", "μαλακισμένος",
        "μαλακισμένοι", "πουτάνα", "πουτάνας", "πουτάνες", "πουτανάκι", "πουτανιά", "πούστη",
        "πούστης", "πούστηδες", "πουστάρα", "καριόλη", "καριόλης", "καριόλα", "καριόληδες",
        "καργιόλη", "καργιόλης", "σκατά", "σκατό", "αρχίδια", "αρχίδι", "μουνί", "μουνιά",
        "μουνάκι", "ψωλή", "ψωλές", "πούτσα", "πούτσος", "κωλόπαιδο", "κωλόπαιδα",
    )

    /** True when [word], in lower case, is on [language]'s list. */
    fun contains(language: KeyboardLanguage, word: String): Boolean = when (language) {
        KeyboardLanguage.ENGLISH -> word.lowercase() in english
        KeyboardLanguage.GREEK -> word.lowercase() in greek
    }
}
