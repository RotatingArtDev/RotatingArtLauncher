package com.app.ralaunch.ui.screen.sponsor

import android.graphics.*
import android.view.animation.OvershootInterpolator
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.transform.CircleCropTransformation
import com.app.ralaunch.R
import com.app.ralaunch.models.Sponsor
import com.app.ralaunch.models.SponsorTier
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.*

internal data class WallTransform(val pan: Offset = Offset.Zero, val zoom: Float = 1f) {
    fun toScreen(point: Offset) = point * zoom + pan
    fun toWorld(point: Offset) = (point - pan) / zoom

    // 坐标以画布中心为原点，缩放时保持两指焦点下的节点不动。
    fun transform(focus: Offset, drag: Offset, factor: Float): WallTransform {
        val next = (zoom * factor).coerceIn(0.3f, 4f)
        return WallTransform(focus + drag - toWorld(focus) * next, next)
    }
}

@Composable
internal fun SponsorWall(
    sponsors: List<Sponsor>,
    tiers: List<SponsorTier>,
    onSponsorClick: (Sponsor) -> Unit,
    onHighTierClick: (SponsorTier, Offset) -> Unit
) {
    val context = LocalContext.current
    val wall = remember(context, sponsors, tiers) {
        SponsorScene(sponsors, tiers, context.getDrawable(R.drawable.ic_person)?.toBitmap(100, 100))
    }
    DisposableEffect(wall) {
        val requests = wall.nodes.mapNotNull { node ->
            if (node.sponsor.avatarUrl.isBlank()) return@mapNotNull null
            val request = ImageRequest.Builder(context)
                .data(node.sponsor.avatarUrl)
                .size((node.baseSize * 2.5f).toInt())
                .transformations(CircleCropTransformation())
                .target { node.avatar = it.toBitmap() }
                .build()
            context.imageLoader.enqueue(request)
        }
        onDispose { requests.forEach { it.dispose() } }
    }

    var seconds by remember(wall) { mutableFloatStateOf(0f) }
    LaunchedEffect(wall) {
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) {
            withInfiniteAnimationFrameMillis { seconds = (it - start) / 1000f }
        }
    }
    val scope = rememberCoroutineScope()
    var homeZoom by remember(wall) { mutableFloatStateOf(1f) }
    var transform by remember(wall) { mutableStateOf(WallTransform()) }
    var motion by remember { mutableStateOf<Job?>(null) }
    val select by rememberUpdatedState(onSponsorClick)
    val celebrate by rememberUpdatedState(onHighTierClick)
    Canvas(
        Modifier.fillMaxSize()
            .onSizeChanged { size ->
                motion?.cancel()
                // 以画布中心为原点，初始视野和双击复位都适配可用区域。
                val halfWidth = wall.nodes.maxOfOrNull { abs(it.x) + it.baseSize } ?: 1f
                val halfHeight = wall.nodes.maxOfOrNull { abs(it.y) + it.baseSize } ?: 1f
                homeZoom = min(size.width / (2 * halfWidth), size.height / (2 * halfHeight))
                    .coerceIn(0.3f, 1f)
                transform = WallTransform(zoom = homeZoom)
            }
            .pointerInput(wall) {
                detectTapGestures(
                    onDoubleTap = {
                        motion?.cancel()
                        val start = transform
                        motion = scope.launch {
                            animate(1f, 0f, animationSpec = tween(500)) { fraction, _ ->
                                transform = WallTransform(
                                    start.pan * fraction,
                                    homeZoom + (start.zoom - homeZoom) * fraction
                                )
                            }
                        }
                    },
                    onTap = { tap ->
                        val center = size.center.toOffset()
                        val point = transform.toWorld(tap - center)
                        val node = wall.nodes.minByOrNull {
                            (it.position - point).getDistance() - it.baseSize / 2f
                        } ?: return@detectTapGestures
                        val margin = viewConfiguration.touchSlop / transform.zoom
                        if ((node.position - point).getDistance() > node.baseSize / 2f + margin) {
                            return@detectTapGestures
                        }
                        node.clickedAt = seconds
                        select(node.sponsor)
                        val tier = node.tier
                        if (tier != null && tier.order >= 60) {
                            val pos = center + transform.toScreen(node.position)
                            celebrate(tier, Offset(pos.x / size.width, pos.y / size.height))
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    motion?.cancel()
                    val velocity = VelocityTracker()
                    velocity.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var multiTouch = false
                    do {
                        val event = awaitPointerEvent()
                        val first = event.changes.first()
                        if (event.changes.size > 1) multiTouch = true
                        if (!multiTouch) velocity.addPosition(first.uptimeMillis, first.position)
                        if (multiTouch || (first.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                        }
                        if (dragging && event.changes.any { it.pressed && it.previousPressed }) {
                            val focus = event.calculateCentroid(useCurrent = false) - size.center.toOffset()
                            transform = transform.transform(focus, event.calculatePan(), event.calculateZoom())
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (dragging && !multiTouch) {
                        val speed = velocity.calculateVelocity()
                        val travel = Offset(speed.x, speed.y) * 0.05f
                        val start = transform
                        motion = scope.launch {
                            animate(0f, 1f, animationSpec = tween(500)) { fraction, _ ->
                                transform = start.copy(pan = start.pan + travel * fraction)
                            }
                        }
                    }
                }
            }
    ) {
        val origin = center + transform.pan
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save()
        canvas.translate(origin.x, origin.y)
        canvas.scale(transform.zoom, transform.zoom)
        wall.draw(canvas, seconds)
        canvas.restore()
    }
}

private class SponsorNode(
    val sponsor: Sponsor,
    val tier: SponsorTier?,
    val position: Offset,
    val baseSize: Float,
    val color: Int
) {
    val x get() = position.x
    val y get() = position.y
    val tierOrder = tier?.order ?: 0
    var avatar by mutableStateOf<Bitmap?>(null)
    var clickedAt = -1f
}

private class SponsorScene(sponsors: List<Sponsor>, tiers: List<SponsorTier>, private val defaultAvatar: Bitmap?) {
    private val tierMap = tiers.associateBy { it.id }
    val nodes = sponsors.sortedByDescending { tierMap[it.tier]?.order ?: 0 }.mapIndexed { index, sponsor ->
        createSponsorNode(sponsor, tierMap[sponsor.tier], index)
    }
    private val entry = OvershootInterpolator(0.8f)
    private var animationTime = 0f
    private var entryAnimationProgress = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private fun createSponsorNode(
        sponsor: Sponsor,
        tier: SponsorTier?,
        index: Int
    ): SponsorNode {
        val tierOrder = tier?.order ?: 0

        // 根据级别确定大小 - 高级别显著更大
        val baseSize = when {
            tierOrder >= 100 -> 160f  // 银河守护者
            tierOrder >= 80 -> 120f   // 星空探索家
            tierOrder >= 60 -> 90f    // 极致合伙人
            tierOrder >= 40 -> 65f    // 星光先锋
            else -> 45f               // 爱心维护员
        }

        val color = try {
            Color.parseColor(tier?.color ?: "#FFFFFF")
        } catch (e: Exception) {
            Color.WHITE
        }

        val position = calculatePosition(index, tierOrder)

        return SponsorNode(
            sponsor = sponsor,
            tier = tier,
            position = position,
            baseSize = baseSize,
            color = color
        )
    }

    private fun calculatePosition(index: Int, tierOrder: Int): Offset {
        val goldenAngle = 137.508f * (Math.PI / 180f)
        val angle = index * goldenAngle

        // 高级别在内圈，低级别在外圈
        val tierBasedRadius = when {
            tierOrder >= 100 -> 50f + kotlin.random.Random.nextFloat() * 150f
            tierOrder >= 80 -> 200f + kotlin.random.Random.nextFloat() * 200f
            tierOrder >= 60 -> 400f + kotlin.random.Random.nextFloat() * 200f
            tierOrder >= 40 -> 600f + kotlin.random.Random.nextFloat() * 300f
            else -> 800f + kotlin.random.Random.nextFloat() * 400f
        }

        val x = (cos(angle) * tierBasedRadius).toFloat()
        val y = (sin(angle) * tierBasedRadius).toFloat()

        return Offset(x, y)
    }

    fun draw(canvas: Canvas, seconds: Float) {
        animationTime = seconds
        entryAnimationProgress = entry.getInterpolation((seconds / 1.5f).coerceAtMost(1f))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f
        for (line in lines) {
            paint.color = line.from.color
            paint.alpha = (line.alpha * entryAnimationProgress).toInt()
            canvas.drawLine(line.from.x, line.from.y, line.to.x, line.to.y, paint)
        }
        for (index in nodes.indices.reversed()) {
            val progress = calculateNodeEntryProgress(index)
            if (progress > 0f) drawSponsorNode(canvas, nodes[index], progress)
        }
    }

    private class Line(val from: SponsorNode, val to: SponsorNode, val alpha: Float)

    // 星座连线只随数据变化，不在每一帧重复计算距离。
    private val lines = buildList {
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val node1 = nodes[i]
                val node2 = nodes[j]

                if (abs(node1.tierOrder - node2.tierOrder) > 20) continue

                val distance = hypot(node1.x - node2.x, node1.y - node2.y)
                val maxDist = when {
                    node1.tierOrder >= 80 -> 300f
                    node1.tierOrder >= 60 -> 250f
                    else -> 200f
                }

                if (distance < maxDist) {
                    add(Line(node1, node2, (1f - distance / maxDist) * 50f))
                }
            }
        }
    }

    private fun calculateNodeEntryProgress(index: Int): Float {
        if (entryAnimationProgress >= 1f) return 1f
        val nodeDelay = index.toFloat() / nodes.size * 0.6f
        val nodeProgress = (entryAnimationProgress - nodeDelay) / 0.4f
        return nodeProgress.coerceIn(0f, 1f)
    }

    private fun drawSponsorNode(canvas: Canvas, node: SponsorNode, entryProgress: Float) {
        val click = ((animationTime - node.clickedAt) / 0.3f).coerceIn(0f, 1f)
        val animatedSize = node.baseSize * entryProgress * (1f + 0.15f * sin(PI.toFloat() * click))

        // 外层光晕
        drawOuterGlow(canvas, node, animatedSize)

        // 高级别动态光环位于头像后方
        if (node.tierOrder >= 40) {
            drawDynamicRing(canvas, node, animatedSize)
        }

        // 头像
        drawAvatar(canvas, node, animatedSize)

        // 最高级别皇冠
        if (node.tierOrder >= 100) {
            drawCrown(canvas, node, animatedSize)
        }

        // 名称保持在最上层，避免被装饰元素遮挡
        drawName(canvas, node, animatedSize, entryProgress)
    }

    private fun drawOuterGlow(canvas: Canvas, node: SponsorNode, size: Float) {
        val glowSize = size * when {
            node.tierOrder >= 100 -> 1.3f
            node.tierOrder >= 80 -> 1.1f
            node.tierOrder >= 60 -> 0.9f
            node.tierOrder >= 40 -> 0.75f
            else -> 0.55f
        }

        val glowAlpha = when {
            node.tierOrder >= 100 -> 200
            node.tierOrder >= 80 -> 160
            node.tierOrder >= 60 -> 120
            node.tierOrder >= 40 -> 80
            else -> 50
        }

        val pulse = 1f + 0.12f * sin(animationTime * 2.5f + node.y * 0.01f)

        val gradient = RadialGradient(
            node.x, node.y, glowSize * pulse,
            intArrayOf(
                Color.argb(glowAlpha, Color.red(node.color), Color.green(node.color), Color.blue(node.color)),
                Color.argb(glowAlpha / 3, Color.red(node.color), Color.green(node.color), Color.blue(node.color)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.shader = gradient
        paint.style = Paint.Style.FILL
        canvas.drawCircle(node.x, node.y, glowSize * pulse, paint)
        paint.shader = null
    }

    private fun drawAvatar(canvas: Canvas, node: SponsorNode, size: Float) {
        val avatar = node.avatar ?: defaultAvatar ?: return
        val avatarRadius = size / 2f
        val borderWidth = when {
            node.tierOrder >= 100 -> 5f
            node.tierOrder >= 80 -> 4f
            node.tierOrder >= 60 -> 3f
            else -> 2f
        }

        // 边框
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = borderWidth

        if (node.tierOrder >= 60) {
            val shift = (sin(animationTime * 2) + 1f) / 2f
            paint.color = blendColor(node.color, Color.WHITE, shift * 0.3f)
        } else {
            paint.color = node.color
        }
        canvas.drawCircle(node.x, node.y, avatarRadius + borderWidth, paint)

        // 头像
        val avatarRect = RectF(
            node.x - avatarRadius,
            node.y - avatarRadius,
            node.x + avatarRadius,
            node.y + avatarRadius
        )

        canvas.save()
        val clipPath = Path().apply {
            addCircle(node.x, node.y, avatarRadius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)
        canvas.drawBitmap(avatar, null, avatarRect, null)
        canvas.restore()
    }

    private fun drawName(canvas: Canvas, node: SponsorNode, size: Float, alpha: Float) {
        textPaint.textSize = when {
            node.tierOrder >= 100 -> 22f
            node.tierOrder >= 80 -> 18f
            node.tierOrder >= 60 -> 15f
            node.tierOrder >= 40 -> 13f
            else -> 11f
        }

        textPaint.color = Color.argb((255 * alpha).toInt(), 255, 255, 255)
        textPaint.setShadowLayer(6f, 0f, 2f, Color.argb((200 * alpha).toInt(), 0, 0, 0))

        val name = if (node.sponsor.name.length > 10 && node.tierOrder < 60) {
            node.sponsor.name.take(8) + "..."
        } else {
            node.sponsor.name
        }

        canvas.drawText(name, node.x, node.y + size / 2f + textPaint.textSize + 12f, textPaint)
        textPaint.clearShadowLayer()
    }

    private fun drawDynamicRing(canvas: Canvas, node: SponsorNode, size: Float) {
        val ringRadius = size / 2f + when {
            node.tierOrder >= 100 -> 20f
            node.tierOrder >= 80 -> 15f
            else -> 10f
        }

        ringPaint.strokeWidth = when {
            node.tierOrder >= 100 -> 3f
            node.tierOrder >= 80 -> 2.5f
            else -> 2f
        }

        val rotationSpeed = when {
            node.tierOrder >= 100 -> 50f
            node.tierOrder >= 80 -> 40f
            else -> 30f
        }

        val startAngle = (animationTime * rotationSpeed + node.x) % 360f
        val sweepAngle = when {
            node.tierOrder >= 100 -> 300f
            node.tierOrder >= 80 -> 240f
            else -> 180f
        }

        val gradient = SweepGradient(
            node.x, node.y,
            intArrayOf(Color.TRANSPARENT, node.color, Color.WHITE, node.color, Color.TRANSPARENT),
            floatArrayOf(0f, 0.2f, 0.5f, 0.8f, 1f)
        )
        ringPaint.shader = gradient

        canvas.save()
        canvas.rotate(startAngle, node.x, node.y)
        canvas.drawArc(
            node.x - ringRadius, node.y - ringRadius,
            node.x + ringRadius, node.y + ringRadius,
            0f, sweepAngle, false, ringPaint
        )
        canvas.restore()
        ringPaint.shader = null
    }

    private fun drawCrown(canvas: Canvas, node: SponsorNode, size: Float) {
        val crownY = node.y - size / 2f - 25f
        val crownSize = 15f

        paint.color = Color.parseColor("#FFD700")
        paint.style = Paint.Style.FILL

        val path = Path().apply {
            moveTo(node.x - crownSize, crownY + crownSize)
            lineTo(node.x - crownSize, crownY + crownSize * 0.4f)
            lineTo(node.x - crownSize * 0.5f, crownY + crownSize * 0.7f)
            lineTo(node.x, crownY)
            lineTo(node.x + crownSize * 0.5f, crownY + crownSize * 0.7f)
            lineTo(node.x + crownSize, crownY + crownSize * 0.4f)
            lineTo(node.x + crownSize, crownY + crownSize)
            close()
        }
        canvas.drawPath(path, paint)

        val shimmer = (sin(animationTime * 4) + 1f) / 2f
        paint.color = Color.argb((100 + 100 * shimmer).toInt(), 255, 215, 0)
        canvas.drawCircle(node.x, crownY + crownSize * 0.5f, crownSize * 0.3f, paint)
    }

    private fun blendColor(color1: Int, color2: Int, ratio: Float): Int {
        val r = (Color.red(color1) * (1 - ratio) + Color.red(color2) * ratio).toInt()
        val g = (Color.green(color1) * (1 - ratio) + Color.green(color2) * ratio).toInt()
        val b = (Color.blue(color1) * (1 - ratio) + Color.blue(color2) * ratio).toInt()
        return Color.rgb(r, g, b)
    }

}
