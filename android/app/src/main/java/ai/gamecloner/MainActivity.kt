package ai.gamecloner

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var gameView: GameSurface
    private var previousX = 0f
    private var previousY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GameSurface(this)
        val root = FrameLayout(this)
        root.addView(gameView, FrameLayout.LayoutParams(-1, -1))

        val title = TextView(this).apply {
            text = "GAME AI CLONER  •  3D ENGINE DEMO"
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(18, 12, 18, 12)
            setBackgroundColor(0x990B1020.toInt())
        }
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        val hint = TextView(this).apply {
            text = "Döndürmek için ekranda sürükle"
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(16, 10, 16, 10)
            setBackgroundColor(0x880B1020.toInt())
        }
        root.addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    previousX = event.x
                    previousY = event.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - previousX
                    val dy = event.y - previousY
                    gameView.rotate(dx * 0.45f, dy * 0.45f)
                    previousX = event.x
                    previousY = event.y
                    true
                }
                else -> true
            }
        }
        setContentView(root)
    }

    override fun onPause() {
        super.onPause()
        gameView.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::gameView.isInitialized) gameView.onResume()
    }
}
