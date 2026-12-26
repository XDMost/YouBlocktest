package com.most.youblock.game

import java.util.concurrent.ConcurrentHashMap

/** Описание текстового поля ввода, отображаемого поверх игрового Canvas. */
data class TextFieldOverlayState(
    val name: String,
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 220f,
    val h: Float = 52f,
    val text: String = "",
    val placeholder: String = "",
    val visible: Boolean = true,
    val version: Int = 0
)

/** Команда воспроизведения/позиционирования видео поверх игрового экрана. */
data class VideoOverlayCommand(
    val filePath: String = "",
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 320f,
    val h: Float = 180f,
    val fullscreen: Boolean = false,
    val playing: Boolean = false,
    val version: Int = 0
)

/** Состояние, общее для меню/оверлеев на Android и игры libGDX (без Android-зависимостей). */
object GameMenuBridge {
    @Volatile
    var showCoords: Boolean = false

    @Volatile
    var showDebug: Boolean = false

    @Volatile
    var freeCamera: Boolean = false

    @Volatile
    var showHitboxes: Boolean = false

    /** Координаты вьюпорта libGDX в пикселях экрана (для точного позиционирования EditText/VideoView). */
    @Volatile
    var worldWidth: Float = 1280f

    @Volatile
    var worldHeight: Float = 720f

    val textFields: ConcurrentHashMap<String, TextFieldOverlayState> = ConcurrentHashMap()
    val textFieldValues: ConcurrentHashMap<String, String> = ConcurrentHashMap()

    @Volatile
    var videoCommand: VideoOverlayCommand = VideoOverlayCommand()

    @Volatile
    var onPlaySound: ((filePath: String, volume: Float) -> Unit)? = null

    @Volatile
    var onStopSounds: (() -> Unit)? = null

    @Volatile
    var onSetVolume: ((volume: Float) -> Unit)? = null

    @Volatile
    var lastAudioError: String? = null

    fun setOrUpdateTextField(
        name: String,
        updater: (TextFieldOverlayState?) -> TextFieldOverlayState
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val prev = textFields[clean]
        val next = updater(prev)
        textFields[clean] = next
        if (prev == null || prev.version != next.version) {
            textFieldValues[clean] = next.text
        }
    }

    fun getTextFieldValue(name: String): String {
        val clean = name.trim()
        return textFieldValues[clean] ?: textFields[clean]?.text ?: ""
    }

    fun removeTextField(name: String) {
        val clean = name.trim()
        textFields.remove(clean)
        textFieldValues.remove(clean)
    }

    fun updateVideo(updater: (VideoOverlayCommand) -> VideoOverlayCommand) {
        videoCommand = updater(videoCommand)
    }

    fun clearOverlays() {
        textFields.clear()
        textFieldValues.clear()
        lastAudioError = null
        val prevVer = videoCommand.version
        videoCommand = VideoOverlayCommand(playing = false, version = prevVer + 1)
    }
}
