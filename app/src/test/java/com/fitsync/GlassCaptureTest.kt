package com.fitsync

import com.fitsync.ui.components.GlassCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 悬浮玻璃栏「真采样」的策略不变量。
 *
 * 这条链路的坑很隐蔽：backdrop 本身建得好好的，但只要在采样源底部盖一层
 * 纯色（旧版 140dp），悬浮胶囊栏就采不到任何内容，玻璃退化成灰塑料。
 * 这里把「采样源必须完整」钉成纯逻辑断言，避免以后又为了避免下拉刷新
 * 时玻璃变色而把遮罩加回来。
 */
class GlassCaptureTest {

    @Test
    fun `设备支持 RuntimeShader 时建立 backdrop 且真采样`() {
        val policy = GlassCapture.resolve(shaderSupported = true)

        assertTrue(policy.captureBackdrop)
        assertEquals(0f, policy.bottomMaskPx, 0f)
        assertTrue(policy.samplesRealContent)
    }

    @Test
    fun `低版本不建立 backdrop 交给降级样式`() {
        val policy = GlassCapture.resolve(shaderSupported = false)

        assertFalse(policy.captureBackdrop)
    }

    @Test
    fun `明确不需要特效时即便设备支持也不录制`() {
        val policy = GlassCapture.resolve(
            shaderSupported = true,
            captureForEffects = false,
        )

        assertFalse(policy.captureBackdrop)
    }

    @Test
    fun `真采样无视外部请求的遮盖高度`() {
        assertEquals(0f, GlassCapture.bottomMaskPx(true, 0f), 0f)
        assertEquals(0f, GlassCapture.bottomMaskPx(true, 420f), 0f)
        assertEquals(0f, GlassCapture.bottomMaskPx(true, 10_000f), 0f)
    }

    @Test
    fun `关掉真采样才按请求值遮盖且负值归零`() {
        assertEquals(420f, GlassCapture.bottomMaskPx(false, 420f), 0f)
        assertEquals(0f, GlassCapture.bottomMaskPx(false, -1f), 0f)
    }

    @Test
    fun `旧版 140dp 纯色会盖满悬浮栏导致假采样`() {
        // density = 3：视口 800dp=2400px，悬浮栏高约 100dp=300px，
        // 栏顶 y = 2100px；旧遮罩 140dp=420px 比栏还高，整块采样区全是纯色。
        val viewportHeightPx = 2400f
        val barHeightPx = 300f
        val barTopPx = viewportHeightPx - barHeightPx
        val legacyMaskPx = 420f

        assertFalse(
            GlassCapture.samplesRealContent(legacyMaskPx, viewportHeightPx, barTopPx),
        )
    }

    @Test
    fun `去掉遮罩后悬浮栏能采到真实内容`() {
        val viewportHeightPx = 2400f
        val barHeightPx = 300f
        val barTopPx = viewportHeightPx - barHeightPx

        assertTrue(
            GlassCapture.samplesRealContent(0f, viewportHeightPx, barTopPx),
        )
        // 只盖住远小于栏高的一小条，栏的上沿仍能采到内容
        assertTrue(
            GlassCapture.samplesRealContent(60f, viewportHeightPx, barTopPx),
        )
    }

    @Test
    fun `栏完全在视口外时视为采不到内容`() {
        // barTopPx > 视口高度，栏在屏幕下方，采样区高度为 0
        assertFalse(GlassCapture.samplesRealContent(0f, 2400f, 2500f))
    }

    @Test
    fun `主流程常量恒为真采样`() {
        assertTrue(GlassCapture.REAL_CONTENT)
    }
}
