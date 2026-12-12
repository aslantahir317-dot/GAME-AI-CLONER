package ai.gamecloner

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent

class GameSurface(context: Context) : GLSurfaceView(context) {
    private val gameRenderer = GameRenderer()
    private var previousX = 0f
    private var previousY = 0f
    private var downX = 0f
    private var downY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(gameRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun addCube() = queueEvent { gameRenderer.addCube() }
    fun addTerrainTile() = queueEvent { gameRenderer.addTerrainTile() }
    fun addWallBlock() = queueEvent { gameRenderer.addWallBlock() }
    fun moveSelected(dx: Float, dy: Float, dz: Float) =
        queueEvent { gameRenderer.moveSelected(dx, dy, dz) }
    fun resizeSelected(factor: Float) = queueEvent { gameRenderer.resizeSelected(factor) }
    fun removeSelected() = queueEvent { gameRenderer.removeSelected() }
    fun movePlayer(dx: Float, dz: Float) = queueEvent { gameRenderer.movePlayer(dx, dz) }
    fun jumpPlayer() = queueEvent { gameRenderer.jumpPlayer() }
    fun playerState(username: String, callback: (org.json.JSONObject) -> Unit) = queueEvent { callback(gameRenderer.playerState(username)) }
    fun updateRemotePlayer(username: String, x: Float, y: Float, z: Float) = queueEvent { gameRenderer.updateRemotePlayer(username, x, y, z) }
    fun selectNext() = queueEvent { gameRenderer.selectNext() }

    fun exportScene(): String {
        // The world model is synchronized, so the snapshot is safe from the GL thread.
        return gameRenderer.exportScene()
    }

    fun importScene(json: String) = queueEvent { gameRenderer.importScene(json) }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                gameRenderer.rotate((event.x - previousX) * 0.45f, (event.y - previousY) * 0.45f)
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (kotlin.math.abs(event.x - downX) < 12f &&
                    kotlin.math.abs(event.y - downY) < 12f) {
                    selectNext()
                }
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
