package com.app.ralaunch.ui.screen.sponsor

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ralaunch.R
import com.app.ralaunch.models.Sponsor
import com.app.ralaunch.models.SponsorRepository
import com.app.ralaunch.models.SponsorTier
import com.app.ralaunch.utils.fetchSponsors
import com.app.ralaunch.utils.isChinese
import kotlinx.coroutines.delay
import nl.dionsegijn.konfetti.core.Angle
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.Spread
import nl.dionsegijn.konfetti.core.emitter.Emitter
import nl.dionsegijn.konfetti.core.models.Shape
import nl.dionsegijn.konfetti.core.models.Size
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.compose.OnParticleSystemUpdateListener
import nl.dionsegijn.konfetti.core.PartySystem
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * 赞助商星空墙页面 - Compose 版本
 * 横屏沉浸式体验，使用 Konfetti 实现星空效果
 */
@Composable
fun SponsorsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var result by remember { mutableStateOf<Result<SponsorRepository>?>(null) }
    val effects = remember { mutableStateListOf<ParticleBurst>() }

    var selectedSponsor by remember { mutableStateOf<Sponsor?>(null) }

    selectedSponsor?.let { sponsor ->
        AlertDialog(
            onDismissRequest = { selectedSponsor = null },
            title = { Text(sponsor.name) },
            text = {
                Text(
                    text = sponsorMessage(context, sponsor),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    selectedSponsor = null
                    openUrl(context, sponsor.website)
                }) { Text(stringResource(R.string.view)) }
            },
            dismissButton = {
                TextButton(onClick = { selectedSponsor = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 星空背景
        StarfieldBackground()
        
        // 主内容
        Box(modifier = Modifier.fillMaxSize()) {
            val repository = result?.getOrNull()
            when {
                result == null -> {
                    LoadingState()
                    LaunchedEffect(Unit) { result = fetchSponsors(context) }
                }
                repository == null || repository.sponsors.isEmpty() -> {
                    val message = if (repository == null) {
                        stringResource(R.string.sponsors_error) + "\n" + result?.exceptionOrNull()?.message.orEmpty()
                    } else {
                        stringResource(R.string.sponsors_empty)
                    }
                    ErrorState(message = message, onRetry = { result = null })
                }
                else -> {
                    LaunchedEffect(Unit) {
                        delay(800)
                        effects += ParticleBurst(entranceCelebration())
                    }
                    SponsorWall(
                        sponsors = repository.sponsors,
                        tiers = repository.tiers,
                        onSponsorClick = { sponsor ->
                            if (sponsor.website.isBlank()) {
                                Toast.makeText(context, sponsorMessage(context, sponsor), Toast.LENGTH_SHORT).show()
                            } else {
                                selectedSponsor = sponsor
                            }
                        },
                        onHighTierClick = { tier, position ->
                            effects += ParticleBurst(tierCelebration(tier, position))
                        }
                    )
                }
            }

            SponsorsTopBar(
                onBack = onBack,
                onSponsor = {
                    effects += ParticleBurst(celebration())
                    openSponsorPage(context)
                }
            )

            Text(
                text = stringResource(R.string.sponsors_tip_gesture),
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.3f))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        ParticleOverlay(effects)
    }
}

@Composable
private fun SponsorsTopBar(
    onBack: () -> Unit,
    onSponsor: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.8f),
                        Color.Transparent
                    )
                )
            )
            .padding(top = 32.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
    ) {
        // 返回按钮
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = Color.White
            )
        }
        
        // 标题
        Text(
            text = stringResource(R.string.sponsors_wall_title),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center)
        )
        
        // 赞助按钮
        IconButton(
            onClick = onSponsor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = stringResource(R.string.become_sponsor),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun StarfieldBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "starfield")
    val twinkleAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkle"
    )
    
    val stars = remember {
        List(100) {
            Star(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                size = Random.nextFloat() * 2f + 1f,
                alpha = Random.nextFloat() * 0.5f + 0.5f
            )
        }
    }
    
    Canvas(modifier = Modifier.fillMaxSize()) {
        stars.forEachIndexed { index, star ->
            val alpha = if (index % 5 == 0) twinkleAlpha * star.alpha else star.alpha
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = star.size,
                center = Offset(star.x * size.width, star.y * size.height)
            )
        }
    }
}

private data class Star(val x: Float, val y: Float, val size: Float, val alpha: Float)

@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.sponsors_loading),
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f))
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = message,
                color = Color.White,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.retry))
            }
        }
    }
}

// 每批粒子有独立的生命周期，重复点击不会重启正在播放的效果。
private class ParticleBurst(val parties: List<Party>)

@Composable
private fun ParticleOverlay(effects: MutableList<ParticleBurst>) {
    LaunchedEffect(effects) {
        effects += ParticleBurst(initialStars())
        while (true) {
            delay(400)
            effects += ParticleBurst(twinkle())
        }
    }
    LaunchedEffect(effects) {
        while (true) {
            delay(Random.nextLong(10000, 20000))
            effects += ParticleBurst(meteor())
        }
    }
    effects.forEach { burst ->
        key(burst) {
            val listener = remember {
                object : OnParticleSystemUpdateListener {
                    override fun onParticleSystemEnded(system: PartySystem, activeSystems: Int) {
                        if (activeSystems == 0) effects.remove(burst)
                    }
                }
            }
            KonfettiView(Modifier.fillMaxSize(), burst.parties, listener)
        }
    }
}

private fun initialStars(): List<Party> = buildList {
    val starColors = listOf(0xFFFFFFFF.toInt(), 0xFFE8E8FF.toInt(), 0xFFFFF8E8.toInt())
    repeat(80) {
        add(
            Party(
                speed = 0f,
                maxSpeed = 0f,
                damping = 1f,
                colors = starColors,
                shapes = listOf(Shape.Circle),
                size = listOf(Size(1), Size(2), Size(3)),
                timeToLive = 30000L,
                fadeOutEnabled = false,
                position = Position.Relative(Random.nextDouble(), Random.nextDouble() * 0.95),
                emitter = Emitter(duration = 50, TimeUnit.MILLISECONDS).max(1)
            )
        )
    }
}

private fun twinkle(): List<Party> = buildList {
    val twinkleColors = listOf(0xFFFFFFFF.toInt(), 0xFFFFFF99.toInt(), 0xFFCCCCFF.toInt())
    repeat(Random.nextInt(2, 4)) {
        add(
            Party(
                speed = 0f,
                maxSpeed = 0f,
                damping = 1f,
                colors = twinkleColors,
                shapes = listOf(Shape.Circle),
                size = listOf(Size(3), Size(4), Size(5)),
                timeToLive = 800L,
                fadeOutEnabled = true,
                position = Position.Relative(Random.nextDouble(), Random.nextDouble() * 0.9),
                emitter = Emitter(duration = 50, TimeUnit.MILLISECONDS).max(1)
            )
        )
    }
}

private fun meteor(): List<Party> = buildList {
    add(
        Party(
            angle = 135,
            spread = 5,
            speed = 80f,
            maxSpeed = 120f,
            damping = 0.95f,
            colors = listOf(0xFFFFFFFF.toInt(), 0xFFFFD700.toInt(), 0xFF87CEEB.toInt()),
            shapes = listOf(Shape.Circle),
            size = listOf(Size(3), Size(4), Size(5)),
            timeToLive = 1500L,
            fadeOutEnabled = true,
            position = Position.Relative(Random.nextDouble() * 0.6 + 0.2, 0.0),
            emitter = Emitter(duration = 150, TimeUnit.MILLISECONDS).max(15)
        )
    )
}

private fun entranceCelebration(): List<Party> = buildList {
    val colors = listOf(
        0xFFFFD700.toInt(), 0xFFFF6B9D.toInt(), 0xFF4ECDC4.toInt(),
        0xFFB48DEF.toInt(), 0xFFFFE66D.toInt(), 0xFFFFFFFF.toInt()
    )
    
    // 左侧
    add(
        Party(
            angle = Angle.RIGHT - 30,
            spread = Spread.SMALL,
            speed = 40f,
            maxSpeed = 70f,
            damping = 0.9f,
            colors = colors,
            position = Position.Relative(0.0, 0.4),
            emitter = Emitter(duration = 2, TimeUnit.SECONDS).perSecond(35)
        )
    )
    
    // 右侧
    add(
        Party(
            angle = Angle.LEFT + 30,
            spread = Spread.SMALL,
            speed = 40f,
            maxSpeed = 70f,
            damping = 0.9f,
            colors = colors,
            position = Position.Relative(1.0, 0.4),
            emitter = Emitter(duration = 2, TimeUnit.SECONDS).perSecond(35)
        )
    )
    
    // 顶部
    add(
        Party(
            angle = Angle.BOTTOM,
            spread = 90,
            speed = 0f,
            maxSpeed = 30f,
            damping = 0.9f,
            colors = colors,
            position = Position.Relative(0.5, 0.0),
            emitter = Emitter(duration = 2500, TimeUnit.MILLISECONDS).perSecond(25)
        )
    )
}

private fun celebration(): List<Party> = buildList {
    val colors = listOf(
        0xFFFF6B9D.toInt(), 0xFFFFD700.toInt(), 
        0xFF4ECDC4.toInt(), 0xFFB48DEF.toInt()
    )
    
    add(
        Party(
            speed = 0f,
            maxSpeed = 50f,
            damping = 0.9f,
            spread = 360,
            colors = colors,
            position = Position.Relative(0.9, 0.08),
            emitter = Emitter(duration = 100, TimeUnit.MILLISECONDS).max(80)
        )
    )
}

private fun tierCelebration(tier: SponsorTier, position: Offset): List<Party> = buildList {
    val color = try {
        AndroidColor.parseColor(tier.color)
    } catch (_: Exception) {
        AndroidColor.WHITE
    }
    
    val colors = listOf(color, AndroidColor.WHITE, 0xFFFFD700.toInt())
    val xRatio = position.x.toDouble().coerceIn(0.05, 0.95)
    val yRatio = position.y.toDouble().coerceIn(0.05, 0.95)
    
    when {
        tier.order >= 100 -> {
            add(
                Party(
                    speed = 0f,
                    maxSpeed = 70f,
                    damping = 0.9f,
                    spread = 360,
                    colors = colors,
                    size = listOf(Size(4), Size(6), Size(8)),
                    position = Position.Relative(xRatio, yRatio),
                    emitter = Emitter(duration = 200, TimeUnit.MILLISECONDS).max(150)
                )
            )
        }
        tier.order >= 80 -> {
            add(
                Party(
                    speed = 0f,
                    maxSpeed = 55f,
                    damping = 0.9f,
                    spread = 360,
                    colors = colors,
                    size = listOf(Size(3), Size(5), Size(7)),
                    position = Position.Relative(xRatio, yRatio),
                    emitter = Emitter(duration = 150, TimeUnit.MILLISECONDS).max(100)
                )
            )
        }
        tier.order >= 60 -> {
            add(
                Party(
                    speed = 0f,
                    maxSpeed = 45f,
                    damping = 0.9f,
                    spread = 360,
                    colors = colors,
                    size = listOf(Size(3), Size(4)),
                    position = Position.Relative(xRatio, yRatio),
                    emitter = Emitter(duration = 100, TimeUnit.MILLISECONDS).max(60)
                )
            )
        }

    }
}

private fun sponsorMessage(context: android.content.Context, sponsor: Sponsor) = buildString {
    append(sponsor.name)
    if (sponsor.bio.isNotEmpty()) append("\n\n").append(sponsor.bio)
    if (sponsor.joinDate.isNotEmpty()) {
        append("\n\n").append(context.getString(R.string.sponsors_join_date_format, sponsor.joinDate))
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.error_open_browser, Toast.LENGTH_SHORT).show()
    }
}

private fun openSponsorPage(context: android.content.Context) {
    val url = if (isChinese(context)) {
        "https://afdian.com/a/RotatingartLauncher"
    } else {
        "https://www.patreon.com/c/RotatingArtLauncher"
    }
    openUrl(context, url)
}
