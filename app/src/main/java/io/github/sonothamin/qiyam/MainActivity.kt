@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("qiyam", MODE_PRIVATE)
        val db = Db(applicationContext)
        setContent {
            QiyamTheme {
                var name by remember { mutableStateOf(prefs.getString("name", null)) }
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var version by remember { mutableIntStateOf(0) }
                var editing by remember { mutableStateOf<Pair<LocalDate, Int>?>(null) }
                Scaffold(bottomBar = {
                    if (name != null) NavigationBar {
                        listOf("Today", "Journey").forEachIndexed { i, label ->
                            NavigationBarItem(tab == i, { tab = i },
                                icon = { Text(listOf("☪", "▦")[i], style = MaterialTheme.typography.titleLarge) },
                                label = { Text(label) })
                        }
                    }
                }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        val n = name
                        if (n == null) Onboarding(prefs) { name = it }
                        else if (tab == 0) Today(n, prefs, db, version) { d, p -> editing = d to p }
                        else Journey(db, version) { d, p -> editing = d to p }
                    }
                }
                editing?.let { (date, i) ->
                    ModalBottomSheet(onDismissRequest = { editing = null }) {
                        Column(Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(PRAYERS[i].second, fontFamily = Amiri, style = MaterialTheme.typography.displayMedium)
                            Text(PRAYERS[i].first, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(24.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Status.entries.drop(1).forEach { s ->
                                    Surface(onClick = { db.set(date, i, s); version++; editing = null },
                                        shape = MaterialTheme.shapes.large) {
                                        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            StatusStar(s, 60); Text(s.label)
                                        }
                                    }
                                }
                            }
                            TextButton({ db.set(date, i, Status.NONE); version++; editing = null }) { Text("Clear log") }
                        }
                    }
                }
            }
        }
    }
}
