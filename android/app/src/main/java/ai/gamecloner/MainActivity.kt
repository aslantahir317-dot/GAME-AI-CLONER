package ai.gamecloner

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var gameView: GameSurface
    private val prefs by lazy { getSharedPreferences("game_worlds", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GameSurface(this)
        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF080F20.toInt())
        root.addView(gameView, FrameLayout.LayoutParams(-1, -1))

        val header = TextView(this).apply {
            text = "GAME AI CLONER  •  WORLD EDITOR"
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(18, 13, 18, 13)
            setBackgroundColor(0xDD111D35.toInt())
        }
        root.addView(header, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 8, 8, 8)
            setBackgroundColor(0xE6111D35.toInt())
        }
        fun action(label: String, onClick: () -> Unit) {
            controls.addView(Button(this).apply {
                text = label
                textSize = 12f
                isAllCaps = false
                setOnClickListener { onClick() }
            }, LinearLayout.LayoutParams(-2, 48).apply { setMargins(3, 0, 3, 0) })
        }
        action("Oyuncu ◀") { gameView.movePlayer(-0.35f, 0f) }
        action("Oyuncu ▶") { gameView.movePlayer(0.35f, 0f) }
        action("Oyuncu ▲") { gameView.movePlayer(0f, -0.35f) }
        action("Oyuncu ▼") { gameView.movePlayer(0f, 0.35f) }
        action("Zıpla") { gameView.jumpPlayer() }
        action("Seç") { gameView.selectNext() }
        action("+ Küp") { gameView.addCube() }
        action("+ Arazi") { gameView.addTerrainTile() }
        action("+ Duvar") { gameView.addWallBlock() }
        action("←") { gameView.moveSelected(-0.35f, 0f, 0f) }
        action("→") { gameView.moveSelected(0.35f, 0f, 0f) }
        action("↑") { gameView.moveSelected(0f, 0.35f, 0f) }
        action("↓") { gameView.moveSelected(0f, -0.35f, 0f) }
        action("Büyüt") { gameView.resizeSelected(1.2f) }
        action("Küçült") { gameView.resizeSelected(0.8f) }
        action("Sil") { gameView.removeSelected() }
        action("Dışa aktar") {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, "GAME AI CLONER world")
                putExtra(Intent.EXTRA_TEXT, gameView.exportScene())
            }
            startActivity(Intent.createChooser(send, "Dünyayı paylaş"))
        }
        action("Kaydet") {
            val scene = gameView.exportScene()
            prefs.edit().putString("autosave", scene).apply()
            toast("Dünya telefona kaydedildi")
        }
        action("Yükle") {
            val scene = prefs.getString("autosave", null)
            if (scene == null) toast("Henüz kayıtlı dünya yok")
            else try {
                gameView.importScene(scene)
                toast("Dünya yüklendi")
            } catch (e: Exception) {
                toast("Kayıt açılamadı: " + (e.message ?: "geçersiz veri"))
            }
        }

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            addView(controls)
        }
        root.addView(scroll, FrameLayout.LayoutParams(-1, 64, Gravity.BOTTOM))

        val hint = TextView(this).apply {
            text = "Ekrana dokun: sıradaki nesneyi seç • Sürükle: dünyayı döndür • Butonlarla hareket et ve düzenle"
            textSize = 11f
            setTextColor(0xFFE6EDFF.toInt())
            setPadding(10, 7, 10, 7)
            setBackgroundColor(0xAA111D35.toInt())
        }
        root.addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = 68
        })
        setContentView(root)
        prefs.getString("autosave", null)?.let { gameView.importScene(it) }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onPause() {
        super.onPause()
        gameView.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::gameView.isInitialized) gameView.onResume()
    }
}
