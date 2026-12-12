package ai.gamecloner.engine

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    fun moved(dx: Float, dy: Float, dz: Float) = Vec3(x + dx, y + dy, z + dz)
}

data class WorldObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Cube",
    val position: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val color: Int = 0xFF55A7FF.toInt()
)

/** Thread-safe, rendering-independent scene model with versioned JSON persistence. */
class WorldModel {
    private val mutableObjects = mutableListOf<WorldObject>()
    val objects: List<WorldObject> @Synchronized get() = mutableObjects.toList()
    var revision: Long = 0
        private set

    @Synchronized fun add(obj: WorldObject = WorldObject()): WorldObject {
        require(mutableObjects.none { it.id == obj.id }) { "Duplicate object id" }
        mutableObjects += obj
        revision++
        return obj
    }

    @Synchronized fun move(id: String, delta: Vec3): Boolean {
        val index = mutableObjects.indexOfFirst { it.id == id }
        if (index < 0) return false
        val old = mutableObjects[index]
        mutableObjects[index] = old.copy(position = old.position.moved(delta.x, delta.y, delta.z))
        revision++
        return true
    }

    @Synchronized fun resize(id: String, factor: Float): Boolean {
        require(factor.isFinite() && factor > 0f)
        val index = mutableObjects.indexOfFirst { it.id == id }
        if (index < 0) return false
        val old = mutableObjects[index]
        mutableObjects[index] = old.copy(scale = Vec3(
            max(0.1f, old.scale.x * factor),
            max(0.1f, old.scale.y * factor),
            max(0.1f, old.scale.z * factor)
        ))
        revision++
        return true
    }

    @Synchronized fun remove(id: String): Boolean {
        val changed = mutableObjects.removeAll { it.id == id }
        if (changed) revision++
        return changed
    }

    @Synchronized fun toJson(): String {
        val root = JSONObject().put("format", "game-ai-cloner-scene").put("version", 1)
        val array = JSONArray()
        mutableObjects.forEach { obj ->
            array.put(JSONObject()
                .put("id", obj.id).put("name", obj.name).put("color", obj.color)
                .put("position", vectorJson(obj.position)).put("scale", vectorJson(obj.scale)))
        }
        return root.put("objects", array).toString()
    }

    @Synchronized fun loadJson(source: String) {
        val parsed = fromJson(source)
        mutableObjects.clear()
        mutableObjects.addAll(parsed.objects)
        revision++
    }

    companion object {
        private fun vectorJson(v: Vec3) =
            JSONObject().put("x", v.x).put("y", v.y).put("z", v.z)

        fun fromJson(source: String): WorldModel {
            val root = JSONObject(source)
            require(root.optString("format") == "game-ai-cloner-scene") { "Unsupported scene format" }
            require(root.optInt("version") == 1) { "Unsupported scene version" }
            val array = root.getJSONArray("objects")
            require(array.length() <= 5000) { "Scene contains too many objects" }
            val result = WorldModel()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                fun vector(key: String, fallback: Vec3): Vec3 {
                    val v = item.optJSONObject(key) ?: return fallback
                    return Vec3(
                        v.optDouble("x", fallback.x.toDouble()).toFloat(),
                        v.optDouble("y", fallback.y.toDouble()).toFloat(),
                        v.optDouble("z", fallback.z.toDouble()).toFloat()
                    )
                }
                result.add(WorldObject(
                    id = item.getString("id"),
                    name = item.optString("name", "Object").take(80),
                    position = vector("position", Vec3()),
                    scale = vector("scale", Vec3(1f, 1f, 1f)),
                    color = item.optInt("color", 0xFF55A7FF.toInt())
                ))
            }
            return result
        }
    }
}
