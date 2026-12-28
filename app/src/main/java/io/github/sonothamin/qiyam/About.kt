@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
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

private class Library(val name: String, val license: String, val text: String)

private val LIBRARIES = listOf(
    Library("Adhan", "MIT", "adhan"),
    Library("Jetpack Compose and Kotlin", "Apache 2.0", "apache"),
    Library("Leaflet", "BSD 2-Clause", "leaflet"),
    Library("Reem Kufi and Noto Kufi Arabic", "SIL Open Font License 1.1", "ofl"))

@Composable
fun About(back: () -> Unit) {
    val ctx = LocalContext.current
    val web = LocalUriHandler.current
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }
    fun open(url: String) { runCatching { web.openUri(url) } }
    // The license being read: its title and file name.
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    fun read(name: String, file: String) { title = name; reading = file }
    val scroll = rememberScrollState()

    reading?.let { return LicenseText(title, it) { reading = null } }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Page("About", back)
        Column(Modifier.verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Banner("Version $version")
            Group {
                Line("Source code", "GitHub") { open(SOURCE) }
                Line("Report a problem", "Open an issue") { open("$SOURCE/issues") }
            }
            Block("GNU General Public License v3") {
                Text("Copyright © 2026 N M Sonoth Amin\n\nQiyam is free software: you may share and change it under " +
                    "this license. It comes with no warranty.")
                FilledTonalButton({ read("GPL-3.0", "gpl") }) { Text("Read the license") }
            }
            Text("Open source libraries", Modifier.padding(start = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.titleMedium)
            Group {
                LIBRARIES.forEach { Line(it.name, it.license) { read(it.name, it.text) } }
                Line("OpenStreetMap", "Map data © contributors, ODbL") {
                    open("https://www.openstreetmap.org/copyright") }
            }
        }
    }
}

/** Rows stacked as one rounded group. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.clip(MaterialTheme.shapes.extraLarge), Arrangement.spacedBy(2.dp), content = content)

@Composable
private fun Line(title: String, detail: String, click: () -> Unit) = Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click)
        .padding(horizontal = 20.dp, vertical = 16.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A full license, shipped with the app so it can be read offline. */
@Composable
private fun LicenseText(title: String, file: String, back: () -> Unit) {
    val ctx = LocalContext.current
    // The files are wrapped for wide screens, so lines are rejoined into paragraphs.
    val paragraphs = remember(file) {
        ctx.assets.open("licenses/$file.txt").bufferedReader().use { it.readText() }.replace("\r", "")
            .split(Regex("\n\\s*\n")).map { it.trim().replace(Regex("\\s*\n\\s*"), " ") }
    }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize()) {
        Page(title, back)
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(paragraphs) { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
