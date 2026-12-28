@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val SOURCE = "https://github.com/sonothamin/Qiyam"

/** The name of the app on its star, used wherever the app introduces itself. */
@Composable
fun Banner(line: String) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.primaryContainer)
        .padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(ImageVector.vectorResource(R.drawable.ic_mark), null, Modifier.size(128.dp), c.onPrimaryContainer)
        Text("Qiyam", style = MaterialTheme.typography.displayMedium, color = c.onPrimaryContainer)
        Text(line, textAlign = TextAlign.Center, color = c.onPrimaryContainer)
    }
}

@Composable
fun About(back: () -> Unit) {
    val ctx = LocalContext.current
    val web = LocalUriHandler.current
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }
    fun open(url: String) { runCatching { web.openUri(url) } }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Page("About", back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Banner("Version $version")
            Tile(Icons.Rounded.Build, "Source code", "github.com/sonothamin/Qiyam") { open(SOURCE) }
            Tile(Icons.Rounded.Warning, "Report a problem", "Open an issue") { open("$SOURCE/issues") }
            Tile(Icons.Rounded.Info, "License", "GPL-3.0, free and open source") { open("$SOURCE/blob/HEAD/LICENSE") }
            Block("Privacy") {
                Text("No account, ads or tracking. Your log stays on this phone. " +
                    "City search uses the phone's geocoder and the map loads OpenStreetMap tiles.")
            }
            Block("Built with") {
                Text("Adhan (MIT) · Leaflet (BSD-2) · OpenStreetMap · Reem Kufi (OFL) · Noto Kufi Arabic (OFL)")
            }
        }
    }
}
