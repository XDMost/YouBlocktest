package com.most.youblock.game

/** Состояние, общее для меню на Canvas (Android) и игры. */
object GameMenuBridge {
    @Volatile
    var showCoords: Boolean = false

    @Volatile
    var showDebug: Boolean = false
}
