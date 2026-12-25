package com.stash.core.data.identity

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.entity.TrackTagEntity
import com.stash.core.data.lastfm.LastFmTag
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/** MusicBrainz's tags as the rows a mix and Top genres read. */
class MusicBrainzTagsTest {

    private fun entity(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test fun `tags weigh by votes, in the app's spelling, without the ones voted down`() {
        val tags = MusicBrainzTags.tagsOf(
            entity(
                """{"tags":[{"count":10,"name":"Hip Hop"},{"count":4,"name":"hip-hop"},{"count":5,"name":"west coast"},""" +
                    """{"count":0,"name":"pop"},{"count":-2,"name":"polka"},{"count":3},{"name":"rock"}]}""",
            ),
        )
        assertThat(tags).containsExactly(LastFmTag("hip-hop", 1f), LastFmTag("west coast", 0.5f)).inOrder()
    }

    @Test fun `no tags at all is no tags, whatever the answer looks like`() {
        assertThat(MusicBrainzTags.tagsOf(entity("{}"))).isEmpty()
        assertThat(MusicBrainzTags.tagsOf(entity("""{"tags":null}"""))).isEmpty()
        assertThat(MusicBrainzTags.byId(entity("""{"count":0}"""), "recordings")).isEmpty()
    }

    @Test fun `the year comes from any date it writes`() {
        fun year(date: String) = MusicBrainzTags.firstYear(entity("""{"first-release-date":"$date"}"""))
        assertThat(listOf(year("1991-09-24"), year("1991-09"), year("1991"))).containsExactly(1991, 1991, 1991)
        assertThat(year("")).isNull()
        assertThat(year("0000")).isNull()
        assertThat(MusicBrainzTags.firstYear(entity("{}"))).isNull()
    }

    @Test fun `a song with few tags of its own takes its artist's, marked as such, and its decade`() {
        val recording = entity("""{"first-release-date":"1991-09-24","tags":[{"count":2,"name":"grunge"},{"count":1,"name":"2010s"}]}""")
        val artist = listOf(LastFmTag("rock", 1f), LastFmTag("grunge", 0.8f), LastFmTag("80s", 0.5f))

        val rows = MusicBrainzTags.rows(7, recording, artist, now = 5)

        assertThat(rows.map { Triple(it.tag, it.weight, it.source) }).containsExactly(
            Triple("grunge", 1f, TrackTagEntity.SOURCE_TRACK),
            Triple("rock", 1f, TrackTagEntity.SOURCE_ARTIST),
            // The date MusicBrainz has, not the ones people typed.
            Triple("90s", MusicBrainzTags.DECADE_WEIGHT, TrackTagEntity.SOURCE_TRACK),
        )
        assertThat(rows.map { it.provider }.toSet()).containsExactly("musicbrainz")
        assertThat(rows.map { it.trackId }.toSet()).containsExactly(7L)
    }

    @Test fun `a song with enough tags of its own leaves its artist's out`() {
        val recording = entity("""{"tags":[{"count":3,"name":"a"},{"count":2,"name":"b"},{"count":1,"name":"c"}]}""")
        val rows = MusicBrainzTags.rows(7, recording, listOf(LastFmTag("rock", 1f)), now = 5)
        assertThat(rows.map { it.tag }).containsExactly("a", "b", "c").inOrder()
    }

    @Test fun `nothing known is no rows`() {
        assertThat(MusicBrainzTags.rows(7, null, emptyList(), now = 5)).isEmpty()
    }
}
