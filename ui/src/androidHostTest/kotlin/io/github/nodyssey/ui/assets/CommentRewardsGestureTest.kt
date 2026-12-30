package io.github.nodyssey.ui.assets

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import io.github.nodyssey.data.DailyQuota
import io.github.nodyssey.data.session.SessionState
import io.github.nodyssey.data.settings.CommentRewardsPosition
import io.github.nodyssey.data.settings.UserSettings
import io.github.plaza.core.AppClock
import io.github.plaza.designsys.theme.PlazaTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class CommentRewardsGestureTest {
    @get:Rule
    val compose = createComposeRule()

    private val scroll = ScrollState(0)
    private val page = mutableIntStateOf(0)
    private val centerPosition = CommentRewardsPosition(0.5f, 0.5f)
    private val writes = mutableListOf<CommentRewardsPosition>()
    private var pending: CompletableDeferred<DailyQuota>? = null
    private var reads = 0
    private lateinit var rewards: CommentRewardsViewModel
    private val button get() = compose.onNode(hasClickAction())
    private val details get() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))

    @Before
    fun setUp() {
        rewards = CommentRewardsViewModel(
            MutableStateFlow(SessionState(isSignedIn = true, fingerprint = 1)),
            AppClock { 0L },
            MutableStateFlow(UserSettings()),
            readPosition = { centerPosition },
            savePosition = { writes.add(it) },
        ) {
            reads++
            pending?.await() ?: DailyQuota(reads, 20)
        }
        compose.setContent {
            PlazaTheme {
                CompositionLocalProvider(LocalCommentRewards provides rewards) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().verticalScroll(scroll).height(2000.dp))
                        key(page.intValue) { CommentRewardsPill() }
                    }
                }
            }
        }
    }

    @After
    fun tearDown() = rewards.viewModelScope.cancel()

    @Test
    fun `the first swipe through the pill scrolls the feed after a reply and immediate return`() {
        compose.runOnIdle {
            pending = CompletableDeferred()
            rewards.published()
            page.intValue++
        }
        compose.runOnIdle { pending!!.complete(DailyQuota(13, 20)) }
        details.assertDoesNotExist()
        compose.onRoot().performTouchInput {
            swipe(center.copy(y = height * 0.85f), center.copy(y = height * 0.15f))
        }
        compose.runOnIdle {
            assertTrue(scroll.value > 0)
            assertEquals(DailyQuota(13, 20), rewards.state.value?.quota)
            assertTrue(writes.isEmpty())
            assertEquals(2, reads)
        }
    }

    @Test
    fun `a swipe starting on the open caption scrolls and its pending refresh cannot open it on another page`() {
        compose.runOnIdle { pending = CompletableDeferred() }
        button.performTouchInput { click() }
        details.performTouchInput { swipe(center, center - Offset(0f, height * 1.5f)) }
        compose.runOnIdle {
            assertTrue(scroll.value > 0)
            page.intValue++
        }
        compose.runOnIdle { pending!!.complete(DailyQuota(9, 20)) }
        details.assertDoesNotExist()
        compose.runOnIdle { assertEquals(DailyQuota(9, 20), rewards.state.value?.quota) }
    }

    @Test
    fun `scrolling across the edge handle or the old pill never restores or moves it`() {
        val tucked = centerPosition.copy(x = 1f, collapsed = true)
        compose.runOnIdle { rewards.move(tucked) }
        val arrowX = button.fetchSemanticsNode().boundsInRoot.center.x
        compose.onRoot().performTouchInput {
            swipe(Offset(arrowX, height * 0.82f), Offset(arrowX, height * 0.2f), durationMillis = 800)
        }
        compose.runOnIdle {
            assertTrue(scroll.value > 0)
            assertEquals(tucked, rewards.position.value)
        }
        compose.onRoot().performTouchInput {
            swipe(center, center + Offset(0f, height * 0.4f))
        }
        compose.runOnIdle {
            assertEquals(listOf(tucked), writes)
            assertEquals(1, reads)
        }
    }

    @Test
    fun `an interrupted edge drag neither persists nor triggers a tap`() {
        val widthPx = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
        button.performTouchInput {
            down(center)
            moveBy(Offset(-widthPx, 0f))
            cancel()
        }
        compose.runOnIdle {
            assertTrue(writes.isEmpty())
            assertEquals(centerPosition, rewards.position.value)
            assertEquals(1, reads)
        }
    }

    @Test
    fun `dragging does not tap and each edge can be tucked and restored without a request`() {
        button.performTouchInput { swipe(center, center + Offset(width * 0.4f, -height * 2f)) }
        compose.runOnIdle {
            val moved = writes.single()
            assertTrue(moved.x > 0.5f && moved.y < 0.5f && !moved.collapsed)
            assertEquals(0, scroll.value)
        }
        val widthPx = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
        for (side in listOf(0f, 1f)) {
            val distance = if (side == 0f) -widthPx else widthPx
            button.performTouchInput { swipe(center, center + Offset(distance, 0f)) }
            val tucked = compose.runOnIdle {
                val saved = writes.last()
                assertTrue(saved.collapsed)
                assertEquals(side, saved.x)
                page.intValue++
                saved
            }
            button.performTouchInput { click() }
            compose.runOnIdle { assertEquals(tucked.copy(collapsed = false), writes.last()) }
        }
        compose.runOnIdle {
            assertEquals(5, writes.size)
            assertEquals(1, reads)
        }
    }
}
