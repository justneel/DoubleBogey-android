package com.justneel.golfrangefinder.phone.bag

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import com.justneel.golfrangefinder.shared.club.ClubCategory

/** The circle that stands for a club or a group of clubs, with its short name inside. */
@Composable
internal fun ClubCircle(text: String, size: Dp = 52.dp, fontSize: TextUnit = 16.sp) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(text, fontSize = fontSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** The type of club shown under its name: wood, hybrid, iron, wedge, or putter. */
internal fun kindName(club: Club): Int = when {
    club.id == PUTTER_ID -> R.string.club_kind_putter
    club.name.endsWith("Wedge") -> R.string.club_kind_wedge
    else -> when (ClubCatalog.categoryOf(club.id)) {
        ClubCategory.Woods -> R.string.club_kind_wood
        ClubCategory.Hybrids -> R.string.club_kind_hybrid
        ClubCategory.Irons -> R.string.club_kind_iron
        else -> R.string.club_kind_other
    }
}

internal const val PUTTER_ID = "putter"
