package com.stash.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.stash.core.data.smartmix.SimilarArtist
import com.stash.core.ui.components.ArtistAvatarCard

/**
 * Horizontal rail of [ArtistAvatarCard]s for the "Similar artists" shelf, the ones in the library marked.
 *
 * Matches [AlbumsRow]'s visual grid: 12dp horizontal content padding and
 * 8dp item spacing. Tapping a card navigates to that artist's profile —
 * same screen recursed, which is why the NavHost wires
 * [com.stash.app.navigation.SearchArtistRoute] to itself on
 * `onNavigateToArtist`.
 */
@Composable
fun RelatedArtistsRow(
    artists: List<SimilarArtist>,
    onClick: (SimilarArtist) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A refreshed profile can put another artist first: it shows ([ShowNewFirstCard]).
    val rowState = rememberLazyListState()
    ShowNewFirstCard(rowState, firstKey = artists.firstOrNull()?.key)
    LazyRow(
        state = rowState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(artists, key = { it.key }) { artist ->
            ArtistAvatarCard(
                name = artist.name,
                avatarUrl = artist.avatarUrl,
                note = if (artist.inLibrary) stringResource(R.string.search_similar_in_library) else null,
                onClick = { onClick(artist) },
            )
        }
    }
}
