package com.bandlyrics.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private lateinit var library: Library
    private val navigation = listOf(R.id.nav_player, R.id.nav_library, R.id.nav_watch)
    private var syncOnResume = true
    private var awaitingPermission = false
    private var tab = 0
    private var editing: Track? = null
    private var input: EditText? = null
    private fun button(id: Int) = findViewById<Button>(id)
    private fun label(id: Int) = findViewById<TextView>(id)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        awaitingPermission = state?.getBoolean("awaitingPermission") ?: false
        syncOnResume = state?.getBoolean("syncOnResume", true) ?: true
        setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= 30) {
            val root = findViewById<android.view.View>(android.R.id.content)
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                insets
            }
        }
        library = Library(this)
        button(R.id.access).setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        button(R.id.start).setOnClickListener {
            if (Bridge.active != null) stopService(Intent(this, Bridge::class.java)) else startBridge()
        }
        button(R.id.minus).setOnClickListener { Bridge.active?.adjust(-500) }
        button(R.id.plus).setOnClickListener { Bridge.active?.adjust(500) }
        button(R.id.reset).setOnClickListener { Bridge.active?.adjust(null) }
        button(R.id.edit).setOnClickListener { Bridge.active?.track?.let { editor(it) } ?: newTrack() }
        button(R.id.add).setOnClickListener { Bridge.active?.track?.let { editor(it) } ?: newTrack() }
        navigation.forEachIndexed { index, id -> button(id).setOnClickListener { showTab(index) } }
        showTab(state?.getInt("tab") ?: 0)
        if (state?.containsKey("draftTitle") == true)
            editor(Track(state.getString("draftTitle").orEmpty(), state.getString("artist").orEmpty(),
                state.getLong("duration"), state.getString("album").orEmpty()), state.getString("draft"))
    }
    private fun showTab(index: Int) {
        tab = index
        val pages = listOf(R.id.player_page, R.id.library_page, R.id.band_page)
        pages.forEachIndexed { i, id ->
            findViewById<android.view.View>(id).visibility = if (i == tab) android.view.View.VISIBLE else android.view.View.GONE
            button(navigation[i]).isSelected = i == tab
        }
        label(R.id.heading).text = listOf("Суфлёр", "Тексты", "Браслет")[tab]
        findViewById<ScrollView>(R.id.scroll).scrollTo(0, 0)
        if (tab == 1) showLibrary()
    }

    private fun showLibrary() {
        val entries = findViewById<LinearLayout>(R.id.entries)
        entries.removeAllViews()
        val tracks = library.tracks()
        if (tracks.isEmpty()) entries.addView(TextView(this).apply {
            text = "Сохранённых текстов пока нет"
            textSize = 17f
        })
        for (track in tracks) {
            entries.addView(Button(this).apply {
                text = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString("\n")
                isAllCaps = false
                gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                textSize = 17f
                setBackgroundResource(R.drawable.quiet)
                val space = (16 * resources.displayMetrics.density).toInt()
                setPadding(space, space, space, space)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = space / 2 }
                setOnClickListener { editor(track) }
            })
        }
    }
    private fun startBridge() {
        val missing = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31 && !granted(Manifest.permission.BLUETOOTH_CONNECT)) missing.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isEmpty()) launch()
        else if (!awaitingPermission) {
            awaitingPermission = true
            requestPermissions(missing.toTypedArray(), 11)
        }
    }
    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    private fun launch() = startForegroundService(Intent(this, Bridge::class.java))
    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == 11) {
            awaitingPermission = false
            syncOnResume = false
            if (Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)) launch()
            else toast("Для связи разрешите доступ к ближайшим устройствам")
        }
    }
    override fun onResume() {
        super.onResume()
        Bridge.observe = ::refresh
        refresh()
        if (syncOnResume && !awaitingPermission) {
            syncOnResume = false
            val bridge = Bridge.active
            if (bridge == null) startBridge() else bridge.syncNow()
        }
    }

    override fun onRestart() {
        super.onRestart()
        syncOnResume = true
    }
    override fun onPause() { Bridge.observe = null; super.onPause() }

    private fun refresh() {
        val service = Bridge.active
        val access = getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(ComponentName(this, MediaAccess::class.java))
        label(R.id.status).text = service?.connection ?: "Синхронизация выключена"
        label(R.id.permission).text = "Доступ к уведомлениям · " + if (access) "разрешён" else "требуется"
        button(R.id.start).text = if (service == null) "Начать синхронизацию" else "Остановить синхронизацию"
        val f = service?.frame
        label(R.id.title).text = service?.track?.title ?: "Ожидание трека"
        label(R.id.artist).text = service?.track?.artist.orEmpty()
        label(R.id.before).text = f?.optString("p").orEmpty()
        label(R.id.after).text = f?.optString("n").orEmpty()
        val activeLine = when (f?.optString("mode")) {
            "offline" -> "LRCLIB недоступен"
            "none" -> "Текст не найден"
            "instrumental" -> "Без слов"
            "loading" -> "Загружаем текст…"
            "idle" -> "Включите музыку в плеере"
            else -> if (service == null) "Включите синхронизацию в разделе «Браслет»" else f?.optString("c").orEmpty().ifEmpty { "…" }
        }
        val preview = label(R.id.line)
        if (preview.text.toString() != activeLine) {
            preview.animate().cancel()
            preview.text = activeLine
            val animateLine = tab == 0 && !f?.optString("c").isNullOrEmpty() &&
                preview.isShown && android.animation.ValueAnimator.areAnimatorsEnabled()
            preview.alpha = if (animateLine) 0.72f else 1f
            preview.translationY = if (animateLine) 4f * resources.displayMetrics.density else 0f
            if (animateLine) preview.animate().alpha(1f).translationY(0f)
                .setDuration(180).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        label(R.id.timing).text = "Сдвиг · " + (f?.optInt("off") ?: 0) + " мс"
        listOf(R.id.minus, R.id.plus, R.id.reset).forEach { button(it).isEnabled = service?.track != null }
    }

    private fun newTrack() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun field(hintText: String) = EditText(this).apply { hint = hintText; box.addView(this) }
        val title = field("Название трека")
        val artist = field("Исполнитель")
        val duration = field("Длительность, мс").apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val dialog = AlertDialog.Builder(this).setTitle("Добавить трек").setView(box)
            .setPositiveButton("Далее", null).setNegativeButton("Отмена", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (title.text.isBlank()) title.error = "Введите название"
            else {
                dialog.dismiss()
                editor(Track(title.text.toString().trim(),artist.text.toString().trim(),duration.text.toString().toLongOrNull() ?: 0))
            }
        }
    }
    private fun editor(item: Track, draft: String? = null) {
        editing = item
        val words = EditText(this).apply {
            minLines = 5
            maxLines = 12
            hint = "[00:01.00] Первая строка"
            setText(draft ?: library.read(item)?.optString("text").orEmpty())
        }
        input = words
        val dialog = AlertDialog.Builder(this).setTitle(item.title).setView(words)
            .setPositiveButton("Сохранить", null).setNeutralButton("Файл .lrc", null)
            .setNegativeButton("Отмена", null).show()
        dialog.setOnDismissListener { editing = null; input = null }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 12)
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val source = words.text.toString()
            if (Lyrics.parse(source).lines.isEmpty()) { words.error = "Добавьте хотя бы одну строку"; return@setOnClickListener }
            runCatching { library.save(item,source) }.onSuccess {
                if (Bridge.active?.track?.key == item.key) Bridge.active?.reload()
                if (tab == 1) showLibrary()
                dialog.dismiss()
            }.onFailure { toast("Ошибка сохранения") }
        }
    }
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code,result,data)
        if (code != 12 || result != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            contentResolver.openInputStream(uri)!!.bufferedReader(Charsets.UTF_8).use { reader ->
                val out = StringBuilder()
                val buf = CharArray(4096)
                while (true) {
                    val count = reader.read(buf)
                    if (count < 0) break
                    require(out.length + count <= 262144) { "Файл слишком большой" }
                    out.append(buf, 0, count)
                }
                input?.setText(out.toString())
            }
        }.onFailure { toast(it.localizedMessage ?: "Ошибка чтения файла") }
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean("awaitingPermission", awaitingPermission)
        out.putBoolean("syncOnResume", syncOnResume)
        out.putInt("tab", tab)
        editing?.let {
            out.putString("draftTitle",it.title); out.putString("artist",it.artist)
            out.putLong("duration",it.duration); out.putString("album",it.album)
            out.putString("draft",input?.text?.toString()?.take(262144))
        }
    }
    private fun toast(text: String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
}
