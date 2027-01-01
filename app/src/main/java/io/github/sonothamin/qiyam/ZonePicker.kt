@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import android.icu.text.TimeZoneNames
import android.icu.util.TimeZone
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** "GMT+06:00" for the offset in force right now. */
fun gmt(id: String) = "GMT" + ZoneId.of(id).rules.getOffset(Instant.now()).id.replace("Z", "+00:00")

private class Zone(val id: String, val city: String, val detail: String, val offset: Int, val label: String) {
    // Also matches the short form, such as "+6" or "+5:30".
    val keys = "$city $detail $label ${label.replace("+0", "+").replace("-0", "-").removeSuffix(":00")} $id"
}

/** One entry per real location, west to east. */
private fun zones(): List<Zone> {
    val names = TimeZoneNames.getInstance(Locale.getDefault())
    val now = Instant.now()
    // Canonical IDs tied to a region; the ready-made filter for this needs API 28.
    return TimeZone.getAvailableIDs().filter {
        '/' in it && !it.startsWith("Etc/") && TimeZone.getCanonicalID(it) == it && TimeZone.getRegion(it) != "001"
    }.mapNotNull { id ->
        runCatching {
            val city = names.getExemplarLocationName(id) ?: id.substringAfterLast('/').replace('_', ' ')
            val country = countryName(TimeZone.getRegion(id))
            val name = TimeZone.getTimeZone(id).getDisplayName(false, TimeZone.LONG, Locale.getDefault())
            Zone(id, city, "$country, $name", ZoneId.of(id).rules.getOffset(now).totalSeconds, gmt(id))
        }.getOrNull()
    }.sortedWith(compareBy({ it.offset }, { it.city }))
}

/** A region code's name in the phone's language, or empty if the code is malformed. */
internal fun countryName(code: String): String =
    runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrDefault("")

@Composable
fun ZonePicker(selected: String, auto: Boolean, pick: (String?) -> Unit, close: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val all = remember { zones() }
    var query by remember { mutableStateOf("") }
    val shown = remember(query) {
        val q = query.trim().replace("utc", "gmt", true).replace("gmt ", "gmt", true)
        all.filter { it.keys.contains(q, true) }
    }
    val list = rememberLazyListState((all.indexOfFirst { it.id == selected } - 2).coerceAtLeast(0))
    FullScreen(tr("Time zone"), close) {
        TextField(query, { query = it; list.requestScrollToItem(0) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true, shape = CircleShape, placeholder = { Text(tr("City, country or GMT+6")) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent))
        ListItem(supportingContent = { Text(tr("From your phone")) },
            colors = ListItemDefaults.colors(containerColor = if (auto) c.secondaryContainer else c.surfaceContainer),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).clip(MaterialTheme.shapes.large)
                .clickable { pick(null) },
            shapes = ListItemDefaults.shapes(shape = MaterialTheme.shapes.large)) { Text(tr("Automatic")) }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.id }) { z ->
                val on = !auto && z.id == selected
                ListItem(supportingContent = { Text(z.detail) },
                    trailingContent = { Text(z.label, style = MaterialTheme.typography.titleMedium, color = c.primary) },
                    colors = ListItemDefaults.colors(containerColor = if (on) c.secondaryContainer else c.surfaceContainer),
                    modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { pick(z.id) },
                    shapes = ListItemDefaults.shapes(shape = MaterialTheme.shapes.large)) { Text(z.city) }
            }
        }
    }
}
