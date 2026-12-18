package com.ehviewer.core.ui.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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

enum class FabItemTone {
    Primary,
    PrimaryContainer,
}

/**
 * 右下菜单的单个操作项。
 *
 * [enabled] 为 false 时仍显示并保留名称，但置灰且不响应点击；[tone] 决定底色与图标色。
 */
data class FabItem(
    val icon: ImageVector,
    val label: String? = null,
    val enabled: Boolean = true,
    val tone: FabItemTone = FabItemTone.PrimaryContainer,
    val onClick: () -> Unit,
)

/**
 * 带标签、禁用态、分组间距与 48dp 点击区的菜单式 FAB 布局。
 *
 * 与旧的 builder 重载并存；[FabLayout] 旧调用方行为不变。
 * [itemSpacing] 返回该条目额外让出的横/纵向 dp（组间比组内多 8dp），不影响 40dp 视觉尺寸。
 */
@Composable
context(scope: CoroutineScope)
fun FabLayout(
    hidden: Boolean,
    expanded: Boolean,
    onExpandChanged: (Boolean) -> Unit,
    autoCancel: Boolean,
    items: List<FabItem>,
    showAllLabels: Boolean = false,
    itemSpacing: (index: Int, rowsPerColumn: Int, itemCount: Int) -> FabItemSpacing = { _, _, _ -> FabItemSpacing() },
) {
    val updatedHidden by rememberUpdatedState(hidden)
    val updatedExpanded by rememberUpdatedState(expanded)
    val latestItems = rememberUpdatedState(items)
    val latestOnExpandChanged = rememberUpdatedState(onExpandChanged)
    val latestSpacing = rememberUpdatedState(itemSpacing)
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

    var longPressedIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(updatedExpanded) {
        if (!updatedExpanded) longPressedIndex = null
    }

    val progress = state.expandProgress
    val appear = state.appearProgress
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelMedium
    val textMeasurer = rememberTextMeasurer()

    if (updatedExpanded && autoCancel) {
        Spacer(
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { latestOnExpandChanged.value(false) }
            },
        )
    }

    PredictiveBackHandler(updatedExpanded) { flow ->
        try {
            state.mutatorMutex.mutate(MutatePriority.UserInput) {
                flow.collect {
                    val eased = PredictiveBackEasing.transform(it.progress)
                    state.expandProgress.snapTo(1 - eased)
                }
            }
            latestOnExpandChanged.value(false)
        } catch (_: CancellationException) {
            scope.launch { state.expand() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().navigationBarsPadding().snackBarPadding(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        val availableHeight = maxHeight
        val availableWidth = maxWidth
        val maxRows = (((availableHeight - 72.dp) / FabInterval).toInt()).coerceAtLeast(1)
        val currentItems = latestItems.value
        val itemCount = currentItems.size
        val columnCount = if (itemCount == 0) 0 else (itemCount + maxRows - 1) / maxRows
        val rowsPerColumn = if (columnCount == 0) 0 else (itemCount + columnCount - 1) / columnCount
        val columnGap = 48.dp

        if (!state.appearProgress.isRunning && !updatedHidden) {
            val iconRects = List(itemCount) { index ->
                val spacing = latestSpacing.value(index, rowsPerColumn, itemCount)
                val columnFromRight = index / rowsPerColumn
                val row = index % rowsPerColumn
                val targetY = FabInterval * (rowsPerColumn - row) + FabPadding - spacing.extraVerticalDp.dp
                val left = availableWidth - 60.dp - columnGap * columnFromRight - spacing.extraHorizontalDp.dp
                val top = availableHeight - 60.dp - targetY
                FabIconRect(left.value, top.value, 40f, 40f)
            }
            val labelSizes = currentItems.map { item ->
                item.label?.let { label ->
                    val measured = textMeasurer.measure(
                        text = AnnotatedString(label),
                        style = labelStyle,
                        maxLines = 1,
                        softWrap = false,
                    )
                    FabLabelSize(
                        width = with(density) { measured.size.width.toDp().value } + 16f,
                        height = with(density) { measured.size.height.toDp().value } + 4f,
                    )
                }
            }
            val shownIndices: Set<Int> = when {
                !updatedExpanded -> emptySet()
                showAllLabels -> currentItems.indices.toSet()
                else -> longPressedIndex?.let(::setOf) ?: emptySet()
            }
            val placements = fabLabelPlacements(
                iconRects = iconRects,
                labelSizes = labelSizes,
                shownIndices = shownIndices,
                rowsPerColumn = rowsPerColumn,
                availableWidthDp = availableWidth.value,
                availableHeightDp = availableHeight.value,
            )

            Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }) {
                currentItems.forEachIndexed { index, item ->
                    val spacing = latestSpacing.value(index, rowsPerColumn, itemCount)
                    val columnFromRight = index / rowsPerColumn
                    val row = index % rowsPerColumn
                    val targetY = FabInterval * (rowsPerColumn - row) + FabPadding - spacing.extraVerticalDp.dp
                    val targetX = columnGap * columnFromRight + spacing.extraHorizontalDp.dp
                    QuickFabButton(
                        modifier = Modifier
                            .offset {
                                val p = progress.value
                                IntOffset(
                                    (availableWidth - 64.dp - targetX * p).roundToPx(),
                                    (availableHeight - 64.dp - targetY * p).roundToPx(),
                                )
                            }
                            .size(48.dp),
                        item = item,
                        itemAt = { latestItems.value.getOrNull(index) },
                        onTap = { clicked ->
                            scope.launch(Dispatchers.Main) {
                                withContext(NonCancellable) { clicked.onClick() }
                                latestOnExpandChanged.value(false)
                            }
                        },
                        onLongPressStart = { longPressedIndex = index },
                        onLongPressEnd = { if (longPressedIndex == index) longPressedIndex = null },
                    )
                }

                currentItems.forEachIndexed { index, item ->
                    val placement = placements.getOrNull(index) ?: return@forEachIndexed
                    val text = item.label ?: return@forEachIndexed
                    if (placement.width <= 0f || placement.height <= 0f) return@forEachIndexed
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(placement.left.dp.roundToPx(), placement.top.dp.roundToPx()) }
                            .size(placement.width.dp, placement.height.dp)
                            .graphicsLayer { alpha = if (progress.value > 0.5f) 1f else 0f },
                    ) {
                        FabLabelPill(
                            text = text,
                            width = placement.width.dp,
                            height = placement.height.dp,
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { latestOnExpandChanged.value(!updatedExpanded) },
            modifier = Modifier.padding(16.dp).graphicsLayer {
                rotationZ = lerp(-90f, 0f, appear.value)
                scaleX = appear.value
                scaleY = appear.value
            },
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    rotationZ = lerp(-135f, 0f, progress.value)
                },
            )
        }
    }
}

@Composable
private fun QuickFabButton(
    modifier: Modifier,
    item: FabItem,
    itemAt: () -> FabItem?,
    onTap: (FabItem) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
) {
    val latestItemAt = rememberUpdatedState(itemAt)
    val latestOnTap = rememberUpdatedState(onTap)
    val latestOnLongPressStart = rememberUpdatedState(onLongPressStart)
    val latestOnLongPressEnd = rememberUpdatedState(onLongPressEnd)
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && item.enabled) 0.94f else 1f,
        animationSpec = tween(100),
    )
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when (item.tone) {
        FabItemTone.Primary -> colorScheme.primary
        FabItemTone.PrimaryContainer -> colorScheme.primaryContainer
    }
    val contentColor = when (item.tone) {
        FabItemTone.Primary -> colorScheme.onPrimary
        FabItemTone.PrimaryContainer -> colorScheme.onPrimaryContainer
    }

    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                item.label?.let { contentDescription = it }
                role = Role.Button
                if (item.enabled) {
                    onClick {
                        latestOnTap.value(item)
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(item.enabled, item.label) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var longPressed = false
                    try {
                        if (item.enabled) pressed = true
                        var up: PointerInputChange? = null
                        var finished = false
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            up = waitForUpOrCancellation()
                            finished = true
                        }
                        if (!finished) {
                            // 长按：标签一直显示到手指松开；期间吃掉事件，避免触发底下“点任意处收起”的点击。
                            longPressed = true
                            val current = latestItemAt.value()
                            if (current?.label != null) latestOnLongPressStart.value()
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                if (event.changes.none { it.pressed }) break
                            }
                        } else {
                            val upChange = up
                            if (upChange != null && !upChange.isConsumed) {
                                val current = latestItemAt.value()
                                if (current?.enabled == true) latestOnTap.value(current)
                            }
                        }
                    } finally {
                        pressed = false
                        if (longPressed) latestOnLongPressEnd.value()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    alpha = if (item.enabled) 1f else 0.38f
                    scaleX = pressScale
                    scaleY = pressScale
                },
            shape = FloatingActionButtonDefaults.smallShape,
            color = containerColor,
            contentColor = contentColor,
            shadowElevation = 6.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun FabLabelPill(
    text: String,
    width: Dp,
    height: Dp,
) {
    Surface(
        modifier = Modifier.size(width, height),
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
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
