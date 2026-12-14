package com.orbit.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class Session(val api: XtreamApi, val info: AccountInfo)

/** A list of (title, stream URL) and which one to start with. */
data class PlayRequest(val items: List<Pair<String, String>>, val index: Int)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        setContent { OrbitTheme { OrbitApp(store) } }
    }
}

@Composable
fun OrbitApp(store: Store) {
    val scope = rememberCoroutineScope()
    val saved = remember { store.load() }
    var session by remember { mutableStateOf<Session?>(null) }
    var booting by remember { mutableStateOf(saved != null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var series by remember { mutableStateOf<Item?>(null) }
    var play by remember { mutableStateOf<PlayRequest?>(null) }

    fun connect(acc: Account) {
        busy = true
        error = null
        scope.launch {
            try {
                val api = XtreamApi(acc)
                val info = api.login()
                store.save(acc.copy(server = api.serverUsed))
                session = Session(api, info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
                booting = false
            }
        }
    }

    LaunchedEffect(Unit) { saved?.let { connect(it) } }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        val s = session
        when {
            s != null -> {
                HomeScreen(
                    api = s.api,
                    info = s.info,
                    onPlay = { play = it },
                    onOpenSeries = { series = it },
                    onLogout = {
                        store.clear()
                        series = null
                        session = null
                    },
                )
                val sr = series
                if (sr != null) {
                    key(sr.id) {
                        SeriesScreen(s.api, sr, onPlay = { play = it }, onBack = { series = null })
                    }
                }
            }
            booting -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Orbit", color = C.Accent, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(color = C.Accent)
            }
            else -> LoginScreen(saved, busy, error) { connect(it) }
        }

        val p = play
        if (p != null) {
            key(p) { PlayerScreen(p, onBack = { play = null }) }
        }
    }
}
