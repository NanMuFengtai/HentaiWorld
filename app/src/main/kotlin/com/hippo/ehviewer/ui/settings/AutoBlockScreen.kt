package com.hippo.ehviewer.ui.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.block.AutoBlockRule
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.util.AppLog
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch

private data class AutoBlockEditorRequest(
    val index: Int?,
    val rule: AutoBlockRule?,
)

private const val TAG = "AutoBlockScreen"

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.AutoBlockScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val rules by AutoBlockStore.rules.collectAsState()
    var editor by remember { mutableStateOf<AutoBlockEditorRequest?>(null) }
    var deleteTarget by remember { mutableStateOf<AutoBlockRule?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.auto_block_title)) },
                navigationIcon = { NavigationIcon() },
                actions = {
                    IconButton(onClick = { editor = AutoBlockEditorRequest(index = null, rule = null) }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.auto_block_add),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            if (rules.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.auto_block_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.auto_block_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                itemsIndexed(rules, key = { _, rule -> rule.keyword }) { index, rule ->
                    AutoBlockRuleRow(
                        rule = rule,
                        onEdit = { editor = AutoBlockEditorRequest(index = index, rule = rule) },
                        onDelete = { deleteTarget = rule },
                    )
                    if (index < rules.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
            item(key = "scope") {
                AutoBlockScopeExplanation()
            }
        }
    }

    editor?.let { request ->
        AutoBlockEditorDialog(
            request = request,
            existingRules = rules,
            onDismiss = { editor = null },
        )
    }
    deleteTarget?.let { target ->
        AutoBlockDeleteDialog(
            rule = target,
            onConfirm = {
                AutoBlockStore.replaceRules(rules.filterNot { it.keyword == target.keyword })
            },
            onDeleted = { deleteTarget = null },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun AutoBlockRuleRow(
    rule: AutoBlockRule,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val editLabel = stringResource(R.string.auto_block_row_edit_a11y, rule.keyword)
    val deleteLabel = stringResource(R.string.auto_block_row_delete_a11y, rule.keyword)
    val conditionText = when {
        rule.matchTitle && rule.matchTag -> stringResource(R.string.auto_block_match_title) + " + " +
            stringResource(R.string.auto_block_match_tag)
        rule.matchTitle -> stringResource(R.string.auto_block_match_title)
        rule.matchTag -> stringResource(R.string.auto_block_match_tag)
        else -> ""
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = editLabel, onClick = onEdit)
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
        ) {
            Text(
                text = rule.keyword,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = conditionText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = deleteLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AutoBlockScopeExplanation() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.auto_block_scope_title))
        listOf(
            R.string.auto_block_scope_where,
            R.string.auto_block_scope_tags,
            R.string.auto_block_scope_case,
        ).forEach { textRes ->
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AutoBlockEditorDialog(
    request: AutoBlockEditorRequest,
    existingRules: List<AutoBlockRule>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyword by remember(request) {
        mutableStateOf(
            TextFieldValue(
                text = request.rule?.keyword.orEmpty(),
                selection = TextRange(request.rule?.keyword?.length ?: 0),
            ),
        )
    }
    var matchTitle by remember(request) { mutableStateOf(request.rule?.matchTitle == true) }
    var matchTag by remember(request) { mutableStateOf(request.rule?.matchTag == true) }
    var error by remember(request) { mutableStateOf<AutoBlockDraftError?>(null) }
    var writeFailed by remember(request) { mutableStateOf(false) }
    var saving by remember(request) { mutableStateOf(false) }

    val keywordIsError = error == AutoBlockDraftError.Blank ||
        error == AutoBlockDraftError.TooLong ||
        error == AutoBlockDraftError.Duplicate
    val supportingText = when (error) {
        AutoBlockDraftError.Blank -> stringResource(R.string.auto_block_keyword_hint)
        AutoBlockDraftError.TooLong -> stringResource(R.string.auto_block_error_too_long, AUTO_BLOCK_KEYWORD_MAX_LENGTH)
        AutoBlockDraftError.Duplicate -> stringResource(R.string.auto_block_error_duplicate)
        else -> stringResource(R.string.auto_block_keyword_tip)
    }

    fun submit() {
        if (saving) return
        writeFailed = false
        val validationError = validateAutoBlockDraft(
            keyword = keyword.text,
            matchTitle = matchTitle,
            matchTag = matchTag,
            existingRules = existingRules,
            editingIndex = request.index,
        )
        if (validationError != null) {
            error = validationError
            return
        }
        error = null
        val newRules = buildAutoBlockRules(
            existingRules = existingRules,
            keyword = keyword.text,
            matchTitle = matchTitle,
            matchTag = matchTag,
            editingIndex = request.index,
        )
        saving = true
        scope.launch {
            try {
                val outcome = runAutoBlockWrite(
                    write = { AutoBlockStore.replaceRules(newRules) },
                    onFailure = { AppLog.w(TAG, "保存自动屏蔽规则失败", it) },
                )
                when (outcome) {
                    AutoBlockWriteOutcome.Success -> onDismiss()
                    AutoBlockWriteOutcome.Failure -> writeFailed = true
                }
            } finally {
                saving = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                text = stringResource(
                    if (request.index != null) R.string.auto_block_edit_title else R.string.auto_block_add,
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { value ->
                        keyword = value
                        writeFailed = false
                        if (error != AutoBlockDraftError.NoCondition) error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.auto_block_keyword)) },
                    placeholder = { Text(text = stringResource(R.string.auto_block_keyword_hint)) },
                    isError = keywordIsError,
                    supportingText = { Text(text = supportingText) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.auto_block_match_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AutoBlockCheckRow(
                    text = stringResource(R.string.auto_block_match_title),
                    checked = matchTitle,
                    onCheckedChange = {
                        matchTitle = it
                        writeFailed = false
                        if (error == AutoBlockDraftError.NoCondition) error = null
                    },
                )
                AutoBlockCheckRow(
                    text = stringResource(R.string.auto_block_match_tag),
                    checked = matchTag,
                    onCheckedChange = {
                        matchTag = it
                        writeFailed = false
                        if (error == AutoBlockDraftError.NoCondition) error = null
                    },
                )
                if (error == AutoBlockDraftError.NoCondition) {
                    Text(
                        text = stringResource(R.string.auto_block_error_match_none),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (writeFailed) {
                    Text(
                        text = stringResource(R.string.auto_block_write_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !saving, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun AutoBlockCheckRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AutoBlockDeleteDialog(
    rule: AutoBlockRule,
    onConfirm: suspend () -> Unit,
    onDeleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var deleting by remember(rule) { mutableStateOf(false) }
    var writeFailed by remember(rule) { mutableStateOf(false) }

    fun confirm() {
        if (deleting) return
        writeFailed = false
        deleting = true
        scope.launch {
            try {
                val outcome = runAutoBlockWrite(
                    write = onConfirm,
                    onFailure = { AppLog.w(TAG, "删除自动屏蔽规则失败", it) },
                )
                when (outcome) {
                    AutoBlockWriteOutcome.Success -> onDeleted()
                    AutoBlockWriteOutcome.Failure -> writeFailed = true
                }
            } finally {
                deleting = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text(text = stringResource(R.string.auto_block_delete_title)) },
        text = {
            Column {
                Text(text = stringResource(R.string.auto_block_delete_message, rule.keyword))
                if (writeFailed) {
                    Text(
                        text = stringResource(R.string.auto_block_write_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::confirm, enabled = !deleting, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
