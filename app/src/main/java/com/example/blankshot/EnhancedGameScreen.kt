package com.example.blankshot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.*
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
//  Palette  — matches reference screenshot exactly
// ─────────────────────────────────────────────────────────────────────────────
private val BgWarm           = Color(0xFFFDE8CE)   // warm cream-peach screen bg

// Board inner surface
private val FeltTop          = Color(0xFF9EE3BE)   // visible mint-green
private val FeltBottom       = Color(0xFF88CEEC)   // visible aqua-blue

// Board frame / border
private val FrameTeal        = Color(0xFF7DCFB6)   // the thick teal frame
private val FrameShadow      = Color(0xFF58B89E)   // left/bottom shadow of frame

// Hole colours
private val HoleDark         = Color(0xFF1A1035)   // very dark navy-purple centre
private val HoleMid          = Color(0xFF2A1B55)
private val HoleRingPurple   = Color(0xFF7C4DFF)   // neon purple ring
private val HoleRingBlue     = Color(0xFF3D5AFE)   // neon blue ring
private val HoleAuraBlue     = Color(0xFF5C7CFF)   // soft outer aura
private val HoleAuraPurple   = Color(0xFF9B6FFF)

// Ball colours
private val BallCore         = Color(0xFFEE2E04)   // deep orange-red
private val BallMid          = Color(0xFFFF5722)   // orange
private val BallLight        = Color(0xFFFF7D54)   // lighter face
private val BallSpec         = Color(0xFFFFFFFF)   // specular
private val BallShadow       = Color(0x44CC2200)

// Obstacle: translucent frosted lavender
private val GlassBase        = Color(0xAABD9EFF)   // 67% lavender
private val GlassDeep        = Color(0x999060E0)   // deeper bottom
private val GlassSheen       = Color(0xBBFFFFFF)   // top-left white sheen
private val GlassEdgeTint    = Color(0x33CCAAFF)

// HUD
private val HudCream         = Color(0xFFF2E2C8)
private val HudCreamDark     = Color(0xFFD9C1A0)
private val HudBlue          = Color(0xFFCCE8FF)
private val HudBlueDark      = Color(0xFFA4C8E8)
private val ScoreTextBrown   = Color(0xFF5A3A18)

// Reset
private val ResetSurface     = Color(0xFFB8E8D4)
private val ResetShadow      = Color(0xFF88C4AA)
private val ResetText        = Color(0xFF267A56)

// ─────────────────────────────────────────────────────────────────────────────
//  Game element sizes
// ─────────────────────────────────────────────────────────────────────────────
private const val OBSTACLE_SZ  = 150f
private const val OBS_CORNER   = 38f    // very rounded squircle

// ─────────────────────────────────────────────────────────────────────────────
//  Safe hole spawn
// ─────────────────────────────────────────────────────────────────────────────
private fun safeHolePos(canvas: Size, obs: Offset, ballStart: Offset): Offset {
    val margin = BORDER_THICKNESS + HOLE_RADIUS + 28f
    val minX   = margin
    val maxX   = canvas.width - margin
    val minY   = margin
    // ── Restrict to upper zone only (the area the user circled) ──────────────
    val maxY   = canvas.height * 0.42f
    val obsEx  = OBSTACLE_SZ / 2f + BALL_RADIUS + HOLE_RADIUS + 36f
    var p = Offset.Zero; var tries = 0
    do {
        p = Offset(
            Random.nextFloat() * (maxX - minX) + minX,
            Random.nextFloat() * (maxY - minY) + minY
        )
        val inObs = abs(p.x - obs.x) < obsEx && abs(p.y - obs.y) < obsEx
        if (!inObs) break
    } while (++tries < 200)
    return p
}

// ─────────────────────────────────────────────────────────────────────────────
//  Reusable HUD circle button
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun HudCircle(
    onClick: () -> Unit,
    bg: Color,
    shadow: Color,
    content: @Composable () -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        // Push-down shadow
        Box(Modifier.size(52.dp).offset(y = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(shadow))
        // Surface
        Box(Modifier.size(52.dp)
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.75f)))),
            contentAlignment = Alignment.Center
        ) { content() }
        IconButton(onClick, Modifier.size(52.dp)) {}
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Score pill
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun ScorePill(score: Int, scale: Float) {
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.height(52.dp).width(152.dp).offset(y = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(HudCreamDark))
        Box(Modifier.scale(scale).height(52.dp).width(152.dp)
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xFFFAF0DC), HudCream))),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⭐", fontSize = 22.sp)
                Text(score.toString(),
                    color = ScoreTextBrown, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  EnhancedGameScreen
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun EnhancedGameScreen() {

    // ── State ────────────────────────────────────────────────────────────────
    var ballPos      by remember { mutableStateOf(Offset.Zero) }
    var ballVelocity by remember { mutableStateOf(Offset.Zero) }
    var isDragging   by remember { mutableStateOf(false) }
    var dragStart    by remember { mutableStateOf(Offset.Zero) }
    var currentDrag  by remember { mutableStateOf(Offset.Zero) }
    var canvasSize   by remember { mutableStateOf(Size.Zero) }
    var score        by remember { mutableIntStateOf(0) }
    var initialized  by remember { mutableStateOf(false) }
    var holePos      by remember { mutableStateOf(Offset(200f, 200f)) }

    val obstaclePos by remember(canvasSize) {
        derivedStateOf {
            if (canvasSize == Size.Zero) Offset(540f, 960f)
            else Offset(canvasSize.width / 2f, canvasSize.height / 2f)
        }
    }
    val ballStart by remember(canvasSize) {
        derivedStateOf {
            if (canvasSize == Size.Zero) Offset(540f, 1700f)
            else Offset(canvasSize.width / 2f, canvasSize.height * 0.84f)
        }
    }

    // ── Animations ───────────────────────────────────────────────────────────
    val scoreAnim = remember { Animatable(1f) }
    val flashAnim = remember { Animatable(0f) }
    val scope     = rememberCoroutineScope()

    val pulseTrans = rememberInfiniteTransition(label = "pulse")
    val pulse by pulseTrans.animateFloat(0f, 1f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse")

    // ── Helpers ──────────────────────────────────────────────────────────────
    fun resetBall() {
        ballPos = ballStart; ballVelocity = Offset.Zero
        isDragging = false;  dragStart = Offset.Zero; currentDrag = Offset.Zero
    }

    LaunchedEffect(canvasSize) {
        if (canvasSize == Size.Zero || initialized) return@LaunchedEffect
        initialized = true
        resetBall()
        holePos = safeHolePos(canvasSize, obstaclePos, ballStart)
    }

    // ── Physics ──────────────────────────────────────────────────────────────
    LaunchedEffect(canvasSize) {
        if (canvasSize == Size.Zero) return@LaunchedEffect
        while (isActive) {
            withFrameNanos {
                if (ballVelocity.getDistance() > MIN_VELOCITY) {
                    var vel = ballVelocity
                    var p   = ballPos + vel
                    val b   = BORDER_THICKNESS
                    val r   = BALL_RADIUS

                    // Walls
                    if (p.x < b + r)                       { p = p.copy(x = b + r);                        vel = vel.copy(x =  abs(vel.x) * 0.82f) }
                    else if (p.x > canvasSize.width - b - r) { p = p.copy(x = canvasSize.width - b - r);   vel = vel.copy(x = -abs(vel.x) * 0.82f) }
                    if (p.y < b + r)                        { p = p.copy(y = b + r);                       vel = vel.copy(y =  abs(vel.y) * 0.82f) }
                    else if (p.y > canvasSize.height - b - r){ p = p.copy(y = canvasSize.height - b - r);  vel = vel.copy(y = -abs(vel.y) * 0.82f) }

                    // AABB obstacle + position correction
                    val half = OBSTACLE_SZ / 2f
                    val obs  = Rect(obstaclePos.x - half, obstaclePos.y - half,
                                    obstaclePos.x + half, obstaclePos.y + half)
                    if (isBallCollidingWithRect(p, r, obs)) {
                        val oL = p.x + r - obs.left;  val oR = obs.right  - (p.x - r)
                        val oT = p.y + r - obs.top;   val oB = obs.bottom - (p.y - r)
                        if (min(oL, oR) < min(oT, oB)) {
                            if (oL < oR) { p = p.copy(x = obs.left  - r - 1f); vel = vel.copy(x = -abs(vel.x) * 0.88f) }
                            else         { p = p.copy(x = obs.right + r + 1f); vel = vel.copy(x =  abs(vel.x) * 0.88f) }
                        } else {
                            if (oT < oB) { p = p.copy(y = obs.top    - r - 1f); vel = vel.copy(y = -abs(vel.y) * 0.88f) }
                            else         { p = p.copy(y = obs.bottom + r + 1f); vel = vel.copy(y =  abs(vel.y) * 0.88f) }
                        }
                    }

                    // Hole
                    if ((p - holePos).getDistance() < HOLE_RADIUS * 0.65f) {
                        score++; resetBall()
                        holePos = safeHolePos(canvasSize, obstaclePos, ballStart)
                        scope.launch { flashAnim.snapTo(1f); flashAnim.animateTo(0f, tween(500)) }
                        scope.launch { scoreAnim.animateTo(1.38f, tween(90)); scoreAnim.animateTo(1f, tween(200)) }
                        return@withFrameNanos
                    }

                    ballPos = p; ballVelocity = vel * FRICTION
                } else { ballVelocity = Offset.Zero }
            }
        }
    }

    // ─── UI Tree ──────────────────────────────────────────────────────────────
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFEEEDA), BgWarm, Color(0xFFFDE0C0))))
    ) {

        // ── Game Board: shadow → teal frame → inner surface ──────────────────
        Box(
            Modifier.fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 84.dp)
        ) {

            // 1. Deep offset shadow (bottom-left, dark teal)
            Box(
                Modifier
                    .fillMaxSize()
                    .offset(x = (-4).dp, y = 10.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(FrameShadow.copy(alpha = 0.7f))
            )
            // 2. Teal frame — this IS the visible border
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(32.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF9AD8C4),  // top-left lighter teal
                                FrameTeal,
                                FrameShadow        // bottom-right darker
                            ),
                            start = Offset(0f, 0f),
                            end   = Offset(1000f, 2000f)
                        )
                    )
                    .padding(14.dp)  // ← border thickness
            ) {
                // 3. Inner rounded game surface
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(FeltTop, FeltBottom)
                            )
                        )
                ) {
                    // Inner top-left radial sheen
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Color(0x55FFFFFF), Color.Transparent),
                                    center = Offset(200f, 300f),
                                    radius = 700f
                                )
                            )
                    )

                    // ── Canvas: game elements ──────────────────────────────
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { off ->
                                        if ((off - ballPos).getDistance() < BALL_RADIUS * 5f
                                            && ballVelocity == Offset.Zero) {
                                            isDragging = true; dragStart = off; currentDrag = off
                                        }
                                    },
                                    onDrag    = { _, da -> if (isDragging) currentDrag += da },
                                    onDragEnd = {
                                        if (isDragging) {
                                            val dv = currentDrag - dragStart
                                            val lim = if (dv.getDistance() > MAX_DRAG_DISTANCE)
                                                dv / dv.getDistance() * MAX_DRAG_DISTANCE else dv
                                            ballVelocity = lim * -LAUNCH_POWER_MULTIPLIER
                                            isDragging   = false
                                        }
                                    }
                                )
                            }
                    ) {
                        if (canvasSize == Size.Zero) canvasSize = size
                        val w = size.width; val h = size.height

                        // ── Hole ──────────────────────────────────────────────
                        val flash = flashAnim.value
                        val auraR = HOLE_RADIUS * (2.6f + pulse * 0.8f + flash * 1.5f)

                        // Outermost soft aura (large & diffuse)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HoleAuraPurple.copy(alpha = 0.22f + flash * 0.2f),
                                    HoleAuraBlue.copy(alpha  = 0.10f + flash * 0.1f),
                                    Color.Transparent
                                ),
                                center = holePos, radius = auraR
                            ),
                            radius = auraR, center = holePos
                        )
                        // Medium ring glow (purple)
                        drawCircle(
                            color  = HoleRingPurple.copy(alpha = 0.35f + pulse * 0.2f + flash * 0.2f),
                            radius = HOLE_RADIUS * 1.85f, center = holePos
                        )
                        // Inner ring glow (blue)
                        drawCircle(
                            color  = HoleRingBlue.copy(alpha = 0.45f + pulse * 0.2f + flash * 0.2f),
                            radius = HOLE_RADIUS * 1.35f, center = holePos
                        )
                        // Crisp neon outer stroke (purple)
                        drawCircle(
                            color  = HoleRingPurple.copy(alpha = 0.75f + pulse * 0.15f),
                            radius = HOLE_RADIUS + 7f, center = holePos,
                            style  = Stroke(width = 4f)
                        )
                        // Crisp neon inner stroke (blue)
                        drawCircle(
                            color  = HoleRingBlue.copy(alpha = 0.80f + pulse * 0.1f),
                            radius = HOLE_RADIUS + 2f, center = holePos,
                            style  = Stroke(width = 3f)
                        )
                        // Dark centre fill
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(HoleDark, HoleMid),
                                center = holePos - Offset(HOLE_RADIUS * 0.3f, HOLE_RADIUS * 0.3f),
                                radius = HOLE_RADIUS
                            ),
                            radius = HOLE_RADIUS, center = holePos
                        )
                        // Tiny inner blue glint
                        drawCircle(
                            color  = HoleRingBlue.copy(alpha = 0.25f),
                            radius = HOLE_RADIUS * 0.42f,
                            center = holePos - Offset(HOLE_RADIUS * 0.28f, HOLE_RADIUS * 0.28f)
                        )

                        // ── Obstacle: frosted glass lavender square ───────────
                        val oX = obstaclePos.x; val oY = obstaclePos.y
                        val oH = OBSTACLE_SZ / 2f
                        val oL = oX - oH; val oT = oY - oH; val cr = CornerRadius(OBS_CORNER)
                        val oSz = Size(OBSTACLE_SZ, OBSTACLE_SZ)

                        // Drop shadow
                        drawRoundRect(Color(0x28000000), Offset(oL + 8f, oT + 10f), oSz, cr)
                        // Dark bottom face (depth)
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(GlassDeep, Color(0xFF7050CC)),
                                Offset(oL, oY), Offset(oL, oY + oH + 8f)
                            ),
                            topLeft = Offset(oL + 2f, oT + 8f), size = oSz, cornerRadius = cr
                        )
                        // Main glass face
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(GlassBase, GlassDeep),
                                Offset(oL, oT), Offset(oX + oH, oY + oH)
                            ),
                            topLeft = Offset(oL, oT), size = oSz, cornerRadius = cr
                        )
                        // Top-left white sheen
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(GlassSheen.copy(alpha = 0.6f), Color.Transparent),
                                Offset(oL, oT), Offset(oX, oY)
                            ),
                            topLeft = Offset(oL, oT), size = oSz, cornerRadius = cr
                        )
                        // Glass edge tint
                        drawRoundRect(
                            color  = GlassEdgeTint,
                            topLeft = Offset(oL, oT), size = oSz, cornerRadius = cr,
                            style  = Stroke(width = 2f)
                        )

                        // ── Trajectory dots ───────────────────────────────────
                        if (isDragging) {
                            val dv = currentDrag - dragStart
                            val dist = min(dv.getDistance(), MAX_DRAG_DISTANCE)
                            if (dist > 20f) {
                                val nd = -dv / dv.getDistance()
                                for (i in 1..14) {
                                    val t = i / 14f
                                    drawCircle(
                                        color  = Color.White.copy(alpha = (1f - t * 0.90f).coerceIn(0f, 1f)),
                                        radius = (7f - t * 4.5f).coerceAtLeast(1.5f),
                                        center = ballPos + nd * (i * dist / 3.5f)
                                    )
                                }
                            }
                        }

                        // ── Ball: glossy orange sphere ────────────────────────
                        val ss = Offset(5f, 7f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(BallShadow, Color.Transparent),
                                ballPos + ss, BALL_RADIUS * 1.45f
                            ),
                            radius = BALL_RADIUS * 1.45f, center = ballPos + ss
                        )
                        // Base sphere
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(BallCore, BallMid, BallMid),
                                ballPos + Offset(BALL_RADIUS * 0.25f, BALL_RADIUS * 0.3f),
                                BALL_RADIUS * 1.1f
                            ),
                            radius = BALL_RADIUS, center = ballPos
                        )
                        // Lit top face
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(BallLight, BallMid, BallCore),
                                ballPos - Offset(BALL_RADIUS * 0.2f, BALL_RADIUS * 0.22f),
                                BALL_RADIUS * 0.95f
                            ),
                            radius = BALL_RADIUS, center = ballPos
                        )
                        // Sharp specular spot
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(BallSpec, BallSpec.copy(alpha = 0f)),
                                ballPos - Offset(BALL_RADIUS * 0.33f, BALL_RADIUS * 0.38f),
                                BALL_RADIUS * 0.35f
                            ),
                            radius = BALL_RADIUS * 0.35f,
                            center = ballPos - Offset(BALL_RADIUS * 0.33f, BALL_RADIUS * 0.38f)
                        )
                        // Rim glint
                        drawCircle(
                            color  = Color.White.copy(alpha = 0.25f),
                            radius = BALL_RADIUS * 0.11f,
                            center = ballPos + Offset(BALL_RADIUS * 0.50f, -BALL_RADIUS * 0.30f)
                        )
                    }
                }
            }
        }

        // ── Top HUD ───────────────────────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp, start = 20.dp, end = 20.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            HudCircle({ /* Home */ }, HudCream, HudCreamDark) {
                Icon(Icons.Default.Home, "Home",
                    tint = Color(0xFFAA6020), modifier = Modifier.size(26.dp))
            }
            ScorePill(score, scoreAnim.value)
            HudCircle({ /* Settings */ }, HudBlue, HudBlueDark) {
                Icon(Icons.Default.Settings, "Settings",
                    tint = Color(0xFF1A6EAA), modifier = Modifier.size(26.dp))
            }
        }

        // ── Reset pill ────────────────────────────────────────────────────────
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            // Shadow
            Box(Modifier.height(50.dp).width(168.dp).offset(y = 5.dp)
                .clip(RoundedCornerShape(50))
                .background(ResetShadow))
            // Surface
            Box(Modifier.height(50.dp).width(168.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(Color(0xFFD6F5E8), ResetSurface))),
                contentAlignment = Alignment.Center
            ) {
                TextButton(onClick = { resetBall() }, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Default.Refresh, "Reset",
                        tint = ResetText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset", color = ResetText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}
