@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package pl.lawinski.radiolauncher

import android.content.Context
import android.util.Log
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.internal.EncryptionConfig
import io.agora.rtc2.video.VideoCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Blok „Drukarka”: stan drukarki Anycubic z chmury (Anycubic.kt), podgląd z kamery przez Agora,
 * pauza / wznów / stop. Kamera włącza się dopiero po dotknięciu (zabiera podgląd aplikacji w telefonie
 * i zużywa dane komórkowe) i sama wyłącza się po 10 minutach albo gdy Kokpit schowa się pod inną aplikacją.
 */

/** Podgląd z kamery drukarki: jeden kanał Agora naraz. */
object PrinterCam {
    private const val TAG = "KokpitDrukarka"
    const val MAX_MS = 10 * 60_000L

    /** null = wyłączona; inaczej opis stanu („Łączę…”, błąd) – pusty tekst = obraz leci */
    val state = mutableStateOf<String?>(null)
    private var engine: RtcEngine? = null
    private var printerUid = 0

    private val handler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.i(TAG, "kamera: w kanale, czekam na obraz")
            if (state.value != "") state.value = "Czekam na obraz z drukarki…"
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.i(TAG, "kamera: nadawca $uid (spodziewany $printerUid)")
        }

        override fun onFirstRemoteVideoFrame(uid: Int, width: Int, height: Int, elapsed: Int) {
            Log.i(TAG, "kamera: pierwsza klatka ${width}x$height od $uid")
            state.value = ""
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            if (uid == printerUid) state.value = "Drukarka przestała nadawać obraz"
        }

        override fun onEncryptionError(errorType: Int) {
            Log.w(TAG, "kamera: błąd szyfrowania $errorType")
            state.value = "Błąd szyfrowania obrazu ($errorType)"
        }

        override fun onError(err: Int) {
            Log.w(TAG, "kamera: błąd Agora $err")
            // 109/110 = token wygasł / zły, 17 = odmowa dołączenia
            if (state.value != "") state.value = "Kamera: błąd $err"
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            Log.i(TAG, "kamera: połączenie $state, powód $reason")
        }
    }

    fun start(ctx: Context, view: TextureView, scope: kotlinx.coroutines.CoroutineScope) {
        if (state.value != null) return
        state.value = "Łączę z kamerą drukarki…"
        scope.launch {
            try {
                val cam = withContext(Dispatchers.IO) { Anycubic.camera() }
                if (state.value == null) return@launch // wyłączona w międzyczasie
                join(ctx.applicationContext, cam, view)
            } catch (e: Exception) {
                Log.w(TAG, "kamera: ${e.message}")
                state.value = e.message ?: "Nie udało się włączyć kamery"
                withContext(Dispatchers.IO) { release() }
            }
        }
    }

    private fun join(ctx: Context, cam: Anycubic.Camera, view: TextureView) {
        printerUid = cam.printerUid
        val e = RtcEngine.create(RtcEngineConfig().apply {
            mContext = ctx
            mAppId = cam.appId
            mChannelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
            mEventHandler = handler
        })
        engine = e
        e.enableVideo()
        val enc = EncryptionConfig().apply {
            encryptionMode = EncryptionConfig.EncryptionMode.AES_256_GCM2
            encryptionKey = cam.key
            cam.salt.copyInto(encryptionKdfSalt, 0, 0, minOf(cam.salt.size, encryptionKdfSalt.size))
        }
        val encOk = e.enableEncryption(true, enc)
        e.setupRemoteVideo(VideoCanvas(view, Constants.RENDER_MODE_FIT, cam.printerUid))
        val joined = e.joinChannel(cam.token, cam.channel, cam.uid, ChannelMediaOptions().apply {
            clientRoleType = Constants.CLIENT_ROLE_AUDIENCE
            channelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
            autoSubscribeVideo = true
            autoSubscribeAudio = false
            publishCameraTrack = false
            publishMicrophoneTrack = false
        })
        Log.i(TAG, "kamera: szyfrowanie $encOk, dołączanie $joined (sól ${cam.salt.size} B)")
        if (joined != 0) state.value = "Kamera: nie udało się dołączyć ($joined)"
    }

    private fun release() {
        engine?.let {
            it.leaveChannel()
            RtcEngine.destroy()
        }
        engine = null
    }

    /** Wyłącza podgląd (RtcEngine.destroy blokuje – poza wątkiem UI). */
    fun stop(scope: kotlinx.coroutines.CoroutineScope) {
        if (state.value == null && engine == null) return
        state.value = null
        scope.launch(Dispatchers.IO) { release() }
    }
}

/** co ile odczytywać stan drukarki, gdy blok jest widoczny (chmura nie lubi częstszych zapytań) */
private const val PRINTER_REFRESH_MS = 60_000L

@Composable
fun PrinterBlock(modifier: Modifier, slot: Slot, act: MainActivity, onSettings: () -> Unit) {
    val visible by act.visible
    val scope = rememberCoroutineScope()
    val st by Anycubic.status
    val error by Anycubic.error
    val busy by Anycubic.busy
    val pending by Anycubic.pending
    val thumb by Anycubic.thumb
    val cam by PrinterCam.state
    var confirmStop by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val texture = remember { TextureView(act) }

    fun reload(force: Boolean = false) {
        if (Anycubic.busy.value || !Anycubic.configured) return
        Anycubic.busy.value = true
        scope.launch {
            withContext(Dispatchers.IO) { Anycubic.refresh(force) }
            Anycubic.busy.value = false
        }
    }
    LaunchedEffect(visible) {
        while (visible && Anycubic.configured) {
            if (System.currentTimeMillis() - (Anycubic.status.value?.time ?: 0) > PRINTER_REFRESH_MS - 1000) reload()
            delay(PRINTER_REFRESH_MS / 4)
        }
    }
    // kamera tylko na widocznym ekranie i najwyżej 10 minut
    LaunchedEffect(visible, cam != null) {
        if (!visible) PrinterCam.stop(scope)
        else if (cam != null) {
            delay(PrinterCam.MAX_MS)
            PrinterCam.stop(scope)
            note = "Kamera wyłączona po 10 minutach"
        }
    }
    DisposableEffect(Unit) { onDispose { PrinterCam.stop(scope) } }
    LaunchedEffect(confirmStop) { if (confirmStop) { delay(4000); confirmStop = false } }
    LaunchedEffect(note) { if (note != null) { delay(6000); note = null } }

    fun send(order: Anycubic.Order) {
        scope.launch { note = withContext(Dispatchers.IO) { Anycubic.order(order) } }
    }

    Block(modifier) {
        Column(Modifier.fillMaxSize().padding(start = d(24), end = d(24), top = d(24), bottom = d(18))) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(d(44))) {
                Box(Modifier.weight(1f)) { Label(Icons.Outlined.Print, st?.name ?: "Drukarka") }
                if (busy || pending != null) CircularProgressIndicator(Modifier.size(d(26)), color = Accent, strokeWidth = d(3))
                else if (Anycubic.configured) HeadButton(Icons.Outlined.Refresh, "Odśwież stan drukarki") { reload(force = true) }
                if (Anycubic.configured) {
                    Spacer(Modifier.width(d(10)))
                    HeadButton(if (cam != null) Icons.Outlined.VideocamOff else Icons.Outlined.Videocam, if (cam != null) "Wyłącz kamerę" else "Włącz kamerę") {
                        if (cam != null) PrinterCam.stop(scope) else PrinterCam.start(act, texture, scope)
                    }
                }
            }
            if (!Anycubic.configured) {
                Column(Modifier.fillMaxSize().combinedClickable(onClick = onSettings), verticalArrangement = Arrangement.Center) {
                    Text("Połącz drukarkę Anycubic", color = Accent, fontSize = s(24))
                    Text("Ustawienia → Dom → Token Anycubic", color = Dim, fontSize = s(19), modifier = Modifier.padding(top = d(8)))
                }
                return@Column
            }
            val wide = slot.w > 1
            val picture: @Composable (Modifier) -> Unit = { m ->
                PrinterPicture(m, texture, cam, thumb) { if (cam == null) PrinterCam.start(act, texture, scope) }
            }
            val info: @Composable (Modifier, Boolean) -> Unit = { m, stretch ->
                PrinterInfo(m, stretch, st, error, note ?: pending?.let { "Wysyłam: $it…" }, confirmStop,
                    onPause = { send(Anycubic.Order.PAUSE) }, onResume = { send(Anycubic.Order.RESUME) },
                    onStop = { if (confirmStop) { confirmStop = false; send(Anycubic.Order.STOP) } else confirmStop = true },
                    enabled = pending == null)
            }
            if (wide) Row(Modifier.fillMaxSize().padding(top = d(12)), horizontalArrangement = Arrangement.spacedBy(d(18))) {
                picture(Modifier.weight(1.1f).fillMaxHeight())
                info(Modifier.weight(1f).fillMaxHeight(), true)
            } else Column(Modifier.fillMaxSize().padding(top = d(10)), verticalArrangement = Arrangement.spacedBy(d(10))) {
                // wąski klocek: obraz tylko przy włączonej kamerze albo w wysokim klocku
                val pic = cam != null || slot.h > 1
                if (pic) picture(Modifier.fillMaxWidth().weight(1f))
                info(Modifier.fillMaxWidth().then(if (pic) Modifier else Modifier.weight(1f)), !pic)
            }
        }
    }
}

@Composable
private fun HeadButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(d(44)).kokpitSurface(d(12), fill = false).combinedClickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Dim, modifier = Modifier.size(d(28)))
    }
}

/** Obraz z kamery (gdy włączona) albo miniatura drukowanego modelu z chmury. */
@Composable
private fun PrinterPicture(modifier: Modifier, texture: TextureView, cam: String?, thumb: android.graphics.Bitmap?, onTap: () -> Unit) {
    Box(modifier.clip(LocalTheme.current.shape(d(14))).background(Color.Black).combinedClickable(onClick = onTap), contentAlignment = Alignment.Center) {
        if (cam != null) {
            AndroidView(factory = { texture }, modifier = Modifier.fillMaxSize())
            if (cam.isNotEmpty()) Text(cam, color = Txt, fontSize = s(18), modifier = Modifier.padding(d(14)).background(Color(0x99000000)).padding(d(8)))
        } else if (thumb != null) {
            Image(thumb.asImageBitmap(), "Drukowany model", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(d(10)))
            Row(Modifier.align(Alignment.BottomEnd).padding(d(10)), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Videocam, null, tint = Dim, modifier = Modifier.size(d(22)))
                Text(" dotknij – kamera", color = Dim, fontSize = s(15))
            }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Videocam, null, tint = Dim, modifier = Modifier.size(d(44)))
            Text("Dotknij, aby włączyć kamerę", color = Dim, fontSize = s(17), modifier = Modifier.padding(top = d(6)))
        }
    }
}

@Composable
private fun PrinterInfo(
    modifier: Modifier, stretch: Boolean, st: Anycubic.Status?, error: String?, note: String?, confirmStop: Boolean,
    onPause: () -> Unit, onResume: () -> Unit, onStop: () -> Unit, enabled: Boolean,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(d(6))) {
        val job = st?.job
        when {
            st == null -> Text(error ?: "Łączę z chmurą Anycubic…", color = if (error != null) Warn else Dim, fontSize = s(19), maxLines = 4, overflow = TextOverflow.Ellipsis)
            !st.online -> Text("Drukarka offline", color = Warn, fontSize = s(22))
            job == null || !job.active -> {
                Text("Wolna", color = Txt, fontSize = s(26), fontWeight = FontWeight.Medium)
                if (job != null) Text("Ostatnio: ${job.file} – ${Anycubic.statusText(job)}", color = Dim, fontSize = s(17), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            else -> {
                Text(job.file, color = Txt, fontSize = s(19), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${job.progress}%", color = Txt, fontSize = s(40), fontWeight = FontWeight.Medium)
                    Text("  " + Anycubic.statusText(job), color = if (job.paused) Warn else Accent, fontSize = s(20), modifier = Modifier.padding(bottom = d(6)))
                }
                LinearProgressIndicator(
                    progress = { job.progress / 100f }, modifier = Modifier.fillMaxWidth().height(d(8)),
                    color = if (job.paused) Warn else Accent, trackColor = Line, drawStopIndicator = {},
                )
                val parts = buildList {
                    job.remainMin?.let { add("zostało " + Anycubic.minutes(it)) }
                    if (job.layer != null && job.layers != null && job.layers > 0) add("warstwa ${job.layer}/${job.layers}")
                }
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), color = Dim, fontSize = s(17), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (st != null) {
            val temps = buildList {
                st.nozzle?.let { add("dysza ${it.toInt()}°" + (st.nozzleTarget?.let { t -> "/${t.toInt()}" } ?: "")) }
                st.bed?.let { add("stół ${it.toInt()}°" + (st.bedTarget?.let { t -> "/${t.toInt()}" } ?: "")) }
            }
            if (temps.isNotEmpty()) Text(temps.joinToString(" · "), color = Dim, fontSize = s(17), maxLines = 1)
            if (error != null) Text(error, color = Warn, fontSize = s(15), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // przyciski na dole bloku; pod obrazem (wąski, wysoki blok) zaraz pod tekstem
        if (stretch) Spacer(Modifier.weight(1f))
        note?.let { Text(it, color = Accent, fontSize = s(16), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (job?.active == true && st.online) Row(horizontalArrangement = Arrangement.spacedBy(d(12))) {
            if (job.paused) OrderButton(Icons.Outlined.PlayArrow, "Wznów", Accent, enabled, onResume, Modifier.weight(1f))
            else OrderButton(Icons.Outlined.Pause, "Pauza", Txt, enabled, onPause, Modifier.weight(1f))
            OrderButton(Icons.Outlined.Stop, if (confirmStop) "Na pewno?" else "Stop", Warn, enabled, onStop, Modifier.weight(1f), active = confirmStop)
        }
    }
}

@Composable
private fun OrderButton(icon: ImageVector, text: String, tint: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier, active: Boolean = false) {
    Row(
        modifier.height(d(64)).kokpitSurface(d(16), active = active).combinedClickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else Dim, modifier = Modifier.size(d(30)))
        Text(" $text", color = if (enabled) tint else Dim, fontSize = s(20), maxLines = 1)
    }
}
