package org.decodethefuture.osada

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.decodethefuture.osada.game.GameController
import org.decodethefuture.osada.game.ui.GameScreen

/** The test launcher: the whole game lives in the :game library. */
class MainActivity : ComponentActivity() {
    private lateinit var controller: GameController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        controller = GameController(this)
        setContent { GameScreen(controller) }
    }

    override fun onPause() {
        super.onPause()
        controller.onPause()
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }
}
