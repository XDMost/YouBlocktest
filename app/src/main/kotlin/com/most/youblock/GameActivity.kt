package com.most.youblock

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.most.youblock.game.YouBlockGame

/**
 * Запускает игру libGDX. Отдельная активность нужна, потому что
 * AndroidApplication наследуется от Activity, а главный экран построен на Compose.
 */
class GameActivity : AndroidApplication() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        initialize(YouBlockGame(), config)
    }
}
