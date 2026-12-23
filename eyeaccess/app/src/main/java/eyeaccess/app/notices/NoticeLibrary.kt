package eyeaccess.app.notices

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the third-party notices from the app's assets, in the background. */
class NoticeLibrary(private val assets: AssetManager) {

    suspend fun register(): NoticeRegister = withContext(Dispatchers.IO) {
        NoticeRegister.parse(assets.open(NoticeRegister.PATH).bufferedReader().use { it.readText() })
    }

    /** The whole file: its table of contents if it has named sections, otherwise its text. */
    suspend fun file(path: String): NoticeContent = withContext(Dispatchers.IO) {
        val sections = read(path) { NoticeText.sections(it) }
        if (sections.size > 1) NoticeContent.Contents(sections) else NoticeContent.Reading(read(path) { NoticeText.parts(it.toList()) })
    }

    /** One section of a file, as [NoticeText.sections] gave it. */
    suspend fun section(path: String, firstLine: Int, lineCount: Int): NoticeContent = withContext(Dispatchers.IO) {
        NoticeContent.Reading(read(path) { lines -> NoticeText.parts(lines.drop(firstLine).take(lineCount).toList()) })
    }

    private fun <T> read(path: String, use: (Sequence<String>) -> T): T = assets.open(path).bufferedReader().useLines(use)
}
