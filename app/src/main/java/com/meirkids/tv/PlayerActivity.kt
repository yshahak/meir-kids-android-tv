package com.meirkids.tv

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_IDX = "idx"
        private const val TAG = "MeirKidsTV"
        private const val SEEK_MS = 10_000L
        private const val COUNTDOWN = 5
    }
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView
    private lateinit var topBar: View
    private lateinit var epTitle: TextView
    private lateinit var nextBtn: View
    private lateinit var nextOverlay: View
    private lateinit var nextText: TextView
    private lateinit var playNow: View
    private var episode: Episode? = null
    private var loadJob: Job? = null
    private val handler = Handler(Looper.getMainLooper())
    private var countdown = 0
    private var ready = false

    private val saver = object : Runnable {
        override fun run() { saveProgress(); handler.postDelayed(this, 5000) }
    }
    private val tick = object : Runnable {
        override fun run() {
            countdown--
            if (countdown <= 0) playNext() else { updateNextText(); handler.postDelayed(this, 1000) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Catalog.load(this)
        setContentView(R.layout.activity_player)
        playerView = findViewById(R.id.playerView)
        status = findViewById(R.id.status)
        topBar = findViewById(R.id.topBar)
        epTitle = findViewById(R.id.epTitle)
        nextBtn = findViewById(R.id.nextBtn)
        nextOverlay = findViewById(R.id.nextOverlay)
        nextText = findViewById(R.id.nextText)
        playNow = findViewById(R.id.playNow)

        player = ExoPlayer.Builder(this).setSeekBackIncrementMs(SEEK_MS).setSeekForwardIncrementMs(SEEK_MS).build()
        playerView.player = player
        playerView.keepScreenOn = true
        playerView.controllerShowTimeoutMs = 4000
        playerView.setShowNextButton(false)
        playerView.setShowPreviousButton(false)
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            topBar.visibility = if (v == View.VISIBLE && nextOverlay.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        })
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) { ready = true; status.visibility = View.GONE }
                if (state == Player.STATE_ENDED) onEnded()
            }
            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "player error ${error.errorCodeName}", error)
                showError("שגיאת נגן (${error.errorCodeName})")
            }
        })
        nextBtn.setOnClickListener { playNext() }
        playNow.setOnClickListener { playNext() }
        findViewById<View>(R.id.cancelNext).setOnClickListener { cancelNext(); finish() }

        val ep = Catalog.episode(intent.getLongExtra(EXTRA_IDX, 0L))
        if (ep == null) { showError("הפרק לא נמצא"); return }
        start(ep)
    }

    private fun start(ep: Episode) {
        saveProgress()
        cancelNext()
        episode = ep
        ready = false
        player.stop(); player.clearMediaItems()
        epTitle.text = "${ep.series.title} · ${ep.badge}\n${ep.title}"
        nextBtn.visibility = if (Catalog.next(ep) != null) View.VISIBLE else View.GONE
        status.background = null
        status.text = "טוען פרק...\n${ep.title}"
        status.visibility = View.VISIBLE
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            try {
                val url = withContext(Dispatchers.IO) { StreamResolver.resolve(applicationContext, ep.idx) }
                val saved = ProgressStore.get(this@PlayerActivity, ep.idx)
                val startAt = if (saved != null && saved.positionMs >= 10_000 && (saved.durationMs <= 0 || saved.positionMs < saved.durationMs * 0.9)) saved.positionMs else 0L
                val item = MediaItem.Builder().setUri(url).apply { if (url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
                Log.i(TAG, "play ${ep.idx} startAt=$startAt")
                player.setMediaItem(item, startAt)
                player.prepare()
                player.playWhenReady = true
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                Log.e(TAG, "resolve failed ${ep.idx}", e)
                showError("לא הצלחתי לטעון את הפרק\n${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun saveProgress() {
        val ep = episode ?: return
        if (!ready) return
        val dur = player.duration.takeIf { it > 0 } ?: return
        ProgressStore.save(this, ep, player.currentPosition.coerceAtLeast(0), dur)
    }

    private fun onEnded() {
        val ep = episode ?: return
        val dur = player.duration.takeIf { it > 0 } ?: 1L
        ProgressStore.save(this, ep, dur, dur)
        val next = Catalog.next(ep)
        if (next == null) { finish(); return }
        playerView.hideController()
        topBar.visibility = View.GONE
        countdown = COUNTDOWN
        updateNextText()
        nextOverlay.visibility = View.VISIBLE
        playNow.requestFocus()
        handler.postDelayed(tick, 1000)
    }

    private fun updateNextText() {
        val next = episode?.let { Catalog.next(it) } ?: return
        nextText.text = "הפרק הבא: ${next.title}\nמתחיל בעוד $countdown שניות..."
    }

    private fun cancelNext() {
        handler.removeCallbacks(tick)
        nextOverlay.visibility = View.GONE
    }

    private fun playNext() {
        val next = episode?.let { Catalog.next(it) } ?: return
        if (ready && player.playbackState != Player.STATE_ENDED) saveProgress()
        start(next)
    }

    private fun showError(msg: String) {
        status.visibility = View.VISIBLE
        status.setBackgroundResource(R.drawable.overlay_bg)
        status.text = "$msg\n\n(לחצו חזור)"
    }

    private fun togglePlay() { if (!ready) return; if (player.isPlaying) player.pause() else player.play(); playerView.showController() }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (code == KeyEvent.KEYCODE_BACK) { saveProgress(); cancelNext(); finish(); return true }
            if (nextOverlay.visibility == View.VISIBLE) return super.dispatchKeyEvent(event)
            when (code) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { togglePlay(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); return true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); playerView.showController(); return true }
                KeyEvent.KEYCODE_MEDIA_NEXT -> { playNext(); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { player.seekForward(); playerView.showController(); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { player.seekBack(); playerView.showController(); return true }
            }
            val controlsShown = playerView.isControllerFullyVisible || topBar.hasFocus()
            if (!controlsShown) {
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { player.seekBack(); playerView.showController(); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { player.seekForward(); playerView.showController(); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { togglePlay(); return true }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { playerView.showController(); return true }
                }
            } else if (code == KeyEvent.KEYCODE_DPAD_UP && !topBar.hasFocus() && nextBtn.visibility == View.VISIBLE) {
                playerView.showController(); nextBtn.requestFocus(); return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() { super.onPause(); saveProgress(); handler.removeCallbacks(saver) }
    override fun onResume() { super.onResume(); handler.postDelayed(saver, 5000) }
    override fun onStop() { super.onStop(); saveProgress(); player.pause() }
    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        playerView.player = null
        player.release()
    }
}
