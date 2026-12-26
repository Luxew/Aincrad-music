package com.stash.core.data.smartmix

import com.stash.core.data.identity.MusicBrainzTags
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.data.musicbrainz.escapeLucene
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A song as the people who tag music describe it. [tags] are its own, the most used at 1; [artistTags] its artist's.
 * [known] is how well known it is, 0..1, when the source says.
 */
data class TaggedSong(
    val artist: String,
    val title: String,
    val tags: List<LastFmTag>,
    val artistTags: List<LastFmTag> = emptyList(),
    val year: Int? = null,
    val known: Double? = null,
)

/** A place that knows which songs carry a tag. */
interface TagSource {
    val source: MixSource

    /** Songs that carry every one of [tags], first out in [years] when given; null when it didn't answer. Never throws. */
    suspend fun tagged(tags: List<String>, years: IntRange? = null): List<TaggedSong>?
}

/**
 * The recordings MusicBrainz's users tagged. It says when each first came out, but not which ones people listen to, so it
 * is asked after ListenBrainz.
 */
@Singleton
class MusicBrainzTagged @Inject constructor(private val musicBrainz: MusicBrainzClient) : TagSource {

    override val source = MixSource.MUSICBRAINZ

    override suspend fun tagged(tags: List<String>, years: IntRange?): List<TaggedSong>? {
        if (tags.isEmpty()) return emptyList()
        val asked = tags.map { "tag:\"${escapeLucene(it)}\"" } +
            listOfNotNull(years?.let { "firstreleasedate:[${it.first} TO ${it.last}-12-31]" })
        val answer = musicBrainz.searchRecordings(asked.joinToString(" AND "), LIMIT) ?: return null
        return (answer["recordings"] as? JsonArray).orEmpty().mapNotNull { el ->
            val recording = el as? JsonObject ?: return@mapNotNull null
            TaggedSong(
                artist = credit(recording) ?: return@mapNotNull null,
                title = recording.text("title") ?: return@mapNotNull null,
                tags = MusicBrainzTags.tagsOf(recording),
                year = MusicBrainzTags.firstYear(recording),
            )
        }
    }

    /** "Daft Punk feat. Pharrell Williams", as the song is credited. */
    private fun credit(recording: JsonObject): String? =
        (recording["artist-credit"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .joinToString("") { it.text("name").orEmpty() + ((it["joinphrase"] as? JsonPrimitive)?.contentOrNull.orEmpty()) }
            .trim().takeIf { it.isNotEmpty() }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private companion object {
        const val LIMIT = 100
    }
}
