package com.reboundgame.skyrebound.model

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class LaserState {
    NONE,
    WARNING,
    FIRING
}

class Boss(var x: Float, var y: Float) {
    var hp = 100
    val maxHp = 100
    
    var width = 260f
    var height = 200f
    
    var laserState = LaserState.NONE
    var laserY = 0f
    var laserTimer = 0L
    
    private val warningDuration = 1000L // 預警 1 秒
    private val fireDuration = 1200L    // 發射 1.2 秒
    
    private var attackTimer = 0L
    private var lastLaserTime = 0L
    private var hoverTimer = 0.0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun getBoundingBox(): RectF {
        // Boss 碰撞盒較大，但給玩家一些容錯
        val paddingX = width * 0.1f
        val paddingY = height * 0.1f
        return RectF(
            x - width / 2 + paddingX,
            y - height / 2 + paddingY,
            x + width / 2 - paddingX,
            y + height / 2 - paddingY
        )
    }

    // 更新邏輯，返回發射的子彈
    fun update(
        deltaTimeMs: Long,
        playerX: Float,
        playerY: Float,
        screenWidth: Float,
        screenHeight: Float
    ): List<Bullet> {
        val spawnedBullets = mutableListOf<Bullet>()
        val dt = deltaTimeMs / 1000f

        // 1. 進場與上下移動
        val targetX = screenWidth - width - 50f
        if (x > targetX) {
            // 從右側緩慢進場
            x -= 120f * dt
        } else {
            x = targetX
            // 上下緩慢晃動
            hoverTimer += dt * 0.8
            y = (screenHeight / 2) + (sin(hoverTimer) * (screenHeight * 0.25f)).toFloat()
        }

        // 2. 判定當前生命階段
        val isPhase2 = hp < 60 && hp >= 30
        val isPhase3 = hp < 30

        // 調整射擊間隔與冷卻
        val attackInterval = when {
            isPhase3 -> 1200L
            isPhase2 -> 1800L
            else -> 2500L
        }

        val laserCooldown = when {
            isPhase3 -> 4500L
            isPhase2 -> 6500L
            else -> 9000L
        }

        // 3. 一般彈幕攻擊循環
        attackTimer += deltaTimeMs
        if (attackTimer >= attackInterval) {
            attackTimer = 0L
            // 隨機發動：扇形彈幕 (70% 機率) 或 追蹤彈 (30% 機率)
            if (Math.random() < 0.7) {
                // 扇形彈幕
                val bulletCount = if (isPhase3) 9 else if (isPhase2) 7 else 5
                val baseSpeed = 300f
                val spreadAngle = 60f // 扇形展開總角度
                val startAngle = -spreadAngle / 2
                val stepAngle = spreadAngle / (bulletCount - 1)

                for (i in 0 until bulletCount) {
                    val angleDeg = startAngle + i * stepAngle
                    val angleRad = Math.toRadians(angleDeg.toDouble())
                    // 朝左發射，所以基礎方向是 180 度，再加上偏移
                    val vx = (-cos(angleRad) * baseSpeed).toFloat()
                    val vy = (sin(angleRad) * baseSpeed).toFloat()
                    spawnedBullets.add(Bullet(x - width / 2, y, vx, vy, false))
                }
            } else {
                // 追蹤彈：精準瞄準玩家當前位置
                val dx = playerX - (x - width / 2)
                val dy = playerY - y
                val dist = sqrt(dx * dx + dy * dy)
                if (dist > 0) {
                    val speed = 400f
                    val vx = (dx / dist) * speed
                    val vy = (dy / dist) * speed
                    spawnedBullets.add(Bullet(x - width / 2, y, vx, vy, false))
                    
                    // Phase 2 / 3 加發兩顆斜角彈
                    if (isPhase2 || isPhase3) {
                        spawnedBullets.add(Bullet(x - width / 2, y, vx * 0.95f, vy + 60f, false))
                        spawnedBullets.add(Bullet(x - width / 2, y, vx * 0.95f, vy - 60f, false))
                    }
                }
            }
        }

        // 4. 雷射攻擊邏輯
        if (laserState == LaserState.NONE) {
            // 雷射冷卻時間到了就發動
            val curTime = System.currentTimeMillis()
            if (curTime - lastLaserTime > laserCooldown && x == targetX) {
                laserState = LaserState.WARNING
                laserTimer = 0L
                // 鎖定玩家當前的 Y 座標
                laserY = playerY
                lastLaserTime = curTime
            }
        } else {
            laserTimer += deltaTimeMs
            if (laserState == LaserState.WARNING) {
                if (laserTimer >= warningDuration) {
                    laserState = LaserState.FIRING
                    laserTimer = 0L
                }
            } else if (laserState == LaserState.FIRING) {
                if (laserTimer >= fireDuration) {
                    laserState = LaserState.NONE
                    laserTimer = 0L
                }
            }
        }

        return spawnedBullets
    }

    // 判斷玩家是否被雷射打中 (雷射是一條橫向的粗光束)
    fun isPlayerHitByLaser(playerBox: RectF): Boolean {
        if (laserState != LaserState.FIRING) return false
        
        // 雷射高度
        val laserHeight = 55f
        val halfLaser = laserHeight / 2
        
        // 雷射是從 Boss 機頭 (x - width/2) 向左發射到螢幕左邊 (0f)
        val laserLeft = 0f
        val laserRight = x - width / 4
        val laserTop = laserY - halfLaser
        val laserBottom = laserY + halfLaser
        
        val laserBox = RectF(laserLeft, laserTop, laserRight, laserBottom)
        return RectF.intersects(laserBox, playerBox)
    }

    fun draw(canvas: Canvas) {
        // 1. 繪製雷射預警或雷射本體 (先畫在背景，免得擋住 Boss 本身)
        if (laserState == LaserState.WARNING) {
            paint.reset()
            paint.isAntiAlias = true
            paint.color = Color.RED
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            // 虛線效果
            paint.pathEffect = DashPathEffect(floatArrayOf(20f, 10f), 0f)
            // 從 Boss 機頭拉一條紅色虛線到左邊界
            canvas.drawLine(x - width / 2, laserY, 0f, laserY, paint)
        } else if (laserState == LaserState.FIRING) {
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            
            // 漸變雷射：中間白，兩邊紫紅
            val laserHeight = 55f
            val shader = LinearGradient(
                0f, laserY - laserHeight / 2, 0f, laserY + laserHeight / 2,
                intArrayOf(Color.parseColor("#FF1744"), Color.WHITE, Color.parseColor("#FF1744")),
                null, Shader.TileMode.CLAMP
            )
            paint.shader = shader
            canvas.drawRect(0f, laserY - laserHeight / 2, x - width / 3, laserY + laserHeight / 2, paint)
            paint.shader = null

            // 畫粒子發光效果
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            paint.color = Color.parseColor("#FF8A80")
            canvas.drawRect(0f, laserY - laserHeight / 2 - 3f, x - width / 3, laserY + laserHeight / 2 + 3f, paint)
        }

        // 2. 繪製 Boss 本體 (重型母艦)
        canvas.save()
        canvas.translate(x, y)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        // 母艦主體 (金屬暗灰/深紫紅)
        paint.color = Color.parseColor("#263238") // 金屬深灰
        path.reset()
        path.moveTo(-width / 2, 0f)             // 艦頭
        path.lineTo(-width / 4, -height / 3)
        path.lineTo(width / 3, -height / 2)     // 上甲板
        path.lineTo(width / 2, -height / 4)
        path.lineTo(width / 2, height / 4)      // 尾部
        path.lineTo(width / 3, height / 2)      // 下甲板
        path.lineTo(-width / 4, height / 3)
        path.close()
        canvas.drawPath(path, paint)

        // 上下副砲塔與翼板 (紅邊裝飾)
        paint.color = Color.parseColor("#B71C1C") // 深紅
        path.reset()
        path.moveTo(-width / 6, -height / 3)
        path.lineTo(-width / 4, -height / 2.2f)
        path.lineTo(width / 6, -height / 2.2f)
        path.lineTo(width / 12, -height / 3)
        path.close()
        canvas.drawPath(path, paint)

        path.reset()
        path.moveTo(-width / 6, height / 3)
        path.lineTo(-width / 4, height / 2.2f)
        path.lineTo(width / 6, height / 2.2f)
        path.lineTo(width / 12, height / 3)
        path.close()
        canvas.drawPath(path, paint)

        // 母艦能量發光格與核心 (藍/紅發光)
        paint.color = if (hp < 30) Color.parseColor("#FF1744") else Color.parseColor("#00E5FF")
        val coreRect = RectF(-width / 12, -height / 6, width / 6, height / 6)
        canvas.drawRoundRect(coreRect, 10f, 10f, paint)

        // 機頭的雷射發射口
        paint.color = Color.parseColor("#37474F")
        canvas.drawRect(-width / 2 - 5f, -15f, -width / 2 + 15f, 15f, paint)
        paint.color = Color.parseColor("#FF1744")
        canvas.drawCircle(-width / 2, 0f, 8f, paint)

        canvas.restore()
    }
}
