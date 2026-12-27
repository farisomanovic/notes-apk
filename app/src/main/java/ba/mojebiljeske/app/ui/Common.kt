package ba.mojebiljeske.app.ui

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.PaddingValues
import ba.mojebiljeske.app.R

@Composable
fun AppIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), null, modifier, tint)

@Composable
fun IconAction(
    @DrawableRes icon: Int, @StringRes label: Int, modifier: Modifier = Modifier,
    enabled: Boolean = true, onClick: () -> Unit,
) = IconButton(onClick, modifier, enabled) { Icon(painterResource(icon), stringResource(label)) }

/** A screen with a title and a back button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    @StringRes title: Int, onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) = Scaffold(
    topBar = {
        TopAppBar(
            title = { Text(stringResource(title)) },
            navigationIcon = { IconAction(R.drawable.ic_arrow_back, R.string.back, onClick = onBack) },
            actions = actions,
        )
    },
    contentWindowInsets = WindowInsets.safeDrawing,
    content = content,
)

@Composable
fun ConfirmDialog(title: String, text: String?, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = text?.let { { Text(it) } },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** Asks for a folder name. [taken] are names already in use. */
@Composable
fun FolderNameDialog(@StringRes title: Int, initial: String, taken: List<String>, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val name = value.text.trim()
    val exists = taken.any { it.equals(name, ignoreCase = true) && !it.equals(initial, ignoreCase = true) }
    val valid = name.isNotEmpty() && !exists
    fun done() {
        if (!valid) return
        onDismiss()
        onDone(name)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value, { if (it.text.length <= 50) value = it },
                Modifier.focusRequester(focus),
                label = { Text(stringResource(R.string.folder_name)) },
                singleLine = true,
                isError = exists,
                supportingText = if (exists) ({ Text(stringResource(R.string.folder_exists)) }) else null,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
            )
        },
        confirmButton = { TextButton(::done, enabled = valid) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Today shows only the time, this year without the year. */
@Composable
fun shortDate(time: Long): String {
    val context = LocalContext.current
    val flag = if (DateUtils.isToday(time)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
    return DateUtils.formatDateTime(context, time, flag)
}
