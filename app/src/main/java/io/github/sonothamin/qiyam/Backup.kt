@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.batoulapps.adhan.CalculationMethod
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

class Backup(val entries: List<Triple<LocalDate, Int, Status>>, val config: Config?)

fun export(db: Db, c: Config): String {
    val log = JSONArray()
    db.all().toSortedMap().forEach { (day, list) ->
        list.forEachIndexed { i, s ->
            if (s != Status.NONE) log.put(JSONObject().put("day", day.toString()).put("prayer", i).put("status", s.name))
        }
    }
    val settings = JSONObject().put("name", c.name).put("hanafi", c.hanafi).put("theme", c.theme)
        .put("dynamic", c.dynamic).put("jumuah", c.jumuah).put("auto", c.auto).put("zone", c.zone)
        .put("calc", JSONArray(c.calc.v))
        .put("notify", JSONArray(listOf(if (c.notify.on) 1 else 0, c.notify.prayers, c.notify.early, c.notify.ending)))
    c.place?.let {
        settings.put("place", JSONObject().put("name", it.name).put("lat", it.lat).put("lng", it.lng)
            .put("method", it.method.name).put("country", it.country))
    }
    return JSONObject().put("app", "qiyam").put("version", 1).put("settings", settings).put("log", log).toString(2)
}

/** Reads a whole backup before anything is written; throws if any part of it is wrong. */
fun parse(text: String): Backup {
    val root = JSONObject(text)
    require(root.getString("app") == "qiyam" && root.getInt("version") == 1)
    val log = root.getJSONArray("log")
    val entries = (0 until log.length()).map {
        val e = log.getJSONObject(it)
        val prayer = e.getInt("prayer")
        require(prayer in 0..4)
        Triple(LocalDate.parse(e.getString("day")), prayer, Status.valueOf(e.getString("status")))
    }
    val config = root.optJSONObject("settings")?.let { s ->
        fun ints(key: String) = s.getJSONArray(key).let { a -> (0 until a.length()).map { a.getInt(it) } }
        val calc = ints("calc")
        require(calc.size == 16 && calc[3] in 0..1 && calc[4] in 0..1 && calc[5] in 0..1 && calc[6] in 0..2)
        val n = ints("notify")
        val zone = if (s.has("zone")) s.getString("zone").also { ZoneId.of(it) } else null
        val place = s.optJSONObject("place")?.let {
            val lat = it.getDouble("lat")
            val lng = it.getDouble("lng")
            require(lat in -90.0..90.0 && lng in -180.0..180.0)
            City(it.getString("name"), lat, lng, ZoneId.systemDefault().id,
                CalculationMethod.valueOf(it.getString("method")), it.optString("country"))
        }
        Config(if (s.has("name")) s.getString("name").take(30) else null, place, s.getBoolean("hanafi"),
            s.getInt("theme").coerceIn(0, 2), s.getBoolean("dynamic"), Calc(calc), s.getBoolean("auto"), zone,
            Notify(n[0] == 1, n[1], n[2], n[3]), s.optBoolean("jumuah", true))
    }
    return Backup(entries, config)
}

private fun read(ctx: Context, uri: Uri): Backup = ctx.contentResolver.openInputStream(uri)!!.use {
    val bytes = it.readBytes()
    require(bytes.size < 10_000_000)
    parse(bytes.decodeToString())
}

/** Opens the file chooser; [found] gets the backup, or null if the file is not one. */
@Composable
fun rememberImport(found: (Backup?) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            found(withContext(Dispatchers.IO) { runCatching { read(ctx, uri) }.getOrNull() })
        }
    }
    return { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
}

@Composable
fun BackupGroup(cfg: Config, save: (Config) -> Unit, db: Db, imported: () -> Unit) {
    val ctx = LocalContext.current
    fun say(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
    var pending by remember { mutableStateOf<Backup?>(null) }
    var settingsToo by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            say(withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(export(db, cfg).toByteArray()) }
                    tr("Exported")
                }.getOrDefault(tr("Could not write that file"))
            })
        }
    }
    val choose = rememberImport {
        pending = it
        if (it == null) say(tr("That is not a Qiyam backup"))
    }

    Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BackupRow(Icons.Rounded.Share, tr("Export")) { create.launch("qiyam-${LocalDate.now()}.json") }
        BackupRow(Icons.Rounded.Add, tr("Import"), choose)
    }
    pending?.let { b ->
        ModalBottomSheet(onDismissRequest = { pending = null }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${b.entries.size}", style = MaterialTheme.typography.displayMedium)
                Text(tr("logged prayers"))
                if (b.entries.isNotEmpty()) Text(tr("{0} to {1}", b.entries.minOf { it.first }, b.entries.maxOf { it.first }))
                Text(tr("Entries for the same prayer are replaced; the rest are kept."),
                    style = MaterialTheme.typography.bodyMedium)
                if (b.config != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Restore settings too"), Modifier.weight(1f))
                    Switch(settingsToo, { settingsToo = it })
                }
                Button({
                    db.restore(b.entries)
                    if (settingsToo) b.config?.let {
                        // A backup never leaves the app without a name or place it already had.
                        save(it.copy(name = it.name ?: cfg.name, place = it.place ?: cfg.place))
                    }
                    pending = null
                    say(tr("Imported"))
                    imported()
                }, Modifier.fillMaxWidth().height(56.dp)) { Text(tr("Import")) }
            }
        }
    }
}

@Composable
private fun BackupRow(icon: ImageVector, title: String, click: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click)
        .padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Mark(icon, 48.dp)
    Text(title, style = MaterialTheme.typography.titleMedium)
}
