package com.stash.app.navigation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stash.app.R
import com.stash.core.ui.components.bottomChromePadding
import com.stash.core.ui.nervegear.NerveGearIcons
import com.stash.core.ui.nervegear.NerveGearPalette
import com.stash.core.ui.nervegear.nerveGearInactiveFill
import com.stash.feature.settings.components.SettingsGroupCard
import com.stash.feature.settings.components.SettingsNavRow

/**
 * A section's own page: its name as the heading (as the menu shows it), then what is in it. The page scrolls under the
 * glass mini player like the others. Children lay out their own side padding: Home's sections, shown here in Status,
 * already carry theirs.
 */
@Composable
private fun SectionPage(dest: TopLevelDestination, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp)
            .padding(bottom = bottomChromePadding()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(dest.label(LocalFantasyMenuNames.current)),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .semantics { heading() },
        )
        content()
    }
}

/** A card of rows, inset as Settings' cards are. */
@Composable
private fun SectionRows(rows: List<@Composable () -> Unit>) {
    SettingsGroupCard(modifier = Modifier.padding(horizontal = 16.dp), rows = rows)
}

/**
 * Status: who you are as a listener. History and Your listening are always here; My Taste, the record and Home's
 * listening cards follow, each showing nothing until it has something real to show.
 */
@Composable
fun StatusSectionScreen(
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    yourRecordSection: @Composable () -> Unit,
    yourListeningSection: @Composable () -> Unit,
    myTasteSection: @Composable () -> Unit,
    recordMixesSection: @Composable () -> Unit,
) {
    SectionPage(TopLevelDestination.STATUS) {
        SectionRows(
            listOf(
                {
                    SettingsNavRow(
                        title = stringResource(R.string.status_history_title),
                        subtitle = stringResource(R.string.status_history_subtitle),
                        leadingIcon = Icons.Rounded.History,
                        onClick = onOpenHistory,
                    )
                },
                {
                    SettingsNavRow(
                        title = stringResource(R.string.status_stats_title),
                        subtitle = stringResource(R.string.status_stats_subtitle),
                        leadingIcon = Icons.Rounded.Insights,
                        onClick = onOpenStats,
                    )
                },
            ),
        )
        yourListeningSection()
        myTasteSection()
        yourRecordSection()
        recordMixesSection()
    }
}

/** Skills: what shapes the sound. Each row opens the page that already holds it. */
@Composable
fun SkillsSectionScreen(
    onOpenEqualizer: () -> Unit,
    onOpenTransitions: () -> Unit,
    onOpenQuality: () -> Unit,
) {
    SectionPage(TopLevelDestination.SKILLS) {
        SectionRows(
            listOf(
                {
                    SettingsNavRow(
                        title = stringResource(R.string.skills_equalizer_title),
                        subtitle = stringResource(R.string.skills_equalizer_subtitle),
                        leadingIcon = Icons.Rounded.Equalizer,
                        onClick = onOpenEqualizer,
                    )
                },
                {
                    SettingsNavRow(
                        title = stringResource(R.string.skills_transitions_title),
                        subtitle = stringResource(R.string.skills_transitions_subtitle),
                        leadingIcon = Icons.Rounded.SwapHoriz,
                        onClick = onOpenTransitions,
                    )
                },
                {
                    SettingsNavRow(
                        title = stringResource(R.string.skills_quality_title),
                        subtitle = stringResource(R.string.skills_quality_subtitle),
                        leadingIcon = Icons.Rounded.GraphicEq,
                        onClick = onOpenQuality,
                    )
                },
            ),
        )
    }
}

/**
 * Party: sessions and devices, planned for v0.5 (ROADMAP.md). Until then it says so plainly and offers nothing: no
 * button that does nothing, no state that pretends to be ready.
 */
@Composable
fun PartySectionScreen() {
    SectionPage(TopLevelDestination.PARTY) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val circle = nerveGearInactiveFill()
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { drawCircle(circle) }
                Icon(
                    imageVector = NerveGearIcons.Party,
                    contentDescription = null,
                    tint = NerveGearPalette.OriginalPanel,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(
                    R.string.party_unavailable_title,
                    stringResource(TopLevelDestination.PARTY.label(LocalFantasyMenuNames.current)),
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.party_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
