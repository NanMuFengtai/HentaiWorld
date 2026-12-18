package com.hippo.ehviewer.ui.theme

import com.hippo.ehviewer.ui.theme.ReaderSystemBarsOverrideState.Appearance
import com.hippo.ehviewer.ui.theme.ReaderSystemBarsOverrideState.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSystemBarsOverrideTest {

    @Test
    fun `single reader enter and exit restores original appearance`() {
        val state = ReaderSystemBarsOverrideState()
        val original = Appearance(lightStatusBars = true, lightNavigationBars = true)
        val darkCanvas = Appearance(lightStatusBars = false, lightNavigationBars = false)
        val token = Any()

        assertFalse(state.isActive)
        assertEquals(Result.Apply(darkCanvas), state.enter(token, darkCanvas, current = original))
        assertTrue(state.isActive)
        assertEquals(1, state.activeCount)
        assertTrue(state.isOwner(token))
        assertEquals(darkCanvas, state.currentAppearance)

        assertEquals(Result.Restore(original), state.exit(token))
        assertFalse(state.isActive)
        assertEquals(0, state.activeCount)
        assertFalse(state.isOwner(token))
        assertNull(state.currentAppearance)
        assertEquals(Result.None, state.exit(token))
    }

    @Test
    fun `old reader exit keeps newest reader appearance and does not overwrite original`() {
        val state = ReaderSystemBarsOverrideState()
        val original = Appearance(lightStatusBars = true, lightNavigationBars = true)
        val oldReaderToken = Any()
        val newReaderToken = Any()
        val oldDarkCanvas = Appearance(lightStatusBars = false, lightNavigationBars = false)
        val newWhiteCanvas = Appearance(lightStatusBars = true, lightNavigationBars = true)

        val versionBefore = state.ownershipVersion
        assertEquals(Result.Apply(oldDarkCanvas), state.enter(oldReaderToken, oldDarkCanvas, current = original))
        val versionAfterFirstEnter = state.ownershipVersion
        assertTrue(versionAfterFirstEnter > versionBefore)
        assertEquals(Result.Apply(newWhiteCanvas), state.enter(newReaderToken, newWhiteCanvas, current = oldDarkCanvas))
        assertTrue(state.ownershipVersion > versionAfterFirstEnter)
        assertEquals(2, state.activeCount)
        assertTrue(state.isOwner(newReaderToken))
        assertFalse(state.isOwner(oldReaderToken))
        assertEquals(newWhiteCanvas, state.currentAppearance)

        // 旧阅读器先退场：新阅读器仍在外观所有者，不能恢复原值，也不能改回旧画布。
        assertEquals(Result.Apply(newWhiteCanvas), state.exit(oldReaderToken))
        assertTrue(state.isActive)
        assertEquals(1, state.activeCount)
        assertTrue(state.isOwner(newReaderToken))
        assertEquals(newWhiteCanvas, state.currentAppearance)

        // 最后一个退出才归零并恢复首次进入前保存的原值。
        assertEquals(Result.Restore(original), state.exit(newReaderToken))
        assertFalse(state.isActive)
        assertEquals(0, state.activeCount)
        assertNull(state.currentAppearance)
    }

    @Test
    fun `top reader exit falls back to remaining owners latest appearance`() {
        val state = ReaderSystemBarsOverrideState()
        val original = Appearance(lightStatusBars = true, lightNavigationBars = true)
        val firstToken = Any()
        val secondToken = Any()
        val dark = Appearance(lightStatusBars = false, lightNavigationBars = false)
        val light = Appearance(lightStatusBars = true, lightNavigationBars = true)

        assertEquals(Result.Apply(dark), state.enter(firstToken, dark, current = original))
        assertEquals(Result.Apply(dark), state.enter(secondToken, dark, current = dark))

        // 底层阅读器画布变化先存着，不抢当前所有者外观；顶层退出后按它最新的外观恢复。
        assertEquals(Result.None, state.update(firstToken, light))
        assertEquals(dark, state.currentAppearance)
        assertEquals(Result.Apply(light), state.exit(secondToken))
        assertTrue(state.isOwner(firstToken))
        assertEquals(light, state.currentAppearance)

        assertEquals(Result.Restore(original), state.exit(firstToken))
        assertFalse(state.isActive)
    }
}
