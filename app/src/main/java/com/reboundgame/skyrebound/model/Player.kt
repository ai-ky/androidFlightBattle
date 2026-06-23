package com.reboundgame.skyrebound.model

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

class Player(var x: Float, var y: Float) {
    var width = 120f
    var height = 80f
    
    // 無敵時間計時器 (毫秒)
    var invincibilityTimeMs: Long = 0
    
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var flameState = 0

    // 是否無敵
    fun isInvincible(): Boolean = invincibilityTimeMs > 0

    // 更新狀態
    fun update(deltaTimeMs: Long) {
        if (invincibilityTimeMs > 0) {
            invincibilityTimeMs -= deltaTimeMs
            if (invincibilityTimeMs < 0) {
                invincibilityTimeMs = 0
            }
        }
        flameState = (flameState + 1) % 4
    }

    // 重生
    fun respawn(centerX: Float, centerY: Float) {
        x = centerX
        y = centerY
        invincibilityTimeMs = 2000 // 2秒無敵
    }

    // 取得碰撞框 (以中心點為準)
    fun getBoundingBox(): RectF {
        // 微調碰撞邊界，使玩家更有「擦彈」的生存感
        val paddingX = width * 0.3f
        val paddingY = height * 0.3f
        return RectF(
            x - width / 2 + paddingX,
            y - height / 2 + paddingY,
            x + width / 2 - paddingX,
            y + height / 2 - paddingY
        )
    }

    // 繪製飛機
    fun draw(canvas: Canvas) {
        // 如果是無敵狀態，做閃爍效果
        if (isInvincible() && (System.currentTimeMillis() / 100) % 2 == 0L) {
            return
        }

        canvas.save()
        canvas.translate(x, y)

        // 1. 繪製引擎噴射火焰
        paint.reset()
        paint.style = Paint.Style.FILL
        val flameLength = if (flameState % 2 == 0) 50f else 75f
        
        // 火焰漸層
        val flameShader = LinearGradient(
            -width / 2, 0f, -width / 2 - flameLength, 0f,
            intArrayOf(Color.YELLOW, Color.RED, Color.TRANSPARENT),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.shader = flameShader
        path.reset()
        path.moveTo(-width / 3, -10f)
        path.lineTo(-width / 2 - flameLength, 0f)
        path.lineTo(-width / 3, 10f)
        path.close()
        canvas.drawPath(path, paint)
        paint.shader = null

        // 2. 繪製機身 (前衛幾何造型：流線型藍白塗裝)
        paint.color = Color.parseColor("#00E5FF") // 霓虹青
        path.reset()
        // 機頭
        path.moveTo(width / 2, 0f)
        // 機背
        path.lineTo(-width / 3, -height / 3)
        // 機尾
        path.lineTo(-width / 2, -10f)
        path.lineTo(-width / 2, 10f)
        // 機腹
        path.lineTo(-width / 3, height / 3)
        path.close()
        canvas.drawPath(path, paint)

        // 3. 繪製機翼與飾板
        paint.color = Color.WHITE
        path.reset()
        // 主翼
        path.moveTo(-width / 6, -height / 3)
        path.lineTo(-width / 2, -height / 2)
        path.lineTo(-width / 3, -height / 6)
        path.close()
        canvas.drawPath(path, paint)

        path.reset()
        path.moveTo(-width / 6, height / 3)
        path.lineTo(-width / 2, height / 2)
        path.lineTo(-width / 3, height / 6)
        path.close()
        canvas.drawPath(path, paint)

        // 4. 繪製駕駛艙 (發光橘色)
        paint.color = Color.parseColor("#FF6D00") // 鮮橙色
        val cockpit = RectF(width / 12, -12f, width / 3, 12f)
        canvas.drawOval(cockpit, paint)

        // 5. 無敵護罩特效 (若處於無敵狀態)
        if (isInvincible()) {
            paint.reset()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = Color.parseColor("#00E5FF")
            paint.alpha = 150
            canvas.drawCircle(0f, 0f, width * 0.7f, paint)
        }

        canvas.restore()
    }
}
