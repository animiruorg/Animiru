package eu.kanade.presentation.more.settings.screen.player.custombutton.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.settings.screen.player.editor.codeeditor.githubTheme
import eu.kanade.presentation.more.settings.screen.player.editor.codeeditor.luaHighlight
import eu.kanade.presentation.more.settings.screen.player.editor.codeeditor.toAnnotatedString
import kotlinx.coroutines.delay
import tachiyomi.domain.custombutton.model.CustomButton
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun CustomButtonButtonDialog(
    onDismissRequest: () -> Unit,
    onAction: (String, String, String, String) -> Unit,
    titleRes: StringResource,
    actionRes: StringResource,
    buttonNames: List<String>,
    initialState: CustomButton?,
) {
    val titleState = rememberTextFieldState(initialState?.name ?: "")

    val luaHighlight = remember { luaHighlight(githubTheme) }
    val luaHighlightTransformation = remember(luaHighlight) {
        OutputTransformation {
            val highlighted = luaHighlight.toAnnotatedString(asCharSequence().toString())
            highlighted.spanStyles.forEach { range ->
                addStyle(range.item, range.start, range.end)
            }
        }
    }
    val contentState = rememberTextFieldState(initialState?.content ?: "")
    val longPressContentState = rememberTextFieldState(initialState?.longPressContent ?: "")
    val startUpState = rememberTextFieldState(initialState?.onStartup ?: "")

    val focusRequester = remember { FocusRequester() }
    val titleAlreadyExists by remember {
        derivedStateOf {
            buttonNames.contains(titleState.text.toString())
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = titleState.text.isNotEmpty() && contentState.text.isNotEmpty() && !titleAlreadyExists,
                onClick = {
                    onAction(
                        titleState.text.toString(),
                        contentState.text.toString(),
                        longPressContentState.text.toString(),
                        startUpState.text.toString(),
                    )
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(actionRes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Row {
                Text(text = stringResource(titleRes))
                initialState?.id?.let { buttonId ->
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(AYMR.strings.pref_player_custom_button_id, buttonId),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.alpha(alpha = DISABLED_ALPHA),
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    modifier = Modifier
                        .focusRequester(focusRequester),
                    state = titleState,
                    label = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_title))
                    },
                    supportingText = {
                        val msgRes = if (titleState.text.isNotEmpty() && titleAlreadyExists) {
                            AYMR.strings.pref_player_custom_button_error_exists
                        } else {
                            MR.strings.information_required_plain
                        }
                        Text(text = stringResource(msgRes))
                    },
                    isError = titleState.text.isNotEmpty() && titleAlreadyExists,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )

                OutlinedTextField(
                    state = contentState,
                    outputTransformation = luaHighlightTransformation,
                    label = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_content))
                    },
                    supportingText = {
                        Text(text = stringResource(MR.strings.information_required_plain))
                    },
                    lineLimits = TextFieldLineLimits.MultiLine(3, 5),
                )

                OutlinedTextField(
                    state = longPressContentState,
                    outputTransformation = luaHighlightTransformation,
                    label = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_content_long))
                    },
                    supportingText = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_optional))
                    },
                    lineLimits = TextFieldLineLimits.MultiLine(3, 5),
                )

                OutlinedTextField(
                    state = startUpState,
                    outputTransformation = luaHighlightTransformation,
                    label = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_startup))
                    },
                    supportingText = {
                        Text(text = stringResource(AYMR.strings.pref_player_custom_button_optional))
                    },
                    lineLimits = TextFieldLineLimits.MultiLine(2, 4),
                )
            }
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun CustomButtonCreateDialog(
    onDismissRequest: () -> Unit,
    onCreate: (String, String, String, String) -> Unit,
    buttonNames: List<String>,
) {
    CustomButtonButtonDialog(
        onDismissRequest = onDismissRequest,
        onAction = onCreate,
        titleRes = AYMR.strings.pref_player_custom_button_add,
        actionRes = MR.strings.action_add,
        buttonNames = buttonNames,
        initialState = null,
    )
}

@Composable
fun CustomButtonEditDialog(
    onDismissRequest: () -> Unit,
    onEdit: (String, String, String, String) -> Unit,
    buttonNames: List<String>,
    initialState: CustomButton,
) {
    CustomButtonButtonDialog(
        onDismissRequest = onDismissRequest,
        onAction = onEdit,
        titleRes = AYMR.strings.pref_player_custom_button_edit,
        actionRes = MR.strings.action_edit,
        buttonNames = buttonNames,
        initialState = initialState,
    )
}

@Composable
fun CustomButtonDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    buttonTitle: String,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismissRequest()
            }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(AYMR.strings.pref_player_custom_button_delete))
        },
        text = {
            Text(text = stringResource(AYMR.strings.pref_player_custom_button_delete_confirm, buttonTitle))
        },
    )
}
