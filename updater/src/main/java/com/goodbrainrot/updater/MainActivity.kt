package com.goodbrainrot.updater

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.Formatter
import android.text.style.BulletSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.goodbrainrot.updater.core.Web

/** L'unique écran : état de la mise à jour, un gros bouton, et un panneau de réglages. */
class MainActivity : Activity() {
    private var pcChosen = false
    /** Installation demandée, en attente de l'autorisation « applis inconnues ». */
    private var waitingFor: Offer? = null
    private var seenUpdate = 0L

    private fun <T : View> v(id: Int): T = findViewById(id)
    private fun View.shown(yes: Boolean) { visibility = if (yes) View.VISIBLE else View.GONE }
    private fun size(bytes: Long) = Formatter.formatShortFileSize(this, bytes)

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        setContentView(R.layout.main)
        v<View>(R.id.root).setOnApplyWindowInsetsListener { _, insets -> applyInsets(insets); insets }
        v<View>(R.id.open_settings).setOnClickListener { openSettings() }
        v<View>(R.id.close_settings).setOnClickListener { closeSettings() }
        v<View>(R.id.choice_github).setOnClickListener { choose(false) }
        v<View>(R.id.choice_pc).setOnClickListener { choose(true) }
        v<View>(R.id.save_settings).setOnClickListener { saveSettings() }
        v<EditText>(R.id.address).setOnEditorActionListener { _, _, _ -> saveSettings(); true }
        v<View>(R.id.self_action).setOnClickListener { Engine.selfOffer?.let(::begin) }
        v<View>(R.id.open_app).setOnClickListener {
            packageManager.getLaunchIntentForPackage(APP_PACKAGE)?.let(::startActivity)
        }
        v<TextView>(R.id.subtitle).text = getString(R.string.subtitle, BuildConfig.VERSION_NAME)
        if (saved?.getBoolean(SETTINGS) == true) openSettings()
    }

    /** Chaque ouverture vérifie, même quand Android avait gardé l'écran en mémoire. */
    override fun onStart() {
        super.onStart()
        if (Engine.away && waitingFor == null) { Engine.opened(this); remember() }
        Engine.away = false
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) Engine.away = true
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean(SETTINGS, settingsOpen)
    }

    override fun onResume() {
        super.onResume()
        UpdateService.clearResult(this)
        Engine.listener = ::render
        Engine.onConfirmation = { try { startActivity(it) } catch (_: Exception) {} }
        val offer = waitingFor
        when {
            offer != null && packageManager.canRequestPackageInstalls() -> { waitingFor = null; Engine.start(this, offer) }
            // l'appli a été installée ou désinstallée ailleurs pendant ce temps
            !Engine.busy && seenUpdate != lastUpdate() -> Engine.check(this)
        }
        remember()
        render()
    }

    override fun onPause() {
        super.onPause()
        Engine.listener = null
        Engine.onConfirmation = null
    }

    private fun lastUpdate() = installed(this, APP_PACKAGE)?.updated ?: 0L
    private fun remember() { seenUpdate = lastUpdate() }

    /** Marges système, et colonne centrée de 560 dp au plus sur les grands écrans. */
    private fun applyInsets(insets: WindowInsets) {
        val dp = resources.displayMetrics.density
        val left: Int; val top: Int; val right: Int; val bottom: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            left = i.left; top = i.top; right = i.right; bottom = i.bottom
        } else {
            @Suppress("DEPRECATION")
            insets.systemWindowInsets.let { left = it.left; top = it.top; right = it.right; bottom = it.bottom }
        }
        val width = resources.displayMetrics.widthPixels
        val side = maxOf((18 * dp).toInt(), ((width - left - right - 560 * dp) / 2).toInt())
        for (id in listOf(R.id.home, R.id.settings)) {
            v<View>(id).setPadding(left + side, top + (14 * dp).toInt(), right + side, bottom + (20 * dp).toInt())
        }
        placeAction()
    }

    /** Téléphone couché : le gros bouton passe juste sous les versions, sinon il faudrait faire défiler pour le trouver. */
    private fun placeAction() {
        val card = v<ViewGroup>(R.id.card)
        val button = v<View>(R.id.action)
        val low = resources.configuration.screenHeightDp < 480
        if (low == card.indexOfChild(button) < card.indexOfChild(v(R.id.sizes))) return
        card.removeView(button)
        card.addView(button, if (low) card.indexOfChild(v(R.id.sizes)) else card.indexOfChild(v(R.id.progress)) + 1)
    }

    // --- écran principal ---

    /** Le gros bouton. */
    private class Action(val label: Int, val look: Int, val run: () -> Unit)

    private fun render() {
        val s = Engine.state
        Engine.seen = s
        val offer = when (s) { is State.Ready -> s.offer; is State.Working -> s.offer; is State.Failed -> s.offer; else -> null }
        val asking = waitingFor != null && s is State.Ready

        var text: String? = null
        var alert = false
        val title = when (s) {
            State.Checking -> R.string.title_checking
            State.NeedAddress -> { text = getString(R.string.address_needed_body); R.string.address_needed_title }
            State.NothingPublished -> { text = getString(R.string.body_none); R.string.title_none }
            is State.Working -> if (s.phase == Phase.INSTALL) R.string.title_installing else R.string.title_working
            is State.Failed -> { alert = true; text = failure(s); R.string.title_failed }
            is State.Ready -> if (asking) { text = getString(R.string.allow_body); R.string.allow_title } else when (s.offer.status) {
                Status.INSTALL -> R.string.title_install
                Status.UPDATE -> R.string.title_update
                Status.REBUILT -> { text = getString(R.string.body_rebuilt); R.string.title_update }
                Status.CURRENT -> R.string.title_current
                Status.NEWER_INSTALLED -> { text = getString(R.string.body_newer); R.string.title_newer }
                Status.OTHER_SOURCE -> { alert = true; text = getString(R.string.body_other_source); R.string.title_other_source }
                Status.ANDROID_TOO_OLD -> { alert = true; text = getString(R.string.body_android_old); R.string.title_android_old }
            }
        }
        v<TextView>(R.id.title).setTextIfNew(getString(title))
        v<TextView>(R.id.body).apply { shown(text != null); this.text = text }
        v<View>(R.id.card).setBackgroundResource(if (alert) R.drawable.bg_alert else R.drawable.bg_card)

        v<View>(R.id.versions).shown(offer != null && !asking)
        if (offer != null) {
            v<TextView>(R.id.version_here).text = offer.installed?.versionName ?: getString(R.string.not_installed)
            v<TextView>(R.id.version_there).text = offer.release.versionName
            v<View>(R.id.version_arrow).visibility = if (offer.actionable) View.VISIBLE else View.INVISIBLE
        }

        val sizes = s is State.Ready && s.offer.actionable && !asking
        v<View>(R.id.sizes).shown(sizes)
        if (sizes) renderSizes(offer!!)

        v<View>(R.id.progress).shown(s is State.Working)
        if (s is State.Working) {
            renderProgress(s)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val act = action(s, asking)
        v<TextView>(R.id.action).apply {
            shown(act != null)
            if (act != null) {
                setTextIfNew(getString(act.label))
                if (tag != act.look) { tag = act.look; setBackgroundResource(act.look) }     // pas à chaque rendu : l'onde du toucher resterait coupée
                setTextColor(if (act.look == R.drawable.btn_quiet) getColor(R.color.ink) else Color.WHITE)
                setOnClickListener { act.run() }
            }
        }
        v<View>(R.id.open_app).shown(s is State.Ready && !asking && s.offer.installed != null && !s.offer.actionable)

        val self = Engine.selfOffer
        v<View>(R.id.self_card).shown(self != null && s is State.Ready && !asking)
        if (self != null) v<TextView>(R.id.self_text).text = getString(R.string.self_title, self.release.versionName)

        val notes = offer?.takeIf { it.status != Status.OTHER_SOURCE && !asking }?.release?.let { it.notesIn[resources.configuration.locales[0].language] ?: it.notes }.orEmpty()
        v<View>(R.id.notes_card).shown(notes.isNotBlank())
        v<TextView>(R.id.notes).apply { if (tag != notes) { tag = notes; this.text = styled(notes) } }
    }

    private fun TextView.setTextIfNew(t: String) { if (text.toString() != t) text = t }

    private fun action(s: State, asking: Boolean): Action? = when (s) {
        State.Checking -> null
        State.NeedAddress -> Action(R.string.btn_settings, R.drawable.btn_main) { openSettings() }
        State.NothingPublished -> Action(R.string.btn_check, R.drawable.btn_quiet) { Engine.check(this) }
        is State.Failed -> Action(R.string.btn_retry, R.drawable.btn_main) { if (s.offer != null) begin(s.offer) else Engine.check(this) }
        is State.Working ->
            if (s.phase == Phase.INSTALL) Action(R.string.btn_install, R.drawable.btn_main) { Engine.start(this, s.offer) }
            else Action(R.string.btn_pause, R.drawable.btn_quiet) { Engine.pause() }
        is State.Ready -> when {
            asking -> Action(R.string.allow_button, R.drawable.btn_main) { openInstallSetting() }
            s.offer.status == Status.INSTALL -> Action(R.string.btn_install, R.drawable.btn_main) { begin(s.offer) }
            s.offer.actionable -> Action(R.string.btn_update, R.drawable.btn_main) { begin(s.offer) }
            s.offer.status == Status.CURRENT -> Action(R.string.btn_check, R.drawable.btn_quiet) { Engine.check(this) }
            s.offer.status == Status.OTHER_SOURCE -> Action(R.string.btn_settings, R.drawable.btn_quiet) { openSettings() }
            else -> Action(R.string.btn_check, R.drawable.btn_quiet) { Engine.check(this) }
        }
    }

    private fun renderSizes(o: Offer) {
        val full = o.release.apk.size
        val ready = o.bytes == 0L
        val compare = !ready && o.bytes < full * 9 / 10
        v<TextView>(R.id.size_update_label).setText(when {
            ready -> R.string.size_ready
            compare && o.installed != null -> R.string.size_update
            else -> R.string.size_download
        })
        v<TextView>(R.id.size_update).text = size(if (ready) full else o.bytes)
        v<BarView>(R.id.size_update_bar).apply {
            color = GREEN
            fraction = if (ready) 1f else o.bytes.toFloat() / full
        }
        v<View>(R.id.size_full_row).shown(compare)
        v<TextView>(R.id.size_full).text = size(full)
        v<BarView>(R.id.size_full_bar).apply { color = 0xFFD7C9E4.toInt(); fraction = 1f }
    }

    private fun renderProgress(s: State.Working) {
        val f = if (s.total > 0) s.done.toFloat() / s.total else 1f
        val installing = s.phase == Phase.INSTALL
        v<TextView>(R.id.progress_text).text = when {
            installing -> getString(R.string.progress_install)
            s.phase == Phase.REBUILD -> getString(R.string.progress_rebuild)
            s.waiting -> getString(R.string.progress_waiting)
            else -> getString(R.string.progress_download, size(s.done), size(s.total))
        }
        v<TextView>(R.id.progress_percent).apply { shown(!installing); text = getString(R.string.percent, (f * 100).toInt().coerceAtMost(100)) }
        v<BarView>(R.id.progress_bar).apply {
            shown(!installing)
            color = if (s.phase == Phase.DOWNLOAD) PINK else GREEN
            fraction = f
        }
    }

    private fun failure(s: State.Failed): String {
        val why = when (s.why) {
            Failure.NETWORK -> getString(R.string.fail_network)
            Failure.PC_UNREACHABLE -> getString(R.string.fail_pc_unreachable)
            Failure.PC_NO_FILE -> getString(R.string.fail_pc_no_file)
            Failure.SERVER -> getString(R.string.fail_server)
            Failure.CHANGED -> getString(R.string.fail_changed)
            Failure.NO_SPACE -> getString(R.string.fail_space, size((s.offer?.release?.apk?.size ?: 100_000_000L) * 2 + 20_000_000))
            Failure.UPDATER_TOO_OLD -> getString(R.string.fail_updater_old)
            Failure.BAD_APK -> getString(R.string.fail_bad_apk)
            Failure.INSTALL -> getString(R.string.fail_install)
        }
        return if (s.detail == null) why else "$why\n(${s.detail})"
    }

    /** Le peu de Markdown du CHANGELOG : puces et gras. */
    private fun styled(notes: String): CharSequence {
        val dp = resources.displayMetrics.density
        val out = SpannableStringBuilder()
        for (line in notes.lines()) {
            if (line.isBlank()) continue
            if (out.isNotEmpty()) out.append("\n")
            val from = out.length
            line.removePrefix("- ").split("**").forEachIndexed { i, part ->
                val at = out.length
                out.append(part.replace("`", ""))
                if (i % 2 == 1) out.setSpan(StyleSpan(Typeface.BOLD), at, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (line.startsWith("- ")) {
                val bullet = BulletSpan((10 * dp).toInt(), getColor(R.color.pink), (3 * dp).toInt())
                out.setSpan(bullet, from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return out
    }

    // --- installation ---

    private fun begin(offer: Offer) {
        if (packageManager.canRequestPackageInstalls()) {
            waitingFor = null
            Engine.start(this, offer)
            askNotifications()
        } else {
            waitingFor = offer
            // après un échec aussi, on montre l'explication
            Engine.offerAgain(offer)
            render()
        }
    }

    /** Pour suivre le téléchargement écran éteint. Un refus n'empêche rien. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun openInstallSetting() {
        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
    }

    // --- réglages ---

    private val settingsOpen get() = v<View>(R.id.settings).visibility == View.VISIBLE

    private fun openSettings() {
        if (Engine.busy) return
        v<EditText>(R.id.address).setText(Prefs.address(this))
        choose(Prefs.usePc(this))
        v<View>(R.id.settings).shown(true)
        v<View>(R.id.home).shown(false)
    }

    private fun closeSettings() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(v<View>(R.id.root).windowToken, 0)
        v<View>(R.id.settings).shown(false)
        v<View>(R.id.home).shown(true)
    }

    private fun choose(pc: Boolean) {
        pcChosen = pc
        fun mark(row: Int, radio: Int, on: Boolean) {
            v<View>(row).setBackgroundResource(if (on) R.drawable.bg_choice_on else R.drawable.bg_choice_off)
            v<View>(row).isSelected = on
            v<ImageView>(radio).setImageResource(if (on) R.drawable.ic_radio_on else R.drawable.ic_radio_off)
        }
        mark(R.id.choice_github, R.id.radio_github, !pc)
        mark(R.id.choice_pc, R.id.radio_pc, pc)
        v<View>(R.id.address_block).shown(pc)
        v<View>(R.id.address_error).shown(false)
    }

    private fun saveSettings() {
        val typed = v<EditText>(R.id.address).text.toString()
        if (pcChosen && Web.pcBase(typed) == null) { v<View>(R.id.address_error).shown(true); return }
        Prefs.save(this, pcChosen, typed)
        waitingFor = null
        closeSettings()
        Engine.check(this)
        remember()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            settingsOpen -> closeSettings()
            waitingFor != null -> { waitingFor = null; render() }
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    private companion object {
        const val SETTINGS = "settings"
        val PINK = 0xFFE8A0C0.toInt()
        val GREEN = 0xFF7CCB92.toInt()
    }
}
