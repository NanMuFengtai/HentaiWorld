package com.ehviewer.core.ui.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import arrow.resilience.Schedule
import arrow.resilience.retry
import com.ehviewer.core.ui.util.PredictiveBackEasing
import com.ehviewer.core.ui.util.asyncState
import com.ehviewer.core.ui.util.snackBarPadding
import com.ehviewer.core.util.launch
import com.ehviewer.core.util.onEachLatest
import kotlin.time.Duration.Companion.microseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

@Stable
enum class FabLayoutValue { Hidden, Primary, Expand }

@Stable
@Composable
fun rememberFabLayoutState(initialValue: FabLayoutValue = FabLayoutValue.Primary) = remember {
    FabLayoutState(initialValue)
}

@Stable
class FabLayoutState(
    initialValue: FabLayoutValue,
    private val animationSpec: AnimationSpec<Float> = tween(FAB_ANIMATE_TIME),
) {
    val mutatorMutex = MutatorMutex()

    val appearProgress = Animatable(if (initialValue != FabLayoutValue.Hidden) 1f else 0f)
        .apply { updateBounds(0f, 1f) }

    val expandProgress = Animatable(if (initialValue == FabLayoutValue.Expand) 1f else 0f)
        .apply { updateBounds(0f, 1f) }

    private suspend fun downTo(value: FabLayoutValue, priority: MutatePriority) = mutatorMutex.mutate(priority) {
        if (expandProgress.value != 0f) {
            expandProgress.animateTo(0f, animationSpec)
        }
        if (value == FabLayoutValue.Hidden) {
            appearProgress.animateTo(0f, animationSpec)
        }
    }

    private suspend fun upTo(value: FabLayoutValue, priority: MutatePriority) = mutatorMutex.mutate(priority) {
        if (appearProgress.value != 1f) {
            appearProgress.animateTo(1f, animationSpec)
        }
        if (value == FabLayoutValue.Expand) {
            expandProgress.animateTo(1f, animationSpec)
        }
    }

    suspend fun show(priority: MutatePriority = MutatePriority.Default) = upTo(FabLayoutValue.Primary, priority)
    suspend fun hide(priority: MutatePriority = MutatePriority.Default) = downTo(FabLayoutValue.Hidden, priority)
    suspend fun collapse(priority: MutatePriority = MutatePriority.Default) = downTo(FabLayoutValue.Primary, priority)
    suspend fun expand(priority: MutatePriority = MutatePriority.Default) = upTo(FabLayoutValue.Expand, priority)
}

private val fabSyncSchedule = Schedule.linear<Throwable>(100.microseconds)

/**
 * FAB 点击回调的契约：回调在 **主线程** 上执行，可以安全地弹 Toast/Snackbar/Dialog、
 * 启动 ActivityResult；耗时工作请自己 withContext(Dispatchers.IO)，不要阻塞主线程。
 */
fun interface FabBuilder {
    fun onClick(icon: ImageVector, label: String?, autoClose: Boolean, that: suspend () -> Unit)
    fun onClick(icon: ImageVector, autoClose: Boolean, that: suspend () -> Unit) = onClick(icon, null, autoClose, that)
    fun onClick(icon: ImageVector, that: suspend () -> Unit) = onClick(icon, null, true, that)
    fun onClick(icon: ImageVector, label: String?, that: suspend () -> Unit) = onClick(icon, label, true, that)
}

@Composable
context(_: CoroutineScope)
fun FabLayout(
    hidden: Boolean,
    expanded: Boolean,
    onExpandChanged: (Boolean) -> Unit,
    autoCancel: Boolean,
    fabBuilder: FabBuilder.() -> Unit,
) {
    val updatedHidden by rememberUpdatedState(hidden)
    val updatedExpanded by rememberUpdatedState(expanded)
    val newState = when {
        updatedHidden -> FabLayoutValue.Hidden
        updatedExpanded -> FabLayoutValue.Expand
        else -> FabLayoutValue.Primary
    }
    val state = rememberFabLayoutState(newState)
    LaunchedEffect(newState) {
        fabSyncSchedule.retry {
            when (newState) {
                FabLayoutValue.Expand -> state.expand()
                FabLayoutValue.Hidden -> state.hide()
                FabLayoutValue.Primary -> {
                    state.collapse()
                    state.show()
                }
            }
        }
    }
    val builder by rememberUpdatedState(fabBuilder)

    val secondaryFab by asyncState(
        produce = { buildFab(builder) },
        transform = { onEachLatest { state.collapse(MutatePriority.PreventUserInput) } },
    )

    val density = LocalDensity.current
    val interval = remember(density) { with(density) { FabInterval.roundToPx() } }
    val padding = remember(density) { with(density) { FabPadding.roundToPx() } }

    if (updatedExpanded && autoCancel) {
        Spacer(
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { onExpandChanged(false) }
            },
        )
    }

    val animatedProgress by state.expandProgress.asState()
    PredictiveBackHandler(updatedExpanded) { flow ->
        try {
            state.mutatorMutex.mutate(MutatePriority.UserInput) {
                flow.collect {
                    val eased = PredictiveBackEasing.transform(it.progress)
                    state.expandProgress.snapTo(1 - eased)
                }
            }
            onExpandChanged(false)
        } catch (_: CancellationException) {
            launch { state.expand() }
        }
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().navigationBarsPadding().snackBarPadding(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        val availableHeight = maxHeight
        if (!state.appearProgress.isRunning && !updatedHidden) {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = animatedProgress },
                contentAlignment = Alignment.BottomEnd,
            ) {
                with(secondaryFab) {
                    // 皮匠 CATEGORY-PAGE §1.2 + 12-16 质检小屏实测修订：
                    // 调用方（SourcePager）已用 topBar 的 innerPadding 把顶栏让出来；按剩下的可用高度算
                    // 一列最多放几行，放不下就等分多列（右列贴主按钮轴，其余列向左排，列距 48dp）。
                    // 720×1280@420 实测：顶栏底 177dp，每列 4 行放得下、5 行会顶进顶栏，
                    // 所以 9 项 = 3 列 × 3 行（右列 0..2 / 中列 3..5 / 左列 6..8），8 项仍是 2 列 × 4 行。
                    val maxRows = (((availableHeight - 72.dp) / FabInterval).toInt()).coerceAtLeast(1)
                    val columnCount = (size + maxRows - 1) / maxRows
                    val rowsPerColumn = (size + columnCount - 1) / columnCount
                    val columnGap = with(density) { 48.dp.roundToPx() }
                    forEachIndexed { index, (imageVector, label, autoClose, onClick) ->
                        val columnFromRight = index / rowsPerColumn
                        val row = index % rowsPerColumn
                        // 各列顶部对齐：统一用 rowsPerColumn 当顶边基准（最后一列不足也顶对齐）。
                        val targetY = interval * (rowsPerColumn - row) + padding
                        val targetX = -columnFromRight * columnGap
                        SmallFloatingActionButton(
                            onClick = {
                                // 回调必须在主线程：Toast/Dialog/ActivityResult 在无 Looper 线程上会直接抛异常。
                                // FAB 收起会取消这个组合 scope，用 NonCancellable 保证 SAF / 对话框流程不被打断。
                                launch(Dispatchers.Main) {
                                    withContext(NonCancellable) { onClick() }
                                    if (autoClose) onExpandChanged(false)
                                }
                            },
                            modifier = Modifier.padding(20.dp).offset {
                                IntOffset(
                                    lerp(0, targetX, animatedProgress),
                                    -lerp(0, targetY, animatedProgress),
                                )
                            },
                        ) {
                            Icon(imageVector = imageVector, contentDescription = label)
                        }
                    }
                }
            }
        }
        val appearState by state.appearProgress.asState()
        FloatingActionButton(
            onClick = { onExpandChanged(!updatedExpanded) },
            modifier = Modifier.padding(16.dp).graphicsLayer {
                rotationZ = lerp(-90f, 0f, appearState)
                scaleX = appearState
                scaleY = appearState
            },
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    rotationZ = lerp(-135f, 0f, animatedProgress)
                },
            )
        }
    }
}

private fun buildFab(builder: FabBuilder.() -> Unit) = buildList {
    builder { icon, label, autoClose, action ->
        add(FabAction(icon, label, autoClose, action))
    }
}

private data class FabAction(
    val icon: ImageVector,
    val label: String?,
    val autoClose: Boolean,
    val onClick: suspend () -> Unit,
)

private val FabInterval = 56.dp // Small FAB height + 16 dp
private val FabPadding = 8.dp // (FAB height - small FAB height) / 2
const val FAB_ANIMATE_TIME = 300
