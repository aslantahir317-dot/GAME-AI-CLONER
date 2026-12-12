package ai.gamecloner

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent

class GameSurface(context: Context) : GLSurfaceView(context) {
    private val gameRenderer = GameRenderer()
    private var previousX = 0f
    private var previousY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(gameRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                gameRenderer.rotate((event.x - previousX) * 0.45f, (event.y - previousY) * 0.45f)
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
