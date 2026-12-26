package com.most.youblock.player

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.VideoView
import com.most.youblock.game.GameMenuBridge
import com.most.youblock.game.TextFieldOverlayState
import java.io.File

/**
 * Управляет нативными Android-оверлеями (EditText и VideoView)
 * в экспортированном автономном APK-плеере.
 */
class StandaloneOverlaysController(
    private val context: Context,
    private val container: FrameLayout
) {
    private val handler = Handler(Looper.getMainLooper())
    private val fieldViews = LinkedHashMap<String, EditText>()
    private val appliedVersions = HashMap<String, Int>()
    private var videoView: VideoView? = null
    private var lastVideoVersion = -1
    private var lastVideoPath = ""
    private var running = false
    private var suppressingText = false
    private val activeAudio = ArrayList<MediaPlayer>()
    private val audioPaths = HashMap<MediaPlayer, String>()
    private val lastAudioStartMs = HashMap<String, Long>()
    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            syncTextFields()
            syncVideo()
            handler.postDelayed(this, 60L)
        }
    }

    private val playSoundCb: (String, Float) -> Unit = { path, vol -> handler.post { playNativeAudio(path, vol) } }
    private val stopSoundsCb: () -> Unit = { handler.post { stopAllNativeAudio() } }
    private val setVolumeCb: (Float) -> Unit = { vol -> handler.post { setNativeAudioVolume(vol) } }

    init {
        GameMenuBridge.onPlaySound = playSoundCb
        GameMenuBridge.onStopSounds = stopSoundsCb
        GameMenuBridge.onSetVolume = setVolumeCb
    }

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
    }

    fun dispose() {
        stop()
        if (GameMenuBridge.onPlaySound === playSoundCb) GameMenuBridge.onPlaySound = null
        if (GameMenuBridge.onStopSounds === stopSoundsCb) GameMenuBridge.onStopSounds = null
        if (GameMenuBridge.onSetVolume === setVolumeCb) GameMenuBridge.onSetVolume = null
        stopAllNativeAudio()
        for (v in fieldViews.values) {
            container.removeView(v)
        }
        fieldViews.clear()
        appliedVersions.clear()
        videoView?.let {
            try { it.stopPlayback() } catch (_: Exception) {}
            container.removeView(it)
        }
        videoView = null
        GameMenuBridge.clearOverlays()
    }

    private fun playNativeAudio(filePath: String, volume: Float) {
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) {
            GameMenuBridge.lastAudioError = "Файл не найден: ${file.name}"
            return
        }
        val now = SystemClock.elapsedRealtime()
        val prevMs = lastAudioStartMs[filePath] ?: 0L
        if (now - prevMs < 100L && audioPaths.values.any { it == filePath }) {
            return
        }
        lastAudioStartMs[filePath] = now

        while (activeAudio.size >= 8) {
            releaseAudio(activeAudio.removeAt(0))
        }

        val vol = volume.coerceIn(0f, 1f)
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(audioAttrs)
            try {
                mp.setDataSource(context, Uri.fromFile(file))
            } catch (_: Exception) {
                java.io.FileInputStream(file).use { fis -> mp.setDataSource(fis.fd) }
            }
            mp.setVolume(vol, vol)
            mp.setOnPreparedListener { ready ->
                try {
                    ready.start()
                    GameMenuBridge.lastAudioError = null
                } catch (e: Exception) {
                    GameMenuBridge.lastAudioError = "Ошибка звука (${file.name}): ${e.message ?: "start"}"
                    releaseAudio(ready)
                }
            }
            mp.setOnCompletionListener { done -> releaseAudio(done) }
            mp.setOnErrorListener { failed, what, extra ->
                GameMenuBridge.lastAudioError = "Ошибка звука (${file.name}): $what/$extra"
                releaseAudio(failed)
                true
            }
            activeAudio.add(mp)
            audioPaths[mp] = filePath
            mp.prepareAsync()
        } catch (e: Exception) {
            GameMenuBridge.lastAudioError = "Ошибка звука (${file.name}): ${e.message ?: e.javaClass.simpleName}"
            releaseAudio(mp)
        }
    }

    private fun setNativeAudioVolume(volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        for (mp in activeAudio) {
            try { mp.setVolume(vol, vol) } catch (_: Exception) {}
        }
    }

    private fun stopAllNativeAudio() {
        val copy = activeAudio.toList()
        activeAudio.clear()
        audioPaths.clear()
        lastAudioStartMs.clear()
        for (mp in copy) {
            releaseAudio(mp)
        }
    }

    private fun releaseAudio(mp: MediaPlayer) {
        activeAudio.remove(mp)
        audioPaths.remove(mp)
        try { mp.stop() } catch (_: Exception) {}
        try { mp.release() } catch (_: Exception) {}
    }

    private fun syncTextFields() {
        val active = GameMenuBridge.textFields
        val rootW = container.width.toFloat()
        val rootH = container.height.toFloat()
        if (rootW <= 0f || rootH <= 0f) return
        val worldW = GameMenuBridge.worldWidth.coerceAtLeast(1f)
        val worldH = GameMenuBridge.worldHeight.coerceAtLeast(1f)
        val scaleX = rootW / worldW
        val scaleY = rootH / worldH

        val removedKeys = fieldViews.keys.filter { !active.containsKey(it) }
        for (k in removedKeys) {
            fieldViews.remove(k)?.let { container.removeView(it) }
            appliedVersions.remove(k)
        }

        for ((name, state) in active) {
            val edit = fieldViews.getOrPut(name) { createFieldView(name).also { container.addView(it) } }
            edit.visibility = if (state.visible) View.VISIBLE else View.GONE
            if (edit.hint?.toString() != state.placeholder) {
                edit.hint = state.placeholder
            }
            val prevVer = appliedVersions[name] ?: -1
            if (prevVer != state.version) {
                appliedVersions[name] = state.version
                suppressingText = true
                edit.setText(state.text)
                edit.setSelection(state.text.length)
                suppressingText = false
            }
            applyRect(edit, state, rootW, rootH, scaleX, scaleY)
        }
    }

    private fun createFieldView(name: String): EditText {
        val bg = GradientDrawable().apply {
            setColor(Color.argb(228, 38, 41, 46))
            setStroke((1.5f * context.resources.displayMetrics.density).toInt(), Color.rgb(31, 157, 139))
            cornerRadius = 10f * context.resources.displayMetrics.density
        }
        return EditText(context).apply {
            background = bg
            setTextColor(Color.rgb(228, 230, 222))
            setHintTextColor(Color.rgb(142, 146, 141))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isSingleLine = true
            val padH = (12f * context.resources.displayMetrics.density).toInt()
            setPadding(padH, 0, padH, 0)
            gravity = Gravity.CENTER_VERTICAL
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (!suppressingText) {
                        GameMenuBridge.textFieldValues[name] = s?.toString() ?: ""
                    }
                }
            })
        }
    }

    private fun applyRect(
        view: View,
        state: TextFieldOverlayState,
        rootW: Float,
        rootH: Float,
        scaleX: Float,
        scaleY: Float
    ) {
        val pxW = (state.w * scaleX).toInt().coerceAtLeast(80)
        val pxH = (state.h * scaleY).toInt().coerceAtLeast(48)
        val centerX = (GameMenuBridge.worldWidth * 0.5f + state.x) * scaleX
        val centerY = (GameMenuBridge.worldHeight * 0.5f - state.y) * scaleY
        val left = (centerX - pxW * 0.5f).toInt().coerceIn(0, (rootW - pxW).toInt().coerceAtLeast(0))
        val top = (centerY - pxH * 0.5f).toInt().coerceIn(0, (rootH - pxH).toInt().coerceAtLeast(0))
        val lp = view.layoutParams as? FrameLayout.LayoutParams
        if (lp == null || lp.width != pxW || lp.height != pxH || lp.leftMargin != left || lp.topMargin != top) {
            view.layoutParams = FrameLayout.LayoutParams(pxW, pxH).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = left
                topMargin = top
            }
        }
    }

    private fun syncVideo() {
        val cmd = GameMenuBridge.videoCommand
        if (!cmd.playing) {
            videoView?.let { vv ->
                if (vv.visibility == View.VISIBLE || vv.isPlaying) {
                    try { vv.stopPlayback() } catch (_: Exception) {}
                    vv.visibility = View.GONE
                }
            }
            lastVideoVersion = cmd.version
            lastVideoPath = ""
            return
        }

        val rootW = container.width.toFloat()
        val rootH = container.height.toFloat()
        if (rootW <= 0f || rootH <= 0f) return

        val vv = videoView ?: VideoView(context).also { created ->
            created.setOnCompletionListener {
                GameMenuBridge.updateVideo { prev -> prev.copy(playing = false, version = prev.version + 1) }
            }
            created.setOnErrorListener { _, _, _ ->
                GameMenuBridge.updateVideo { prev -> prev.copy(playing = false, version = prev.version + 1) }
                true
            }
            container.addView(created, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            videoView = created
        }

        if (cmd.fullscreen) {
            val lp = vv.layoutParams as? FrameLayout.LayoutParams
            if (lp == null || lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                vv.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
        } else {
            val worldW = GameMenuBridge.worldWidth.coerceAtLeast(1f)
            val worldH = GameMenuBridge.worldHeight.coerceAtLeast(1f)
            val scaleX = rootW / worldW
            val scaleY = rootH / worldH
            val pxW = (cmd.w * scaleX).toInt().coerceAtLeast(80)
            val pxH = (cmd.h * scaleY).toInt().coerceAtLeast(60)
            val left = ((worldW * 0.5f + cmd.x) * scaleX - pxW * 0.5f).toInt().coerceIn(0, (rootW - pxW).toInt().coerceAtLeast(0))
            val top = ((worldH * 0.5f - cmd.y) * scaleY - pxH * 0.5f).toInt().coerceIn(0, (rootH - pxH).toInt().coerceAtLeast(0))
            val lp = vv.layoutParams as? FrameLayout.LayoutParams
            if (lp == null || lp.width != pxW || lp.height != pxH || lp.leftMargin != left || lp.topMargin != top) {
                vv.layoutParams = FrameLayout.LayoutParams(pxW, pxH).apply {
                    gravity = Gravity.TOP or Gravity.START
                    leftMargin = left
                    topMargin = top
                }
            }
        }

        if (cmd.version != lastVideoVersion || cmd.filePath != lastVideoPath) {
            lastVideoVersion = cmd.version
            lastVideoPath = cmd.filePath
            val file = File(cmd.filePath)
            if (file.exists()) {
                vv.visibility = View.VISIBLE
                vv.setVideoURI(Uri.fromFile(file))
                vv.start()
            } else {
                vv.visibility = View.GONE
            }
        }
    }
}
