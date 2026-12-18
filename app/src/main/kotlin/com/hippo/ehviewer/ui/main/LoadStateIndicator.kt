package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.ui.common.ErrorNotice

@Composable
fun LoadStateIndicator(
    modifier: Modifier = Modifier,
    state: LoadState,
    retry: () -> Unit,
) = when (state) {
    is LoadState.Loading -> {
        LinearWavyProgressIndicator(modifier = modifier)
    }
    is LoadState.Error -> {
        ErrorNotice(
            classification = ErrorMapper.classify(state.error),
            actionHandlers = mapOf(ErrorAction.RETRY to retry),
            actions = listOf(ErrorAction.RETRY),
            compact = true,
            modifier = modifier.fillMaxWidth().padding(12.dp),
        )
    }
    is LoadState.NotLoading -> Unit
}
