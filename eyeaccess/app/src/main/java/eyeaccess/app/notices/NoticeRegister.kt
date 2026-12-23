package eyeaccess.app.notices

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The third-party software and data in the app, as `assets/notices/notices.json` lists them.
 *
 * The Notices screen shows this register, and `scripts/third_party_notices.py` compares the same
 * file with what the release build really contains (TEST_PLAN TP-REL-04). The file also holds
 * entries that only the script reads, such as the Maven modules of a component.
 *
 * File names are paths in the app's assets.
 */
@Serializable
data class NoticeRegister(val licences: List<Licence>, val components: List<Component>) {

    /** A licence: its text in the app ([file]), its address ([url]), or both. */
    @Serializable
    data class Licence(val id: String, val name: String, val file: String? = null, val url: String? = null)

    /**
     * A piece of third-party software or data.
     *
     * @param copyright who holds the rights, as the authors state it.
     * @param notices files with the authors' own notices, shown word for word.
     */
    @Serializable
    data class Component(
        val id: String,
        val name: String,
        val copyright: String,
        val licences: List<String>,
        val notices: List<String> = emptyList(),
    )

    fun licencesOf(component: Component): List<Licence> = component.licences.map { id -> licences.first { it.id == id } }

    companion object {
        const val PATH = "notices/notices.json"

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): NoticeRegister = json.decodeFromString(serializer(), text)
    }
}
