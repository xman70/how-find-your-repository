package eyeaccess.feature.keyboard

import android.content.res.AssetManager
import eyeaccess.core.engine.keyboard.LexiconFilter
import eyeaccess.core.engine.keyboard.Predictor
import eyeaccess.core.model.KeyboardLanguage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The keyboard's word lists (docs/LEXICON_LICENCES.md, ADR-016): the FrequencyWords 2018 lists,
 * shipped unmodified in the assets, filtered in memory by [LexiconFilter] when first needed and
 * kept for the life of the process. Nothing is written anywhere, and nothing typed is learned.
 */
class WordLists(
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val loaded = MutableStateFlow<Map<KeyboardLanguage, Predictor>>(emptyMap())
    private val started = AtomicBoolean(false)

    /** The predictors loaded so far. Each language appears when its list has been read. */
    val predictors: StateFlow<Map<KeyboardLanguage, Predictor>> = loaded.asStateFlow()

    /** Starts reading both lists in the background; later calls do nothing. */
    fun load() {
        if (!started.compareAndSet(false, true)) return
        scope.launch(dispatcher) {
            for (language in KeyboardLanguage.entries) {
                // A list that cannot be read leaves that language without suggestions. The build
                // checks that both lists are packaged, so this is not expected to happen.
                val predictor = try {
                    read(language)
                } catch (_: IOException) {
                    null
                } ?: continue
                loaded.update { it + (language to predictor) }
            }
        }
    }

    fun predictorFor(language: KeyboardLanguage): Predictor? = loaded.value[language]

    private fun read(language: KeyboardLanguage): Predictor {
        val entries = assets.open(assetPath(language)).bufferedReader(Charsets.UTF_8).useLines { lines ->
            LexiconFilter.filter(language, lines)
        }
        return Predictor(language, entries)
    }

    companion object {
        /** The asset that holds [language]'s list, as the build adds it (feature/keyboard/build.gradle.kts). */
        fun assetPath(language: KeyboardLanguage): String = when (language) {
            KeyboardLanguage.ENGLISH -> "lexicon/en_50k.txt"
            KeyboardLanguage.GREEK -> "lexicon/el_50k.txt"
        }
    }
}
