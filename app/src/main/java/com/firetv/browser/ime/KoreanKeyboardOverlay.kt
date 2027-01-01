package com.firetv.browser.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.firetv.browser.R

enum class KeyboardMode {
    KOREAN,
    ENGLISH,
    SYMBOLS
}

data class KeyboardRequest(
    val title: String,
    val hint: String = "",
    val initialText: String = "",
    val isPassword: Boolean = false,
    val defaultMode: KeyboardMode = KeyboardMode.KOREAN,
    val submitLabel: String = "검색 / 확인 ↵",
    val showApplyButton: Boolean = true,
    val showSystemImeButton: Boolean = false,
    val onApply: (String) -> Unit,
    val onSubmit: (String) -> Unit,
    val onCancel: () -> Unit = {},
    val onSwitchToSystemIme: (() -> Unit)? = null
)

/**
 * TV remote (D-Pad) optimized built-in Korean 2-beolsik / English / Symbols virtual keyboard.
 *
 * Designed specifically for Amazon Fire TV Stick where the built-in system IME lacks Korean input.
 */
class KoreanKeyboardOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val composer = HangulComposer()

    private var mode: KeyboardMode = KeyboardMode.KOREAN
    private var lastAlphaMode: KeyboardMode = KeyboardMode.KOREAN
    private var shiftOn: Boolean = false
    private var activeRequest: KeyboardRequest? = null

    private lateinit var titleText: TextView
    private lateinit var modeBadgeText: TextView
    private lateinit var previewText: TextView

    // 4 character rows (10 keys each)
    private val charRows = Array(4) { mutableListOf<Button>() }
    // Action row buttons
    private lateinit var btnLangToggle: Button
    private lateinit var btnSymbolToggle: Button
    private lateinit var btnSpace: Button
    private lateinit var btnDotComOrClear: Button
    private lateinit var btnClearAll: Button
    private lateinit var btnSystemIme: Button
    private lateinit var btnApply: Button
    private lateinit var btnSubmit: Button
    private lateinit var btnClose: Button
    private val actionButtons = mutableListOf<Button>()

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.parseColor("#F50B1120"))
        setPadding(dp(16), dp(8), dp(16), dp(8))
        isClickable = true
        isFocusable = false
        visibility = View.GONE

        buildUi()
        renderKeys()
    }

    fun isOpen(): Boolean = visibility == View.VISIBLE

    fun open(request: KeyboardRequest) {
        activeRequest = request
        mode = request.defaultMode
        if (mode == KeyboardMode.KOREAN || mode == KeyboardMode.ENGLISH) {
            lastAlphaMode = mode
        }
        shiftOn = false
        composer.setText(request.initialText)

        titleText.text = request.title
        btnSubmit.text = request.submitLabel
        btnApply.visibility = if (request.showApplyButton) View.VISIBLE else View.GONE
        btnSystemIme.visibility =
            if (request.showSystemImeButton && request.onSwitchToSystemIme != null) View.VISIBLE else View.GONE

        renderKeys()
        updatePreview()
        updateActionRowFocusLinks()

        visibility = View.VISIBLE
        // Focus center key ('ㅎ' / 'g') so all keys are within a few D-Pad presses
        focusDefaultKey()
        post {
            focusDefaultKey()
        }
    }

    fun focusDefaultKey(): Boolean {
        val target = charRows[2].getOrNull(4) ?: return false
        return target.requestFocus() || target.requestFocusFromTouch()
    }

    fun close(notifyCancel: Boolean = false) {
        val req = activeRequest
        activeRequest = null
        composer.clear()
        visibility = View.GONE
        if (notifyCancel) {
            req?.onCancel?.invoke()
        }
    }

    /**
     * Handles Fire TV remote shortcuts while the keyboard is open.
     * Returns true if consumed, false to let standard D-Pad focus navigation run.
     */
    fun handleRemoteKeyEvent(event: KeyEvent): Boolean {
        if (!isOpen()) return false
        val keyCode = event.keyCode
        val action = event.action

        when (keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (action == KeyEvent.ACTION_UP) {
                    close(notifyCancel = true)
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_DEL -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    performBackspace()
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    performSpace()
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    toggleKoreanEnglish()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    toggleShift()
                }
                return true
            }
        }
        return false
    }

    private fun buildUi() {
        // Subtle top accent divider
        val topBar = View(context).apply {
            setBackgroundColor(Color.parseColor("#3B82F6"))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(2)).apply {
                bottomMargin = dp(8)
            }
        }
        addView(topBar)

        // Header + live preview row
        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }

        titleText = TextView(context).apply {
            text = "한글 입력"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            }
        }
        headerRow.addView(titleText)

        modeBadgeText = TextView(context).apply {
            text = "한글"
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D4ED8"))
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            }
        }
        headerRow.addView(modeBadgeText)

        previewText = TextView(context).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#F8FAFC"))
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.START
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#475569"))
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LayoutParams(0, dp(38), 1f)
        }
        headerRow.addView(previewText)

        addView(headerRow)

        // 4 rows of 10 uniform keys
        for (r in 0 until 4) {
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(4)
                }
            }
            for (c in 0 until 10) {
                val btn = createKeyButton("", 1f)
                btn.id = View.generateViewId()
                val rowIdx = r
                val colIdx = c
                btn.setOnClickListener { onCharKeyPressed(rowIdx, colIdx) }
                charRows[r].add(btn)
                rowLayout.addView(btn)
            }
            addView(rowLayout)
        }

        // Row 4: Action bar
        val actionRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
                bottomMargin = dp(4)
            }
        }

        btnLangToggle = createKeyButton("한/영", 1.15f).apply {
            id = View.generateViewId()
            setOnClickListener { toggleKoreanEnglish() }
        }
        btnSymbolToggle = createKeyButton("기호", 0.95f).apply {
            id = View.generateViewId()
            setOnClickListener { toggleSymbols() }
        }
        btnSpace = createKeyButton("띄어쓰기", 2.0f).apply {
            id = View.generateViewId()
            setOnClickListener { performSpace() }
        }
        btnDotComOrClear = createKeyButton(".com", 0.95f).apply {
            id = View.generateViewId()
            setOnClickListener {
                composer.inputLiteral(text.toString())
                updatePreview()
            }
        }
        btnClearAll = createKeyButton("전체삭제", 1.1f).apply {
            id = View.generateViewId()
            setOnClickListener {
                composer.clear()
                updatePreview()
            }
        }
        btnSystemIme = createKeyButton("시스템", 0.95f).apply {
            id = View.generateViewId()
            visibility = View.GONE
            setOnClickListener {
                val req = activeRequest
                close(notifyCancel = false)
                req?.onSwitchToSystemIme?.invoke()
            }
        }
        btnApply = createKeyButton("적용", 0.95f).apply {
            id = View.generateViewId()
            setOnClickListener {
                composer.commit()
                val text = composer.getText()
                val req = activeRequest
                close(notifyCancel = false)
                req?.onApply?.invoke(text)
            }
        }
        btnSubmit = createKeyButton("검색 / 확인 ↵", 1.65f, primary = true).apply {
            id = View.generateViewId()
            setOnClickListener {
                composer.commit()
                val text = composer.getText()
                val req = activeRequest
                close(notifyCancel = false)
                req?.onSubmit?.invoke(text)
            }
        }
        btnClose = createKeyButton("닫기", 0.85f).apply {
            id = View.generateViewId()
            setOnClickListener { close(notifyCancel = true) }
        }

        actionButtons.clear()
        actionButtons.addAll(
            listOf(
                btnLangToggle,
                btnSymbolToggle,
                btnSpace,
                btnDotComOrClear,
                btnClearAll,
                btnSystemIme,
                btnApply,
                btnSubmit,
                btnClose
            )
        )
        actionButtons.forEach { actionRow.addView(it) }
        addView(actionRow)

        // Wire D-Pad focus containment & horizontal wrap-around for char rows
        wireCharRowFocusLinks()
        updateActionRowFocusLinks()

        // Remote shortcut hint footer
        val hintFooter = TextView(context).apply {
            text = "리모컨 단축키: [⏪ 되감기] 지우기 · [⏯ 재생] 한/영 전환 · [⏩ 빨리감기] 띄어쓰기 · [≡ 메뉴] 쌍자음/대문자 · [↩ 뒤로] 닫기"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        addView(hintFooter)
    }

    private fun wireCharRowFocusLinks() {
        for (r in 0 until 4) {
            for (c in 0 until 10) {
                val btn = charRows[r][c]
                // Horizontal wrap-around within each row
                btn.nextFocusLeftId = charRows[r][(c + 9) % 10].id
                btn.nextFocusRightId = charRows[r][(c + 1) % 10].id
                // Vertical navigation: lock top row so focus never escapes behind keyboard
                btn.nextFocusUpId = if (r == 0) btn.id else charRows[r - 1][c].id
                if (r < 3) {
                    btn.nextFocusDownId = charRows[r + 1][c].id
                }
            }
        }
    }

    private fun updateActionRowFocusLinks() {
        val visibleActions = actionButtons.filter { it.visibility == View.VISIBLE }
        if (visibleActions.isEmpty()) return

        for (i in visibleActions.indices) {
            val btn = visibleActions[i]
            btn.nextFocusLeftId = visibleActions[(i - 1 + visibleActions.size) % visibleActions.size].id
            btn.nextFocusRightId = visibleActions[(i + 1) % visibleActions.size].id
            // Lock bottom row so focus never escapes behind keyboard
            btn.nextFocusDownId = btn.id
            // Map up to proportional column in Row 3
            val targetCol = ((i.toFloat() / visibleActions.size.toFloat()) * 10f).toInt().coerceIn(0, 9)
            btn.nextFocusUpId = charRows[3][targetCol].id
        }

        // Map Row 3 down to proportional visible action button
        for (c in 0 until 10) {
            val targetIdx = ((c.toFloat() / 10f) * visibleActions.size.toFloat())
                .toInt()
                .coerceIn(0, visibleActions.lastIndex)
            charRows[3][c].nextFocusDownId = visibleActions[targetIdx].id
        }
    }

    private fun createKeyButton(label: String, weight: Float, primary: Boolean = false): Button {
        return Button(context).apply {
            text = label
            setBackgroundResource(if (primary) R.drawable.kb_key_primary_bg else R.drawable.kb_key_bg)
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = if (label.length <= 2) 15f else 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            isFocusable = true
            isClickable = true
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = LayoutParams(0, dp(36), weight).apply {
                marginEnd = dp(4)
            }
        }
    }

    private fun renderKeys() {
        val rows = currentKeyLabels()
        for (r in 0 until 4) {
            for (c in 0 until 10) {
                val btn = charRows[r][c]
                val label = rows[r][c]
                btn.text = label
                btn.textSize = if (label.length <= 2) 15f else 12.5f

                // Highlight Shift button when active
                if (r == 3 && c == 0 && mode != KeyboardMode.SYMBOLS && shiftOn) {
                    btn.setBackgroundResource(R.drawable.kb_key_active_bg)
                } else {
                    btn.setBackgroundResource(R.drawable.kb_key_bg)
                }
            }
        }

        // Update mode badges & action labels
        btnLangToggle.text = when (mode) {
            KeyboardMode.KOREAN -> "한→영"
            KeyboardMode.ENGLISH -> "영→한"
            KeyboardMode.SYMBOLS -> if (lastAlphaMode == KeyboardMode.KOREAN) "한글" else "영문"
        }
        btnSymbolToggle.setBackgroundResource(
            if (mode == KeyboardMode.SYMBOLS) R.drawable.kb_key_active_bg else R.drawable.kb_key_bg
        )
        btnDotComOrClear.text = if (mode == KeyboardMode.KOREAN) ".com" else ".com"

        modeBadgeText.text = when (mode) {
            KeyboardMode.KOREAN -> if (shiftOn) "한글 · 쌍자음" else "한글"
            KeyboardMode.ENGLISH -> if (shiftOn) "ABC 대문자" else "abc 영문"
            KeyboardMode.SYMBOLS -> "특수기호"
        }
    }

    private fun currentKeyLabels(): Array<Array<String>> {
        val row0 = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        return when (mode) {
            KeyboardMode.KOREAN -> if (shiftOn) {
                arrayOf(
                    row0,
                    arrayOf("ㅃ", "ㅉ", "ㄸ", "ㄲ", "ㅆ", "ㅛ", "ㅕ", "ㅑ", "ㅒ", "ㅖ"),
                    arrayOf("ㅁ", "ㄴ", "ㅇ", "ㄹ", "ㅎ", "ㅗ", "ㅓ", "ㅏ", "ㅣ", ","),
                    arrayOf("⇧", "ㅋ", "ㅌ", "ㅊ", "ㅍ", "ㅠ", "ㅜ", "ㅡ", ".", "⌫")
                )
            } else {
                arrayOf(
                    row0,
                    arrayOf("ㅂ", "ㅈ", "ㄷ", "ㄱ", "ㅅ", "ㅛ", "ㅕ", "ㅑ", "ㅐ", "ㅔ"),
                    arrayOf("ㅁ", "ㄴ", "ㅇ", "ㄹ", "ㅎ", "ㅗ", "ㅓ", "ㅏ", "ㅣ", ","),
                    arrayOf("⇧", "ㅋ", "ㅌ", "ㅊ", "ㅍ", "ㅠ", "ㅜ", "ㅡ", ".", "⌫")
                )
            }
            KeyboardMode.ENGLISH -> if (shiftOn) {
                arrayOf(
                    row0,
                    arrayOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
                    arrayOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "_"),
                    arrayOf("⇧", "Z", "X", "C", "V", "B", "N", "M", "/", "⌫")
                )
            } else {
                arrayOf(
                    row0,
                    arrayOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                    arrayOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "-"),
                    arrayOf("⇧", "z", "x", "c", "v", "b", "n", "m", ".", "⌫")
                )
            }
            KeyboardMode.SYMBOLS -> arrayOf(
                row0,
                arrayOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")"),
                arrayOf("-", "_", "=", "+", "[", "]", "{", "}", "/", "\\"),
                arrayOf(":", ";", "'", "\"", ",", ".", "?", "~", "|", "⌫")
            )
        }
    }

    private fun onCharKeyPressed(row: Int, col: Int) {
        val label = currentKeyLabels()[row][col]
        if (row == 3 && col == 9) {
            performBackspace()
            return
        }
        if (row == 3 && col == 0 && mode != KeyboardMode.SYMBOLS) {
            toggleShift()
            return
        }

        if (mode == KeyboardMode.KOREAN && row >= 1 && label.length == 1) {
            val ch = label[0]
            if (ch in 'ㄱ'..'ㅣ') {
                composer.inputJamo(ch)
            } else {
                composer.inputLiteral(label)
            }
        } else {
            composer.inputLiteral(label)
        }

        // Auto-unshift after 1 character
        if (shiftOn && mode != KeyboardMode.SYMBOLS) {
            shiftOn = false
            renderKeys()
        }
        updatePreview()
    }

    private fun performBackspace() {
        composer.backspace()
        updatePreview()
    }

    private fun performSpace() {
        composer.inputLiteral(" ")
        updatePreview()
    }

    private fun toggleKoreanEnglish() {
        composer.commit()
        shiftOn = false
        mode = when (mode) {
            KeyboardMode.KOREAN -> KeyboardMode.ENGLISH
            KeyboardMode.ENGLISH -> KeyboardMode.KOREAN
            KeyboardMode.SYMBOLS -> lastAlphaMode
        }
        if (mode == KeyboardMode.KOREAN || mode == KeyboardMode.ENGLISH) {
            lastAlphaMode = mode
        }
        renderKeys()
        updatePreview()
    }

    private fun toggleSymbols() {
        composer.commit()
        shiftOn = false
        mode = if (mode == KeyboardMode.SYMBOLS) lastAlphaMode else KeyboardMode.SYMBOLS
        renderKeys()
        updatePreview()
    }

    private fun toggleShift() {
        if (mode == KeyboardMode.SYMBOLS) return
        shiftOn = !shiftOn
        renderKeys()
    }

    private fun updatePreview() {
        val req = activeRequest
        val committed = composer.getCommittedText()
        val composing = composer.getComposingChar()

        if (committed.isEmpty() && composing == null) {
            val hint = req?.hint?.takeIf { it.isNotBlank() } ?: "리모컨 방향키로 입력해 주세요"
            previewText.text = hint
            previewText.setTextColor(Color.parseColor("#94A3B8"))
            return
        }

        previewText.setTextColor(Color.parseColor("#F8FAFC"))
        val isPassword = req?.isPassword == true
        val builder = SpannableStringBuilder()

        if (isPassword) {
            builder.append("•".repeat(committed.length))
        } else {
            builder.append(committed)
        }

        if (composing != null) {
            val start = builder.length
            builder.append(if (isPassword) "•" else composing.toString())
            builder.setSpan(
                ForegroundColorSpan(Color.parseColor("#60A5FA")),
                start,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                UnderlineSpan(),
                start,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val caretStart = builder.length
        builder.append("▏")
        builder.setSpan(
            ForegroundColorSpan(Color.parseColor("#60A5FA")),
            caretStart,
            builder.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        previewText.text = builder
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
