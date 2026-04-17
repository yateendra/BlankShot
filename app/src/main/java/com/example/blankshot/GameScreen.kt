package com.example.blankshot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlin.math.*

// --- Shared Constants (used by GameScreen and EnhancedGameScreen) ---
const val BALL_RADIUS = 35f
const val HOLE_RADIUS = 55f
const val FRICTION = 0.985f
const val MIN_VELOCITY = 0.5f
const val MAX_DRAG_DISTANCE = 400f
const val LAUNCH_POWER_MULTIPLIER = 0.15f
const val BORDER_THICKNESS = 40f

@Composable
fun GameScreen() {
    val density = LocalDensity.current
    
    // Game State
    var ballPos by remember { mutableStateOf(Offset(500f, 1500f)) }
    var ballVelocity by remember { mutableStateOf(Offset(0f, 0f)) }
    var isDragging by remember { mutableStateOf(false) }
    var dragStart by remember { mutableStateOf(Offset.Zero) }
    var currentDrag by remember { mutableStateOf(Offset.Zero) }
    
    // Game elements (normalized or fixed positions for now)
    val holePos = Offset(300f, 300f)
    val obstaclePos = Offset(540f, 960f) // Center
    val obstacleSize = 200f
    
    var score by remember { mutableIntStateOf(0) }
    
    // Canvas size tracking
    var canvasSize by remember { mutableStateOf(Size.Zero) }

    // Reset game logic
    fun resetBall() {
        if (canvasSize != Size.Zero) {
            ballPos = Offset(canvasSize.width / 2f, canvasSize.height * 0.8f)
            ballVelocity = Offset.Zero
        }
    }

    // --- Physics Engine ---
    LaunchedEffect(canvasSize) {
        if (canvasSize == Size.Zero) return@LaunchedEffect
        resetBall()
        
        while (isActive) {
            withFrameNanos { 
                if (ballVelocity.getDistance() > MIN_VELOCITY) {
                    // Update Position
                    var nextPos = ballPos + ballVelocity
                    
                    // 1. Wall Collisions (taking into account the border thickness ~30f)
                    val border = 30f
                    if (nextPos.x - BALL_RADIUS < border || nextPos.x + BALL_RADIUS > canvasSize.width - border) {
                        ballVelocity = Offset(-ballVelocity.x * 0.8f, ballVelocity.y)
                        nextPos = Offset(max(BALL_RADIUS + border, min(canvasSize.width - BALL_RADIUS - border, nextPos.x)), nextPos.y)
                    }
                    if (nextPos.y - BALL_RADIUS < border || nextPos.y + BALL_RADIUS > canvasSize.height - border) {
                        ballVelocity = Offset(ballVelocity.x, -ballVelocity.y * 0.8f)
                        nextPos = Offset(nextPos.x, max(BALL_RADIUS + border, min(canvasSize.height - BALL_RADIUS - border, nextPos.y)))
                    }
                    
                    // 2. Obstacle Collision (Simple Rect)
                    val obsRect = Rect(obstaclePos.x - obstacleSize/2, obstaclePos.y - obstacleSize/2, 
                                     obstaclePos.x + obstacleSize/2, obstaclePos.y + obstacleSize/2)
                    
                    if (isBallCollidingWithRect(nextPos, BALL_RADIUS, obsRect)) {
                        // Determine collision side
                        val overlapLeft = nextPos.x + BALL_RADIUS - obsRect.left
                        val overlapRight = obsRect.right - (nextPos.x - BALL_RADIUS)
                        val overlapTop = nextPos.y + BALL_RADIUS - obsRect.top
                        val overlapBottom = obsRect.bottom - (nextPos.y - BALL_RADIUS)

                        val minOverlapX = min(overlapLeft, overlapRight)
                        val minOverlapY = min(overlapTop, overlapBottom)

                        if (minOverlapX < minOverlapY) {
                            ballVelocity = Offset(-ballVelocity.x, ballVelocity.y)
                        } else {
                            ballVelocity = Offset(ballVelocity.x, -ballVelocity.y)
                        }
                    }

                    // 3. Hole Detection
                    val distanceToHole = (nextPos - holePos).getDistance()
                    if (distanceToHole < HOLE_RADIUS * 0.5f) { // Strict hole entry
                        score++
                        resetBall() // Goal!
                    }

                    ballPos = nextPos
                    ballVelocity *= FRICTION
                } else {
                    ballVelocity = Offset.Zero
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2E7D32)) // Green felt background
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        // The "Table" or Playing Area
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(shadowElevation = 12f, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .background(Color(0xFFD32F2F)) // Red play surface base
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val dist = (offset - ballPos).getDistance()
                            if (dist < BALL_RADIUS * 3 && ballVelocity == Offset.Zero) {
                                isDragging = true
                                dragStart = offset
                                currentDrag = offset
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (isDragging) {
                                currentDrag += dragAmount
                            }
                        },
                        onDragEnd = {
                            if (isDragging) {
                                val dragVector = currentDrag - dragStart
                                val limitedDrag = if (dragVector.getDistance() > MAX_DRAG_DISTANCE) {
                                    dragVector / dragVector.getDistance() * MAX_DRAG_DISTANCE
                                } else dragVector
                                
                                ballVelocity = limitedDrag * -LAUNCH_POWER_MULTIPLIER
                                isDragging = false
                            }
                        }
                    )
                }
        ) {
            if (canvasSize == Size.Zero) canvasSize = size

            // --- Draw Table Texture/Surface ---
            // Simple gradient to give it a "felt" look
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(Color(0xFFE53935), Color(0xFFC62828))
                )
            )

            // --- Draw 3D Walls ---
            val borderThickness = 30f
            // Top and Left (Light/Highlight)
            drawLine(
                color = Color(0xFFFFCDD2),
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
                strokeWidth = borderThickness * 2
            )
            drawLine(
                color = Color(0xFFFFCDD2),
                start = Offset(0f, 0f),
                end = Offset(0f, size.height),
                strokeWidth = borderThickness * 2
            )
            // Bottom and Right (Shadow)
            drawLine(
                color = Color(0xFF8E0000), // Dark red shadow
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = borderThickness * 2
            )
            drawLine(
                color = Color(0xFFB71C1C),
                start = Offset(size.width, 0f),
                end = Offset(size.width, size.height),
                strokeWidth = borderThickness * 2
            )

            // --- Draw Hole ---
            // Inner shadow for depth
            drawCircle(
                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(Color.Black, Color(0xFF3E2723)),
                    center = holePos,
                    radius = HOLE_RADIUS
                ),
                radius = HOLE_RADIUS,
                center = holePos
            )
            // Hole rim
            drawCircle(
                color = Color(0x40000000),
                radius = HOLE_RADIUS + 5f,
                center = holePos,
                style = Stroke(width = 3f)
            )
            
            // --- Draw Obstacle (Diamond/Square) with 3D effect ---
            val obstacleLeft = obstaclePos.x - obstacleSize / 2
            val obstacleTop = obstaclePos.y - obstacleSize / 2
            
            // Shadow
            drawRect(
                color = Color.Black.copy(alpha = 0.3f),
                topLeft = Offset(obstacleLeft + 10f, obstacleTop + 10f),
                size = Size(obstacleSize, obstacleSize)
            )
            // Main body
            drawRect(
                color = Color.White,
                topLeft = Offset(obstacleLeft, obstacleTop),
                size = Size(obstacleSize, obstacleSize)
            )
            // Bevel highlight
            drawRect(
                color = Color.White.copy(alpha = 0.5f),
                topLeft = Offset(obstacleLeft, obstacleTop),
                size = Size(obstacleSize, 10f)
            )

            // --- Draw Trajectory ---
            if (isDragging) {
                val dragVector = currentDrag - dragStart
                val direction = -dragVector
                val distance = min(dragVector.getDistance(), MAX_DRAG_DISTANCE)
                
                if (distance > 20f) {
                    val normalizedDir = direction / dragVector.getDistance()
                    
                    // Draw trajectory dots with fade
                    for (i in 1..15) {
                        val dotPos = ballPos + normalizedDir * (i * (distance / 3f))
                        val alpha = (1f - (i * 0.06f)).coerceIn(0f, 1f)
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = 6f,
                            center = dotPos
                        )
                    }
                }
            }

            // --- Draw Ball ---
            // Shadow below ball
            drawCircle(
                color = Color.Black.copy(alpha = 0.3f),
                radius = BALL_RADIUS,
                center = ballPos + Offset(8f, 8f)
            )
            // Main Ball
            drawCircle(
                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE0E0E0), Color(0xFFBDBDBD)),
                    center = ballPos - Offset(10f, 10f),
                    radius = BALL_RADIUS
                ),
                radius = BALL_RADIUS,
                center = ballPos,
            )
        }

        // --- UI Overlay ---
        Text(
            text = score.toString(),
            color = Color.White,
            fontSize = 64.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
    }
}

// Simple Rect Helper
data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)

fun isBallCollidingWithRect(ballPos: Offset, radius: Float, rect: Rect): Boolean {
    val closestX = max(rect.left, min(ballPos.x, rect.right))
    val closestY = max(rect.top, min(ballPos.y, rect.bottom))
    
    val distanceX = ballPos.x - closestX
    val distanceY = ballPos.y - closestY
    
    val distanceSquared = (distanceX * distanceX) + (distanceY * distanceY)
    return distanceSquared < (radius * radius)
}
