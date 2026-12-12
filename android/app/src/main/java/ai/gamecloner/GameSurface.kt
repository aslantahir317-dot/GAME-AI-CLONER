package ai.gamecloner

import android.content.Context
import android.opengl.GLSurfaceView

class GameSurface(context: Context) : GLSurfaceView(context) {
    private val gameRenderer = GameRenderer()

    init {
        setEGLContextClientVersion(2)
        setRenderer(gameRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun rotate(dx: Float, dy: Float) {
        gameRenderer.rotate(dx, dy)
    }
}
