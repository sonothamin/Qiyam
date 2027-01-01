@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val SOURCE = "https://github.com/sonothamin/Qiyam"

/** The app's icon beside its name, in front of the onboarding arch. */
@Composable
fun Banner(line: String) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainerHigh)
        .arch(inCard = true).padding(horizontal = 20.dp, vertical = 32.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(72.dp).background(colorResource(R.color.icon_background), MaterialTheme.shapes.large),
            Alignment.Center) {
            Icon(ImageVector.vectorResource(R.drawable.ic_mark), null, Modifier.size(72.dp), Color.White)
        }
        Column {
            Text("Qiyam", style = MaterialTheme.typography.displayMedium)
            Text(line, color = c.onSurfaceVariant)
        }
    }
}

private class Library(val name: String, val license: String, val url: String)

private val LIBRARIES = listOf(
    Library("Adhan", "MIT", "https://github.com/batoulapps/adhan-kotlin/blob/main/LICENSE"),
    Library("Jetpack Compose and Kotlin", "Apache 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    Library("Konfetti", "ISC", "https://github.com/DanielMartinus/Konfetti/blob/main/LICENSE"),
    Library("Leaflet", "BSD 2-Clause", "https://github.com/Leaflet/Leaflet/blob/main/LICENSE"),
    Library("Noto Serif Bengali", "SIL Open Font License 1.1", "$SOURCE/blob/HEAD/OFL-fonts.txt"),
    Library("Reem Kufi", "SIL Open Font License 1.1", "$SOURCE/blob/HEAD/OFL-fonts.txt"))

@Composable
fun About(back: () -> Unit) {
    val ctx = LocalContext.current
    val web = LocalUriHandler.current
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }
    fun open(url: String) { runCatching { web.openUri(url) } }
    val scroll = rememberScrollState()

    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Page(tr("About"), back)
        Column(Modifier.verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Banner(tr("Version {0}", version))
            Group {
                Line(tr("Author"), "Sonoth Amin") { open("https://github.com/sonothamin") }
                Line(tr("Source code"), "GitHub") { open(SOURCE) }
                Line(tr("Report a problem"), tr("Open an issue")) { open("$SOURCE/issues") }
            }
            Block("GNU General Public License v3") {
                Text("Copyright © 2026 Sonoth Amin\n\n" + tr("Qiyam is free software: you may share and change it under this license. It comes with no warranty."))
                FilledTonalButton({ open("$SOURCE/blob/HEAD/LICENSE") }) { Text(tr("Read the license")) }
            }
            Text(tr("Open source libraries"), Modifier.padding(start = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.titleMedium)
            Group {
                LIBRARIES.forEach { Line(it.name, it.license) { open(it.url) } }
                Line("OpenStreetMap", tr("Map data © contributors, ODbL")) {
                    open("https://www.openstreetmap.org/copyright") }
            }
        }
    }
}

/** A row that leads out of the app, marked with the open-link sign. */
@Composable
private fun Line(title: String, detail: String, click: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(itemShape()).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click)
        .padding(horizontal = 20.dp, vertical = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
