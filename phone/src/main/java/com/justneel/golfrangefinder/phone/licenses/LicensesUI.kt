package com.justneel.golfrangefinder.phone.licenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.ui.SectionTitle
import com.justneel.golfrangefinder.phone.ui.WhiteCard

/** The credits and licenses the app has to show: the data and imagery behind the maps, and the open-source software. */
class LicensesUI(private val onBack: () -> Unit) {
    @Composable
    fun Content() {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(
                stringResource(R.string.setting_licenses_title),
                fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground,
            )
            Text(stringResource(R.string.licenses_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle(stringResource(R.string.licenses_data_section))
            Group(Attributions.dataSources)
            SectionTitle(stringResource(R.string.licenses_software_section))
            Group(Attributions.libraries)
            ApacheLicenseText()
        }
    }

    @Composable
    private fun Group(items: List<Attribution>) {
        WhiteCard {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Item(item)
            }
        }
    }

    @Composable
    private fun Item(item: Attribution) {
        val uriHandler = LocalUriHandler.current
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            item.credit?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface) }
            Text(item.usedFor, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.licenses_license_label, item.license), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            item.url?.let { url -> TextButton(onClick = { uriHandler.openUri(url) }) { Text(stringResource(R.string.licenses_open_link)) } }
        }
    }

    /** Apache 2.0 asks that anyone who gets the software also gets a copy of the license. */
    @Composable
    private fun ApacheLicenseText() {
        var shown by remember { mutableStateOf(false) }
        val context = LocalContext.current
        val text = remember(shown) {
            if (shown) context.resources.openRawResource(R.raw.license_apache_2_0).bufferedReader().use { it.readText() } else ""
        }
        WhiteCard {
            TextButton(onClick = { shown = !shown }, Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(if (shown) R.string.licenses_hide_text else R.string.licenses_show_text))
            }
            if (shown) {
                Text(
                    text, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
