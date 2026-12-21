package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.pageErrorActions
import com.hippo.ehviewer.ui.common.pageErrorHandlers

@Composable
fun LoadStateIndicator(
    modifier: Modifier = Modifier,
    state: LoadState,
    retry: () -> Unit,
    onLogin: (() -> Unit)? = null,
    onSwitchSource: (() -> Unit)? = null,
    onViewDownloads: (() -> Unit)? = null,
) = when (state) {
    is LoadState.Loading -> {
        LinearWavyProgressIndicator(modifier = modifier)
    }
    is LoadState.Error -> {
        val classification = ErrorMapper.classify(state.error, hasOfflineDownloads = onViewDownloads != null)
        ErrorNotice(
            classification = classification,
            actionHandlers = pageErrorHandlers(
                onRetry = retry,
                onLogin = onLogin,
                onSwitchSource = onSwitchSource,
                onViewDownloads = onViewDownloads,
            ),
            actions = pageErrorActions(classification, hasSwitchSourceQuery = onSwitchSource != null),
            compact = true,
            rateLimitKey = state.error,
            modifier = modifier.fillMaxWidth().padding(12.dp),
        )
    }
    is LoadState.NotLoading -> Unit
}
