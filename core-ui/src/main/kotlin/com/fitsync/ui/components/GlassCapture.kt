package com.fitsync.ui.components

import androidx.compose.runtime.Immutable

/**
 * 液态玻璃的采样策略（纯逻辑，便于单测钉住不变量）。
 *
 * 历史背景：早期为了压住「下拉刷新时正文整体下移、悬浮栏颜色跟着跳变」，
 * [GlassHost] 会在 backdrop 底部 140dp 盖一层不透明纯色。但悬浮胶囊栏本身
 * 就位于底部约 100dp，整个采样区被纯色覆盖 —— 玻璃采到的永远是一块底色，
 * blur / lens / vibrancy 全在空转，看起来就是一块灰塑料，卡片从下面滚过
 * 也毫无反应。这就是「假采样」。
 *
 * 现在与 HyperIsland 的 `BarBlurHost` 对齐：`rememberLayerBackdrop` 只做
 * `drawRect(底色)` + `drawContent()`，卡片从玻璃下方滚过时能被真实采样、
 * 模糊与折射。下拉刷新的稳定性由 `HyperPage` 里 `isRefreshing` 刻意传 false
 * 保证（刷新头不做位移动画），不再靠涂掉采样源来换。
 */
object GlassCapture {

    /** 主流程恒为真采样。保留成常量，让「不再有纯色遮盖」可测、也留了回退口。 */
    const val REAL_CONTENT = true

    /**
     * 解析本页的采样策略。
     *
     * @param shaderSupported RuntimeShader 是否可用（API 33+）：不可用时整个
     *   backdrop 不建立，玻璃元素走半透明降级样式。
     * @param captureForEffects 是否为了特效而捕获背景。对齐 HyperIsland
     *   `BarBlurHost(captureForEffects)`：即便当前页没有可见的悬浮玻璃栏，
     *   顶栏的渐进模糊、预测式返回等特效仍需要 backdrop，所以默认为 true。
     */
    fun resolve(
        shaderSupported: Boolean,
        captureForEffects: Boolean = true,
    ): GlassCapturePolicy = GlassCapturePolicy(
        captureBackdrop = shaderSupported && captureForEffects,
        // 真采样：底部纯色遮盖高度恒为 0，采样源就是完整内容。
        bottomMaskPx = bottomMaskPx(REAL_CONTENT, 0f),
    )

    /**
     * backdrop 底部纯色遮盖高度（px）。
     *
     * 真采样时无视 [requestedPx] 恒返回 0；只有显式关掉真采样才退回请求值。
     * 负值一律归零，避免调用方传了负数画出负高度的矩形。
     */
    fun bottomMaskPx(realCapture: Boolean, requestedPx: Float): Float =
        if (realCapture) 0f else requestedPx.coerceAtLeast(0f)

    /**
     * 悬浮栏采样区里是否还剩下真实内容。
     *
     * [maskPx] 是底部纯色遮盖高度，[barTopPx] 是悬浮栏顶边在视口中的 y 坐标。
     * 只要遮盖高度小于栏高，栏的上沿就还能采到内容；旧实现的 140dp 纯色
     * 大于等于栏高，返回 false（假采样）；真采样 maskPx = 0 返回 true。
     */
    fun samplesRealContent(maskPx: Float, viewportHeightPx: Float, barTopPx: Float): Boolean {
        val barHeightPx = (viewportHeightPx - barTopPx).coerceAtLeast(0f)
        return maskPx < barHeightPx
    }
}

/** 一页采样策略的不可变结果，供 [GlassHost] 消费。 */
@Immutable
data class GlassCapturePolicy(
    val captureBackdrop: Boolean,
    val bottomMaskPx: Float,
) {
    /** 采样源是否包含真实内容（而非一整块纯色）。 */
    val samplesRealContent: Boolean get() = bottomMaskPx <= 0f
}
