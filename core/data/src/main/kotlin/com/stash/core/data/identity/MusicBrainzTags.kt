package com.stash.core.data.identity

import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.db.entity.TrackTagEntity
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.mix.RecipeTagResolver
import com.stash.core.data.mix.v2.MixFit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * What MusicBrainz's users call a recording or an artist. Pure.
 *
 * The tags are published under CC BY-NC-SA 3.0 (its database page, read 2026-12-25): the screens that show genres and
 * Settings › About say where they come from.
 */
internal object MusicBrainzTags {

    /** Tags kept for a song: what a mix reads of one ([MixFit.LEADING]). */
    const val MAX_TAGS = MixFit.LEADING

    /**
     * How much the decade a recording came out in weighs next to its tags. It is a fact about every song, not a style: it
     * has to be there for a mix that asks for years, and must not make two songs of one decade look alike.
     */
    const val DECADE_WEIGHT = 0.1f

    /** The entities of a search's [list] ("recordings", "artists"), by id. */
    fun byId(answer: JsonObject, list: String): Map<String, JsonObject> =
        (answer[list] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject
            o?.text("id")?.let { it to o }
        }.toMap()

    /** The tags of a recording or an artist by votes, the most voted at 1. Tags voted down are left out. */
    fun tagsOf(entity: JsonObject): List<LastFmTag> {
        val votes = LinkedHashMap<String, Int>()
        for (el in (entity["tags"] as? JsonArray).orEmpty()) {
            val o = el as? JsonObject ?: continue
            val name = o.text("name")?.let(::spelling) ?: continue
            val count = (o["count"] as? JsonPrimitive)?.intOrNull ?: 0
            // "hip hop" and "hip-hop" are the same voters twice, not twice the votes.
            if (count > 0) votes[name] = maxOf(count, votes[name] ?: 0)
        }
        val top = votes.values.maxOrNull() ?: return emptyList()
        return votes.map { (name, count) -> LastFmTag(name, count.toFloat() / top) }
            .sortedWith(compareByDescending<LastFmTag> { it.weight }.thenBy { it.name })
    }

    /** The year a recording first came out, from "1991-09-24", "1991-09" or "1991". */
    fun firstYear(recording: JsonObject): Int? =
        recording.text("first-release-date")?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 }

    /**
     * The rows of [trackId]: the recording's own tags, its artist's when it has too few, and its decade. Dates people
     * typed as tags give way to the date MusicBrainz has.
     */
    fun rows(trackId: Long, recording: JsonObject?, artist: List<LastFmTag>, now: Long): List<TrackTagEntity> {
        val year = recording?.let(::firstYear)
        fun styles(tags: List<LastFmTag>) = (if (year == null) tags else tags.filterNot { DATE.matches(it.name) }).take(MAX_TAGS)
        val own = styles(recording?.let(::tagsOf).orEmpty())
        val names = own.mapTo(HashSet()) { it.name }
        val theirs = if (own.size >= MixFit.OWN_TAGS) emptyList() else styles(artist).filterNot { it.name in names }
        fun row(tag: LastFmTag, source: String) =
            TrackTagEntity(trackId, tag.name, tag.weight, source, now, SongIdentityEntity.MUSICBRAINZ)
        return buildList {
            own.forEach { add(row(it, TrackTagEntity.SOURCE_TRACK)) }
            theirs.forEach { add(row(it, TrackTagEntity.SOURCE_ARTIST)) }
            year?.let { add(row(LastFmTag(RecipeTagResolver.decadeTag(it), DECADE_WEIGHT), TrackTagEntity.SOURCE_TRACK)) }
        }
    }

    /** "hip hop" as the app's catalogue spells it, "hip-hop"; any other tag as it is, in lower case. */
    private fun spelling(raw: String): String {
        val name = raw.trim().lowercase()
        val genre = GenreNormalizer.canonical(name) ?: return name
        return if (letters(genre) == letters(name)) genre else name // "rap" stays "rap", though Top genres counts it as hip-hop
    }

    private fun letters(name: String) = name.filter { it.isLetterOrDigit() }

    private fun JsonObject.text(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    /** "90s", "1990s" or "1991". */
    private val DATE = Regex("((19|20)?[0-9]0)'?s|(19|20)[0-9][0-9]")
}
