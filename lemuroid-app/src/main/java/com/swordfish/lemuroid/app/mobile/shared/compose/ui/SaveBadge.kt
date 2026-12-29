package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.saves.SaveMarks

/** On a game's cover: a disk for an in-game save, a bookmark and a count for state slots. */
@Composable
fun SaveBadge(
    marks: SaveMarks,
    modifier: Modifier = Modifier,
) {
    val colour = IconScreen.onBadgeColour()
    Row(
        modifier =
            modifier
                .background(IconScreen.badgeColour(), CircleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (marks.hasInGameSave) {
            Icon(
                imageVector = RetroForkIcons.Disk,
                contentDescription = stringResource(R.string.save_history_in_game),
                modifier = Modifier.size(14.dp),
                tint = colour,
            )
        }
        if (marks.slots > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = RetroForkIcons.Bookmark,
                    contentDescription = pluralStringResource(R.plurals.save_badge_slots, marks.slots),
                    modifier = Modifier.size(14.dp),
                    tint = colour,
                )
                Text(
                    text = marks.slots.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colour,
                )
            }
        }
    }
}
