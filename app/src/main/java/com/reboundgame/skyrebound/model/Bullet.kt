package com.reboundgame.skyrebound.model

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

class Bullet(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val isPlayerOwned: Boolean,
    var isRebounded: Boolean = false
) {
    var radius = 12f
    var damage = if (isRebounded) 2 else 1

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun update(deltaTimeMs: Long) {
        val dt = deltaTimeMs / 1000f
        x += vx * dt
        y += vy * dt
    }

    fun getBoundingBox(): RectF {
        return RectF(x - radius, y - radius, x + radius, y + radius)
    }

    fun draw(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        
        if (isPlayerOwned) {
            if (isRebounded) {
                // 反彈子彈：紫色或亮綠色 (我們使用亮紫色)
                paint.color = Color.parseColor("#E040FB") // 霓虹紫
                paint.style = Paint.Style.FILL
                // 畫大一點、橢圓形的外觀
                val rect = RectF(x - radius * 1.5f, y - radius * 0.8f, x + radius * 1.5f, y + radius * 0.8f)
                canvas.drawOval(rect, paint)
                
                // 畫白色內核
                paint.color = Color.WHITE
                val innerRect = RectF(x - radius * 0.8f, y - radius * 0.4f, x + radius * 0.8f, y + radius * 0.4f)
                canvas.drawOval(innerRect, paint)
            } else {
                // 普通玩家子彈：藍色/青色發光光棒
                paint.color = Color.parseColor("#00E5FF") // 霓虹青
                paint.style = Paint.Style.FILL
                val rect = RectF(x - radius * 1.5f, y - radius * 0.5f, x + radius * 1.5f, y + radius * 0.5f)
                canvas.drawOval(rect, paint)
                
                paint.color = Color.WHITE
                val innerRect = RectF(x - radius * 0.6f, y - radius * 0.2f, x + radius * 0.6f, y + radius * 0.2f)
                canvas.drawOval(innerRect, paint)
            }
        } else {
            // 敵方子彈：紅色光球
            paint.color = Color.parseColor("#FF1744") // 亮紅色
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x, y, radius, paint)
            
            // 外圍發光環
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.parseColor("#FF8A80")
            canvas.drawCircle(x, y, radius + 4f, paint)
        }
    }
}
