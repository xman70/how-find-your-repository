package eyeaccess.feature.keyboard

import eyeaccess.core.model.KeyboardLanguage

/**
 * The phrases of the typing test (TP-UX-02, docs/PILOT_PROTOCOL.md): a practice block of 5 and
 * three blocks of 10 per language. They were written for EyeAccess in the style of the phrase set
 * of MacKenzie and Soukoreff (2003): short, everyday, all lower case, no punctuation, so that
 * speed and errors measure the keyboard rather than spelling or the Shift key.
 *
 * Every word is in the pinned word lists (checked against them when the phrases were written; the
 * rarest, περπατήσαμε, is ranked 32,398 of 50,000), so prediction can offer it. TypingPhrasesTest
 * checks that every word passes the lexicon filter and that every character can be typed on both
 * keyboard levels.
 */
object TypingPhrases {

    enum class Block(val number: Int) { PRACTICE(0), FIRST(1), SECOND(2), THIRD(3) }

    fun phrases(language: KeyboardLanguage, block: Block): List<String> = when (language) {
        KeyboardLanguage.ENGLISH -> english
        KeyboardLanguage.GREEK -> greek
    }.getValue(block)

    private val english: Map<Block, List<String>> = mapOf(
        Block.PRACTICE to listOf(
            "the sun is warm today",
            "please open the window",
            "my sister likes green tea",
            "we walked to the park",
            "the lazy cat sleeps all day",
        ),
        Block.FIRST to listOf(
            "the bus is late again",
            "i would like some water",
            "dinner is ready at seven",
            "the children are playing outside",
            "can you call me later",
            "the shop closes at noon",
            "she reads the news every morning",
            "my phone needs a new battery",
            "the garden is full of flowers",
            "we are going home now",
        ),
        Block.SECOND to listOf(
            "the coffee is too hot",
            "please turn off the light",
            "the train leaves in ten minutes",
            "i forgot my keys at work",
            "the dog sleeps by the door",
            "we enjoy a walk by the sea",
            "thank you for your help",
            "the music is very loud",
            "we need more bread and milk",
            "the doctor will see you soon",
        ),
        Block.THIRD to listOf(
            "the river is cold in winter",
            "my brother plays the guitar",
            "please fix the kitchen tap",
            "the movie starts at nine",
            "i like to watch the birds",
            "the cake tastes really sweet",
            "where did you put the map",
            "the road was quiet last night",
            "please send me a short message",
            "the meeting is next week",
        ),
    )

    private val greek: Map<Block, List<String>> = mapOf(
        Block.PRACTICE to listOf(
            "ο ήλιος είναι ζεστός σήμερα",
            "άνοιξε το παράθυρο σε παρακαλώ",
            "η αδερφή μου πίνει τσάι",
            "περπατήσαμε μέχρι το πάρκο",
            "αυτό το βιβλίο είναι ωραίο",
        ),
        Block.FIRST to listOf(
            "το λεωφορείο άργησε πάλι",
            "θα ήθελα λίγο νερό",
            "το φαγητό είναι έτοιμο",
            "τα παιδιά παίζουν έξω",
            "μπορείς να με πάρεις αργότερα",
            "το μαγαζί κλείνει το μεσημέρι",
            "διαβάζει εφημερίδα κάθε πρωί",
            "το κινητό μου θέλει φόρτιση",
            "ο κήπος είναι γεμάτος λουλούδια",
            "πηγαίνουμε σπίτι τώρα",
        ),
        Block.SECOND to listOf(
            "ο καφές είναι πολύ ζεστός",
            "σβήσε το φως σε παρακαλώ",
            "το τρένο φεύγει σε δέκα λεπτά",
            "ξέχασα τα κλειδιά στη δουλειά",
            "ο σκύλος κοιμάται δίπλα στην πόρτα",
            "ίσως βρέξει απόψε",
            "ευχαριστώ για τη βοήθεια",
            "η μουσική είναι πολύ δυνατή",
            "χρειαζόμαστε ψωμί και γάλα",
            "ο γιατρός θα σας δει σύντομα",
        ),
        Block.THIRD to listOf(
            "το ποτάμι είναι κρύο τον χειμώνα",
            "ο αδερφός μου παίζει κιθάρα",
            "άνοιξε την πόρτα στη νοσοκόμα",
            "η ταινία αρχίζει στις εννιά",
            "μου αρέσει να βλέπω τα πουλιά",
            "το γλυκό της γιαγιάς ήταν θεϊκό",
            "πού έβαλες τον χάρτη",
            "ο δρόμος ήταν ήσυχος χθες το βράδυ",
            "στείλε μου ένα σύντομο μήνυμα",
            "η συνάντηση είναι την άλλη εβδομάδα",
        ),
    )
}
