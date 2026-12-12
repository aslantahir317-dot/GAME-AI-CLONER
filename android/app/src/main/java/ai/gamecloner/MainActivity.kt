package ai.gamecloner

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.InputType
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var gameView: GameSurface
    private val prefs by lazy { getSharedPreferences("game_worlds", MODE_PRIVATE) }
    private val accountPrefs by lazy { getSharedPreferences("game_account", MODE_PRIVATE) }
    private val networkExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var multiplayerClient: MultiplayerRoomClient? = null
    private val multiplayerHandler = Handler(Looper.getMainLooper())
    private val multiplayerSync = object : Runnable {
        override fun run() {
            if (multiplayerClient == null) return
            syncPlayerState()
            multiplayerHandler.postDelayed(this, 100L)
        }
    }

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
        action("Hesap") { showAccountDialog() }
        action("Roblox • Bağlantı kurulumu") { showRobloxSetupDialog() }
        action("GamePass • ÜCRETSİZ") { showGamePassDialog() }
        action("Arkadaşlar") { showFriendsDialog() }
        action("Oyunu yayınla") { showPublishGameDialog() }
        action("Yayınlanan oyunlar") { showPublishedGames() }
        action("Çok oyunculu oda") { showMultiplayerRoomDialog() }
        action("Oyuncu ◀") { gameView.movePlayer(-0.35f, 0f); syncPlayerState() }
        action("Oyuncu ▶") { gameView.movePlayer(0.35f, 0f); syncPlayerState() }
        action("Oyuncu ▲") { gameView.movePlayer(0f, -0.35f); syncPlayerState() }
        action("Oyuncu ▼") { gameView.movePlayer(0f, 0.35f); syncPlayerState() }
        action("Zıpla") { gameView.jumpPlayer(); syncPlayerState() }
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



    private fun showRobloxSetupDialog() {
        AlertDialog.Builder(this)
            .setTitle("Roblox hesabı • Güvenli bağlantı")
            .setMessage(
                "Roblox hesabına güvenli bağlanma özelliğinin kurulumu gerekiyor. " +
                "Bu sürüm henüz hesabına bağlanmıyor ve Roblox'ta değişiklik yapmıyor.\n\n" +
                "Kurulum, Roblox'un resmî OAuth 2.0 izniyle yapılacak. Şifreni, çerezini veya doğrulama kodunu uygulamaya vermeyeceksin. " +
                "OAuth uygulamasının kaydı ve geliştirici doğrulaması Roblox tarafından istenebilir; bunu bir ebeveynin/yasal vasinle birlikte yap.\n\n" +
                "Bağlantı hazır olduğunda AI yalnızca senin izin verdiğin deneyimin adını/açıklamasını değiştirebilecek. " +
                "Her değişiklikten önce senden onay alınacak."
            )
            .setPositiveButton("Resmî kurulum rehberi") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "https://create.roblox.com/docs/cloud/auth/oauth2-registration"
                )))
            }
            .setNeutralButton("Creator Dashboard") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "https://create.roblox.com/dashboard/creations"
                )))
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun showGamePassDialog() {
        val session = accountSession() ?: return
        val dialog = AlertDialog.Builder(this)
            .setTitle("GAMEPASS • ÜCRETSİZ")
            .setMessage("GamePass tüm oyuncular için ücretsizdir.\n\n• Gelişmiş AI araçları\n• Daha fazla dünya kaydı\n• Özel profil rozeti\n\nHiçbir ödeme veya abonelik gerekmez.")
            .setPositiveButton("Ücretsiz etkinleştir", null)
            .setNegativeButton("Kapat", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                networkExecutor.execute {
                    val result = runCatching { AccountApi(session.first).get("/gamepass/status", session.second) }
                    runOnUiThread {
                        result.onSuccess { status ->
                            val active = status.optBoolean("active", false)
                            val detail = if (active) {
                                "GamePass hesabında ücretsiz olarak aktif!\n\nHiçbir ücret, abonelik veya kart bilgisi gerekmez."
                            } else {
                                "GamePass şu anda etkinleştirilemedi. İnternet bağlantını kontrol edip tekrar dene."
                            }
                            AlertDialog.Builder(this).setTitle("GamePass durumu")
                                .setMessage(detail).setPositiveButton("Tamam", null).show()
                        }.onFailure { toast("GamePass bilgisi alınamadı: ${it.message}") }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showMultiplayerRoomDialog() {
        val session = accountSession() ?: return
        val roomField = EditText(this).apply {
            hint = "Oda adı (3-32 karakter)"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Çok oyunculu oda")
            .setMessage("Arkadaşınla aynı oda adını kullanın.")
            .setView(roomField)
            .setNegativeButton("İptal", null)
            .setPositiveButton("Bağlan", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val room = roomField.text.toString().trim().lowercase()
                        if (!room.matches(Regex("[a-z0-9-]{3,32}"))) {
                            toast("Oda adı 3-32 karakter; harf, rakam ve - kullan")
                            return@setOnClickListener
                        }
                        val wsUrl = session.first.replaceFirst("https://", "wss://")
                            .replaceFirst("http://", "ws://") + "/ws/rooms/$room"
                        multiplayerClient?.close()
                        val client = MultiplayerRoomClient(
                            wsUrl,
                            session.second,
                            onEvent = { message -> runOnUiThread { toast(message) } },
                            onDisconnected = { message -> runOnUiThread { toast(message) } },
                            onPlayerState = { name, x, y, z -> gameView.updateRemotePlayer(name, x, y, z) }
                        )
                        multiplayerClient = client
                        client.connect()
                        multiplayerHandler.removeCallbacks(multiplayerSync)
                        multiplayerHandler.post(multiplayerSync)
                        dialog.dismiss()
                        showRoomChatDialog(client, room)
                    }
                }
                dialog.show()
            }
    }

    private fun showRoomChatDialog(client: MultiplayerRoomClient, room: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 8, 20, 4)
        }
        val status = TextView(this).apply {
            text = "Oda: $room\nBağlantı kuruluyor..."
            setPadding(0, 0, 0, 12)
        }
        val message = EditText(this).apply {
            hint = "Mesajını yaz (en fazla 300 karakter)"
            setSingleLine(true)
        }
        panel.addView(status)
        panel.addView(message)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Çok oyunculu sohbet")
            .setView(panel)
            .setPositiveButton("Gönder", null)
            .setNeutralButton("Bağlantıyı kes", null)
            .setNegativeButton("Kapat", null)
            .create()
        client.setEventListener { event ->
            runOnUiThread {
                status.append("\n$event")
                if (status.lineCount > 12) status.text = "Oda: $room\n$event"
            }
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = message.text.toString().trim()
                if (text.isNotEmpty() && text.length <= 300) {
                    if (client.sendChat(text)) message.setText("")
                    else toast("Oda bağlantısı henüz hazır değil")
                } else toast("Mesaj 1-300 karakter olmalı")
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                multiplayerHandler.removeCallbacks(multiplayerSync)
                client.close()
                multiplayerClient = null
                dialog.dismiss()
                toast("Odadan ayrıldın")
            }
        }
        dialog.setOnDismissListener {
            if (multiplayerClient === client) {
                multiplayerHandler.removeCallbacks(multiplayerSync)
                client.close()
                multiplayerClient = null
            }
        }
        dialog.show()
    }

    private fun syncPlayerState() {
        val client = multiplayerClient ?: return
        val username = accountPrefs.getString("username", "Oyuncu") ?: "Oyuncu"
        gameView.playerState(username) { state ->
            client.sendPlayerState(
                username,
                state.optDouble("x", 0.0).toFloat(),
                state.optDouble("y", 0.4).toFloat(),
                state.optDouble("z", 0.0).toFloat()
            )
        }
    }

    private fun accountSession(): Triple<String, String, String>? {
        val api = accountPrefs.getString("api", null)?.trim()?.trimEnd('/')
        val token = accountPrefs.getString("token", null)
        val username = accountPrefs.getString("username", null) ?: "Oyuncu"
        if (api.isNullOrBlank() || token.isNullOrBlank()) {
            toast("Önce Hesap bölümünden giriş yap")
            return null
        }
        return Triple(api, token, username)
    }

    private fun showPublishGameDialog() {
        val session = accountSession() ?: return
        val titleField = EditText(this).apply { hint = "Oyun adı (3-40 karakter)"; setSingleLine(true) }
        val descriptionField = EditText(this).apply { hint = "Açıklama (isteğe bağlı)"; minLines = 2; maxLines = 3 }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 4)
            addView(titleField)
            addView(descriptionField)
        }
        AlertDialog.Builder(this)
            .setTitle("Dünyanı yayınla")
            .setView(panel)
            .setNegativeButton("İptal", null)
            .setPositiveButton("Yayınla", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val title = titleField.text.toString().trim()
                        val description = descriptionField.text.toString().trim()
                        if (title.length !in 3..40 || description.length > 240) {
                            toast("Oyun adı 3-40, açıklama en fazla 240 karakter olmalı")
                            return@setOnClickListener
                        }
                        val scene = runCatching { org.json.JSONObject(gameView.exportScene()) }
                        if (scene.isFailure) {
                            toast("Dünya verisi hazırlanamadı")
                            return@setOnClickListener
                        }
                        val body = org.json.JSONObject()
                            .put("title", title)
                            .put("description", description)
                            .put("scene", scene.getOrThrow())
                            .toString()
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        networkExecutor.execute {
                            val result = runCatching { AccountApi(session.first).post("/games", body, session.second) }
                            runOnUiThread {
                                if (result.isSuccess) {
                                    val id = result.getOrThrow().optInt("id")
                                    toast("Oyun yayınlandı! Oyun no: $id")
                                    dialog.dismiss()
                                } else {
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                    toast("Yayınlanamadı: ${result.exceptionOrNull()?.message}")
                                }
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun showPublishedGames() {
        val session = accountSession() ?: return
        networkExecutor.execute {
            val result = runCatching { AccountApi(session.first).get("/games", session.second).getJSONArray("games") }
            runOnUiThread {
                result.onSuccess { games ->
                    if (games.length() == 0) {
                        AlertDialog.Builder(this).setTitle("Yayınlanan oyunlar")
                            .setMessage("Henüz yayınlanmış oyun yok. İlk oyunu sen yayınla!")
                            .setPositiveButton("Tamam", null).show()
                    } else {
                        val labels = (0 until games.length()).map { index ->
                            val game = games.getJSONObject(index)
                            "${game.optString("title")}  •  @${game.optString("owner")}"
                        }
                        AlertDialog.Builder(this).setTitle("Yayınlanan oyunlar")
                            .setItems(labels.toTypedArray()) { _, index ->
                                val id = games.getJSONObject(index).optInt("id")
                                openPublishedGame(session.first, session.second, id)
                            }
                            .setNegativeButton("Kapat", null).show()
                    }
                }.onFailure { toast("Oyunlar alınamadı: ${it.message}") }
            }
        }
    }

    private fun openPublishedGame(api: String, token: String, gameId: Int) {
        networkExecutor.execute {
            val result = runCatching { AccountApi(api).get("/games/$gameId", token) }
            runOnUiThread {
                result.onSuccess { game ->
                    val scene = game.optJSONObject("scene")
                    if (scene == null) {
                        toast("Bu oyunun dünya verisi bozuk")
                    } else {
                        val confirm = AlertDialog.Builder(this)
                            .setTitle(game.optString("title", "Oyun"))
                            .setMessage("Yayınlayan: @${game.optString("owner")}\n\n${game.optString("description")}")
                            .setNegativeButton("İptal", null)
                            .setPositiveButton("Dünyayı aç", null)
                            .create()
                        confirm.setOnShowListener {
                            confirm.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                                runCatching { gameView.importScene(scene.toString()) }
                                    .onSuccess { toast("Oyun dünyası açıldı"); confirm.dismiss() }
                                    .onFailure { toast("Dünya açılamadı: ${it.message}") }
                            }
                        }
                        confirm.show()
                    }
                }.onFailure { toast("Oyun açılamadı: ${it.message}") }
            }
        }
    }

    private fun showAccountDialog() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 12, 28, 4) }
        val server = EditText(this).apply {
            hint = "HTTPS API adresi (https://...)"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(accountPrefs.getString("api", ""))
        }
        val username = EditText(this).apply { hint = "Kullanıcı adı"; setSingleLine(true) }
        val password = EditText(this).apply {
            hint = "Şifre (en az 10 karakter)"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        panel.addView(server); panel.addView(username); panel.addView(password)
        val token = accountPrefs.getString("token", null)
        val status = TextView(this).apply {
            text = if (token != null) "Giriş yapıldı: ${accountPrefs.getString("username", "")}" else "Henüz giriş yapılmadı"
            setPadding(0, 12, 0, 0)
        }
        panel.addView(status)
        val dialog = AlertDialog.Builder(this).setTitle("GAME AI CLONER • Hesap")
            .setView(panel).setNegativeButton("Kapat", null)
            .setNeutralButton(if (token == null) "Kayıt ol" else "Çıkış yap", null)
            .setPositiveButton(if (token == null) "Giriş yap" else "Bağlantıyı dene", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if (token == null) {
                    submitAccount(server.text.toString(), username.text.toString(), password.text.toString(), true, dialog)
                } else {
                    val api = server.text.toString().trim().trimEnd('/')
                    networkExecutor.execute {
                        val result = runCatching { AccountApi(api).post("/accounts/logout", "{}", token) }
                        runOnUiThread {
                            if (result.isSuccess) {
                                accountPrefs.edit().remove("token").remove("username").apply()
                                toast("Çıkış yapıldı"); dialog.dismiss()
                            } else toast("Çıkış yapılamadı: ${result.exceptionOrNull()?.message}")
                        }
                    }
                }
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (token == null) {
                    submitAccount(server.text.toString(), username.text.toString(), password.text.toString(), false, dialog)
                } else {
                    val api = server.text.toString().trim().trimEnd('/')
                    accountPrefs.edit().putString("api", api).apply()
                    networkExecutor.execute {
                        val result = runCatching { AccountApi(api).get("/me", token) }
                        runOnUiThread {
                            if (result.isSuccess) toast("Hesap bağlantısı başarılı")
                            else toast("Bağlantı hatası: ${result.exceptionOrNull()?.message}")
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun submitAccount(apiText: String, userText: String, passText: String, register: Boolean, dialog: AlertDialog) {
        val api = apiText.trim().trimEnd('/')
        val username = userText.trim()
        if (!api.startsWith("https://") || username.length !in 3..20 || passText.length < 10) {
            toast("HTTPS API adresi gir; kullanıcı adı 3-20, şifre en az 10 karakter olmalı"); return
        }
        accountPrefs.edit().putString("api", api).apply()
        networkExecutor.execute {
            val result = runCatching {
                val body = org.json.JSONObject().put("username", username).put("password", passText).toString()
                AccountApi(api).post(if (register) "/accounts/register" else "/accounts/login", body)
            }
            runOnUiThread {
                result.onSuccess { response ->
                    accountPrefs.edit().putString("token", response.getString("access_token"))
                        .putString("username", response.getJSONObject("user").getString("username")).apply()
                    toast(if (register) "Hesap oluşturuldu" else "Giriş başarılı"); dialog.dismiss()
                }.onFailure { toast("İşlem başarısız: ${it.message}") }
            }
        }
    }

    private fun showFriendsDialog() {
        val token = accountPrefs.getString("token", null)
        val api = accountPrefs.getString("api", null)
        if (token == null || api.isNullOrBlank()) { toast("Önce Hesap bölümünden giriş yap"); return }
        networkExecutor.execute {
            val result = runCatching { AccountApi(api).get("/friends", token) }
            runOnUiThread {
                result.onSuccess { data ->
                    val names = data.getJSONArray("friends")
                    val lines = (0 until names.length()).map { names.getString(it) }
                    AlertDialog.Builder(this).setTitle("Arkadaşlar")
                        .setMessage(if (lines.isEmpty()) "Henüz arkadaşın yok." else lines.joinToString("\n"))
                        .setPositiveButton("Arkadaş ekle") { _, _ -> promptFriendRequest(api, token) }
                        .setNeutralButton("İstekler") { _, _ -> showIncomingRequests(api, token) }
                        .setNegativeButton("Kapat", null).show()
                }.onFailure { toast("Arkadaşlar yüklenemedi: ${it.message}") }
            }
        }
    }


    private fun showIncomingRequests(api: String, token: String) {
        networkExecutor.execute {
            val result = runCatching { AccountApi(api).get("/friends/requests", token).getJSONArray("requests") }
            runOnUiThread {
                result.onSuccess { requests ->
                    if (requests.length() == 0) {
                        AlertDialog.Builder(this).setTitle("Arkadaş istekleri")
                            .setMessage("Bekleyen istek yok.").setPositiveButton("Tamam", null).show()
                    } else {
                        val names = (0 until requests.length()).map { requests.getJSONObject(it).getString("username") }
                        AlertDialog.Builder(this).setTitle("Arkadaş isteğini kabul et")
                            .setItems(names.toTypedArray()) { _, index ->
                                val name = names[index]
                                networkExecutor.execute {
                                    val accepted = runCatching { AccountApi(api).post("/friends/$name/accept", "{}", token) }
                                    runOnUiThread {
                                        if (accepted.isSuccess) toast("$name arkadaşlara eklendi")
                                        else toast("Kabul edilemedi: ${accepted.exceptionOrNull()?.message}")
                                    }
                                }
                            }.setNegativeButton("Kapat", null).show()
                    }
                }.onFailure { toast("İstekler yüklenemedi: ${it.message}") }
            }
        }
    }

    private fun promptFriendRequest(api: String, token: String) {
        val field = EditText(this).apply { hint = "Oyuncu kullanıcı adı"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Arkadaş isteği").setView(field)
            .setNegativeButton("İptal", null).setPositiveButton("Gönder") { _, _ ->
                val name = field.text.toString().trim()
                if (name.matches(Regex("[A-Za-z0-9_]{3,20}"))) networkExecutor.execute {
                    val result = runCatching { AccountApi(api).post("/friends/$name/request", "{}", token) }
                    runOnUiThread {
                        if (result.isSuccess) toast("Arkadaş isteği gönderildi")
                        else toast("İstek gönderilemedi: ${result.exceptionOrNull()?.message}")
                    }
                } else toast("Kullanıcı adı geçersiz")
            }.show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onPause() {
        multiplayerHandler.removeCallbacks(multiplayerSync)
        super.onPause()
        gameView.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::gameView.isInitialized) gameView.onResume()
        if (multiplayerClient != null) multiplayerHandler.post(multiplayerSync)
    }

    override fun onDestroy() {
        multiplayerHandler.removeCallbacks(multiplayerSync)
        multiplayerClient?.close()
        multiplayerClient = null
        networkExecutor.shutdown()
        super.onDestroy()
    }
}
