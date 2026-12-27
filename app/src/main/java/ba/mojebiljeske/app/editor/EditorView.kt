package ba.mojebiljeske.app.editor

import android.annotation.SuppressLint
import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import ba.mojebiljeske.app.R
import ba.mojebiljeske.app.data.Drawings

/** The scrolling page of a note: title, date and text. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class EditorView(context: Context, drawings: Drawings) : ScrollView(context) {
    val title = EditText(context)
    val info = TextView(context)
    val body = NoteEditText(context, drawings)

    init {
        isFillViewport = true // touching the empty space under the text puts the cursor in the text
        isVerticalScrollBarEnabled = true
        isSaveEnabled = false
        val side = dp(20)
        title.apply {
            background = null
            isSaveEnabled = false
            hint = context.getString(R.string.title_hint)
            // One line for the keyboard (it shows "next" instead of Enter), but long titles still wrap.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_NEXT or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            setHorizontallyScrolling(false)
            maxLines = 5
            paint.isFakeBoldText = true
            setPadding(side, dp(8), side, dp(4))
            setOnEditorActionListener { _, _, _ ->
                body.requestFocus()
                body.setSelection(0)
                true
            }
        }
        info.setPadding(side, 0, side, dp(4))
        body.apply {
            hint = context.getString(R.string.body_hint)
            setPadding(side, dp(8), side, dp(32))
        }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(info, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f))
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun setLook(look: Look, ruling: Int) {
        title.setTextColor(look.text)
        title.setHintTextColor(fade(look.text, 0.4f))
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, look.em * 1.5f)
        info.setTextColor(fade(look.text, 0.6f))
        info.setTextSize(TypedValue.COMPLEX_UNIT_PX, look.em * 0.75f)
        info.gravity = Gravity.START
        body.setLook(look)
        body.ruling = ruling
    }

    fun showKeyboard() {
        ViewCompat.getWindowInsetsController(body)?.show(WindowInsetsCompat.Type.ime())
    }

    fun hideKeyboard() {
        // Asked directly, because on older versions the newer way does nothing here.
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        body.clearFocus()
        title.clearFocus()
    }

    fun onTitleChanged(action: () -> Unit) {
        title.doAfterTextChanged { action() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // The keyboard has just opened: keep the cursor visible above it.
        if (h < oldh && body.isFocused) post { body.bringPointIntoView(body.selectionEnd) }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
