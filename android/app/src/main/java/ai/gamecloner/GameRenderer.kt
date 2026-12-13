package ai.gamecloner

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import ai.gamecloner.engine.Vec3
import ai.gamecloner.engine.WorldModel
import ai.gamecloner.engine.WorldObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GameRenderer : GLSurfaceView.Renderer {
    @Volatile private var angleX = 28f
    @Volatile private var angleY = 35f
    @Volatile private var cameraDistance = 12f
    private val world = WorldModel()
    private val remoteWorld = WorldModel()
    private val remoteIds = mutableMapOf<String, String>()
    @Volatile private var selectedId: String? = null
    private var playerId: String = ""
    @Volatile private var verticalVelocity = 0f
    private var lastFrameNanos = 0L
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val viewProjection = FloatArray(16)
    private val inverseViewProjection = FloatArray(16)
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var matrixHandle = 0
    private lateinit var vertices: FloatBuffer

    private val cube = floatArrayOf(
        -1f,-1f,1f, 1f,-1f,1f, 1f,1f,1f, -1f,-1f,1f, 1f,1f,1f, -1f,1f,1f,
        1f,-1f,-1f, -1f,-1f,-1f, -1f,1f,-1f, 1f,-1f,-1f, -1f,1f,-1f, 1f,1f,-1f,
        -1f,1f,1f, 1f,1f,1f, 1f,1f,-1f, -1f,1f,1f, 1f,1f,-1f, -1f,1f,-1f,
        -1f,-1f,-1f, 1f,-1f,-1f, 1f,-1f,1f, -1f,-1f,-1f, 1f,-1f,1f, -1f,-1f,1f,
        1f,-1f,1f, 1f,-1f,-1f, 1f,1f,-1f, 1f,-1f,1f, 1f,1f,-1f, 1f,1f,1f,
        -1f,-1f,-1f, -1f,-1f,1f, -1f,1f,1f, -1f,-1f,-1f, -1f,1f,1f, -1f,1f,-1f
    )

    init {
        world.add(WorldObject(name = "Ground", position = Vec3(0f, -0.25f, 0f),
            scale = Vec3(8f, 0.25f, 8f), color = 0xFF397B58.toInt()))
        playerId = world.add(WorldObject(name = "Player", position = Vec3(0f, 0.4f, 0f),
            scale = Vec3(0.4f, 0.4f, 0.4f), color = 0xFF45D6C5.toInt())).id
        addCube()
    }

    @Synchronized fun movePlayer(dx: Float, dz: Float) {
        world.move(playerId, Vec3(dx.coerceIn(-0.5f, 0.5f), 0f, dz.coerceIn(-0.5f, 0.5f)))
    }

    @Synchronized fun playerState(username: String): org.json.JSONObject {
        val p = world.objects.firstOrNull { it.id == playerId }?.position ?: Vec3()
        return org.json.JSONObject().put("username", username.take(20))
            .put("x", p.x).put("y", p.y).put("z", p.z)
    }

    @Synchronized fun updateRemotePlayer(username: String, x: Float, y: Float, z: Float) {
        val safeName = username.filter { it.isLetterOrDigit() || it == '_' }.take(20).ifBlank { "Player" }
        val id = remoteIds[safeName]
        if (id == null) {
            val obj = remoteWorld.add(WorldObject(name = safeName, position = Vec3(x, y, z),
                scale = Vec3(0.38f, 0.38f, 0.38f), color = 0xFFFF8A4C.toInt()))
            remoteIds[safeName] = obj.id
        } else {
            val current = remoteWorld.objects.firstOrNull { it.id == id }?.position ?: Vec3(x, y, z)
            remoteWorld.move(id, Vec3(x - current.x, y - current.y, z - current.z))
        }
    }

    @Synchronized fun jumpPlayer() {
        val player = world.objects.firstOrNull { it.id == playerId } ?: return
        if (player.position.y <= 0.405f) verticalVelocity = 5.2f
    }

    @Synchronized fun selectNext() {
        val editable = world.objects.filter { it.id != playerId && it.name != "Ground" }
        if (editable.isEmpty()) { selectedId = null; return }
        val current = editable.indexOfFirst { it.id == selectedId }
        selectedId = editable[(current + 1) % editable.size].id
    }

    /**
     * Select the nearest editable object intersected by a ray from the screen touch.
     * Called on the GL thread so the camera matrices and scene snapshot stay consistent.
     */
    @Synchronized fun selectAt(screenX: Float, screenY: Float, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val ndcX = (2f * screenX / width) - 1f
        val ndcY = 1f - (2f * screenY / height)
        if (!Matrix.invertM(inverseViewProjection, 0, viewProjection, 0)) {
            selectedId = null
            return
        }

        fun unproject(z: Float): FloatArray? {
            val input = floatArrayOf(ndcX, ndcY, z, 1f)
            val output = FloatArray(4)
            Matrix.multiplyMV(output, 0, inverseViewProjection, 0, input, 0)
            if (kotlin.math.abs(output[3]) < 1e-6f) return null
            val inverseW = 1f / output[3]
            return floatArrayOf(output[0] * inverseW, output[1] * inverseW, output[2] * inverseW)
        }

        val nearPoint = unproject(-1f) ?: return
        val farPoint = unproject(1f) ?: return
        val direction = floatArrayOf(
            farPoint[0] - nearPoint[0],
            farPoint[1] - nearPoint[1],
            farPoint[2] - nearPoint[2]
        )
        val length = kotlin.math.sqrt(
            direction[0] * direction[0] +
            direction[1] * direction[1] +
            direction[2] * direction[2]
        )
        if (length < 1e-6f) return
        for (i in direction.indices) direction[i] /= length

        var nearestDistance = Float.POSITIVE_INFINITY
        var nearestId: String? = null
        world.objects.asSequence()
            .filter { it.id != playerId && it.name != "Ground" }
            .forEach { obj ->
                val distance = rayBoxDistance(nearPoint, direction, obj)
                if (distance != null && distance < nearestDistance) {
                    nearestDistance = distance
                    nearestId = obj.id
                }
            }
        selectedId = nearestId
    }

    private fun rayBoxDistance(
        origin: FloatArray,
        direction: FloatArray,
        obj: WorldObject
    ): Float? {
        val center = floatArrayOf(obj.position.x, obj.position.y, obj.position.z)
        val extent = floatArrayOf(obj.scale.x, obj.scale.y, obj.scale.z)
        var entry = 0f
        var exit = Float.POSITIVE_INFINITY

        for (axis in 0..2) {
            val minimum = center[axis] - extent[axis]
            val maximum = center[axis] + extent[axis]
            val rayDirection = direction[axis]
            if (kotlin.math.abs(rayDirection) < 1e-6f) {
                if (origin[axis] < minimum || origin[axis] > maximum) return null
                continue
            }
            val first = (minimum - origin[axis]) / rayDirection
            val second = (maximum - origin[axis]) / rayDirection
            entry = kotlin.math.max(entry, kotlin.math.min(first, second))
            exit = kotlin.math.min(exit, kotlin.math.max(first, second))
            if (exit < entry) return null
        }
        return if (exit >= 0f) entry else null
    }

    private fun updatePlayerPhysics() {
        val now = System.nanoTime()
        if (lastFrameNanos == 0L) { lastFrameNanos = now; return }
        val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameNanos = now
        val player = world.objects.firstOrNull { it.id == playerId } ?: return
        verticalVelocity = (verticalVelocity - 9.8f * dt).coerceAtLeast(-18f)
        var nextY = player.position.y + verticalVelocity * dt
        if (nextY < 0.4f) { nextY = 0.4f; verticalVelocity = 0f }
        world.move(playerId, Vec3(0f, nextY - player.position.y, 0f))
    }

    @Synchronized fun addCube(): String {
        val obj = world.add(WorldObject(name = "Cube ${world.objects.size + 1}"))
        selectedId = obj.id
        return obj.id
    }

    @Synchronized fun addTerrainTile(): String {
        val count = world.objects.count { it.name == "Terrain" }
        val x = ((count % 5) - 2) * 1.8f
        val z = ((count / 5) - 2) * 1.8f
        val obj = world.add(WorldObject(name = "Terrain", position = Vec3(x, -0.02f, z),
            scale = Vec3(0.85f, 0.12f, 0.85f), color = 0xFF4C9B62.toInt()))
        selectedId = obj.id
        return obj.id
    }

    @Synchronized fun addWallBlock(): String {
        val count = world.objects.count { it.name == "Wall" }
        val obj = world.add(WorldObject(name = "Wall", position = Vec3((count % 6 - 3) * 1.1f, 0.8f, -2.5f),
            scale = Vec3(0.5f, 0.8f, 0.5f), color = 0xFFB97855.toInt()))
        selectedId = obj.id
        return obj.id
    }

    @Synchronized fun moveSelected(dx: Float, dy: Float, dz: Float): Boolean {
        val id = selectedId ?: return false
        return world.move(id, Vec3(dx, dy, dz))
    }

    @Synchronized fun resizeSelected(factor: Float): Boolean {
        val id = selectedId ?: return false
        return world.resize(id, factor)
    }

    @Synchronized fun removeSelected(): Boolean {
        val id = selectedId ?: return false
        val removed = world.remove(id)
        selectedId = world.objects.lastOrNull()?.id
        return removed
    }

    @Synchronized fun exportScene(): String = world.toJson()

    @Synchronized fun importScene(json: String) {
        world.loadJson(json)
        selectedId = world.objects.lastOrNull()?.id
    }

    fun rotate(dx: Float, dy: Float) {
        angleY += dx * 0.45f
        angleX = (angleX - dy * 0.35f).coerceIn(8f, 80f)
    }

    fun zoom(deltaPixels: Float) {
        cameraDistance = (cameraDistance + deltaPixels * 0.025f).coerceIn(5f, 26f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.035f, 0.055f, 0.11f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        vertices = ByteBuffer.allocateDirect(cube.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply { put(cube); position(0) }
        val vertexShader = """
            uniform mat4 uMvp;
            attribute vec4 aPosition;
            void main() { gl_Position = uMvp * aPosition; }
        """.trimIndent()
        val fragmentShader = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """.trimIndent()
        program = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, compile(GLES20.GL_VERTEX_SHADER, vertexShader))
            GLES20.glAttachShader(it, compile(GLES20.GL_FRAGMENT_SHADER, fragmentShader))
            GLES20.glLinkProgram(it)
        }
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        check(linkStatus[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(program) }
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMvp")
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, width, height)
        val ratio = (width.toFloat() / height.coerceAtLeast(1)).coerceAtLeast(0.25f)
        Matrix.perspectiveM(projection, 0, 55f, ratio, 0.1f, 100f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)
        updatePlayerPhysics()
        val player = world.objects.firstOrNull { it.id == playerId }
        val targetX = player?.position?.x ?: 0f
        val targetY = player?.position?.y ?: 0f
        val targetZ = player?.position?.z ?: 0f
        val yaw = Math.toRadians(angleY.toDouble())
        val pitch = Math.toRadians(angleX.toDouble())
        val horizontal = cameraDistance * kotlin.math.cos(pitch).toFloat()
        val eyeX = targetX + horizontal * kotlin.math.sin(yaw).toFloat()
        val eyeY = targetY + cameraDistance * kotlin.math.sin(pitch).toFloat()
        val eyeZ = targetZ + horizontal * kotlin.math.cos(yaw).toFloat()
        Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ,
            targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, vertices)
        (world.objects + remoteWorld.objects).forEach { obj ->
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, obj.position.x, obj.position.y, obj.position.z)
            Matrix.scaleM(model, 0, obj.scale.x, obj.scale.y, obj.scale.z)
            Matrix.multiplyMM(mvp, 0, view, 0, model, 0)
            Matrix.multiplyMM(mvp, 0, projection, 0, mvp, 0)
            GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)
            val color = if (obj.id == selectedId) 0xFFFFC857.toInt() else obj.color
            GLES20.glUniform4f(colorHandle,
                ((color shr 16) and 0xFF) / 255f,
                ((color shr 8) and 0xFF) / 255f,
                (color and 0xFF) / 255f, 1f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cube.size / 3)
        }
        GLES20.glDisableVertexAttribArray(positionHandle)
    }
}
