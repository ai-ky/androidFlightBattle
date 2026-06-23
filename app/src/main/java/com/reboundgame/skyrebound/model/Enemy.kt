package com.reboundgame.skyrebound.model

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.sin

enum class EnemyType {
    SMALL,
    SHOOTER,
    MEDIUM
}

class Enemy(
    var x: Float,
    var y: Float,
    val type: EnemyType
) {
    var hp: Int = 1
    var maxHp: Int = 1
    var scoreValue: Int = 0
    
    var width = 80f
    var height = 60f
    
    private val speed: Float
    private var shootTimer = 0L
    private val shootInterval = 1500L // 1.5秒射擊一次 (針對 SHOOTER)
    private var mediumTimer = 0.0     // 用於中型敵機的 sine 波上下擺動

    // 用於畫圖的 Paint
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        when (type) {
            EnemyType.SMALL -> {
                hp = 1
                maxHp = 1
                scoreValue = 100
                speed = 220f
                width = 80f
                height = 60f
            }
            EnemyType.SHOOTER -> {
                hp = 3
                maxHp = 3
                scoreValue = 300
                speed = 150f
                width = 90f
                height = 70f
                // 讓每個 Shooter 的初始冷卻隨機錯開，避免同時開火
                shootTimer = (Math.random() * shootInterval).toLong()
            }
            EnemyType.MEDIUM -> {
                hp = 8
                maxHp = 8
                scoreValue = 800
                speed = 100f
                width = 130f
                height = 100f
                shootTimer = (Math.random() * 2000).toLong() // 3方向子彈冷卻 2.0 秒
            }
        }
    }

    fun getBoundingBox(): RectF {
        // 微調邊界
        val paddingX = width * 0.15f
        val paddingY = height * 0.15f
        return RectF(
            x - width / 2 + paddingX,
            y - height / 2 + paddingY,
            x + width / 2 - paddingX,
            y + height / 2 - paddingY
        )
    }

    // 更新位置與行為，回傳發射的子彈列表
    fun update(deltaTimeMs: Long, playerY: Float, screenWidth: Float): List<Bullet> {
        val dt = deltaTimeMs / 1000f
        val spawnedBullets = mutableListOf<Bullet>()

        when (type) {
            EnemyType.SMALL -> {
                // 從右往左直線飛行
                x -= speed * dt
            }
            EnemyType.SHOOTER -> {
                // 從右往左直線飛行
                x -= speed * dt
                
                // 射擊邏輯
                shootTimer += deltaTimeMs
                if (shootTimer >= shootInterval) {
                    shootTimer = 0L
                    // 朝左方發射紅色子彈
                    spawnedBullets.add(
                        Bullet(
                            x = x - width / 2,
                            y = y,
                            vx = -450f,
                            vy = 0f,
                            isPlayerOwned = false
                        )
                    )
                }
            }
            EnemyType.MEDIUM -> {
                // 右側進場後 (例如 X = 70% 螢幕寬) 停止往左，並開始上下擺動
                val stopX = screenWidth * 0.75f
                if (x > stopX) {
                    x -= speed * dt
                } else {
                    // 到達位置後，主要上下擺動，並以極慢速度往左推
                    x -= 10f * dt 
                    mediumTimer += dt * 2.5 // 控制擺動頻率
                    // 以初始 Y 為中心，上下正弦波擺動，半徑 120px
                    y += (sin(mediumTimer) * 150f * dt).toFloat()
                }

                // 三方向子彈射擊邏輯 (每 2 秒一次)
                shootTimer += deltaTimeMs
                if (shootTimer >= 2000L) {
                    shootTimer = 0L
                    // 向左發射 3 方向扇形子彈
                    val bulletSpeed = 350f
                    // 左
                    spawnedBullets.add(Bullet(x - width/2, y, -bulletSpeed, 0f, false))
                    // 左上
                    spawnedBullets.add(Bullet(x - width/2, y, -bulletSpeed * 0.9f, -bulletSpeed * 0.35f, false))
                    // 左下
                    spawnedBullets.add(Bullet(x - width/2, y, -bulletSpeed * 0.9f, bulletSpeed * 0.35f, false))
                }
            }
        }

        return spawnedBullets
    }

    fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(x, y)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL

        when (type) {
            EnemyType.SMALL -> {
                // 小型機：暗綠色三角形，具備科幻感的尖角
                paint.color = Color.parseColor("#4CAF50") // 綠色
                path.reset()
                path.moveTo(-width / 2, 0f)
                path.lineTo(width / 2, -height / 2)
                path.lineTo(width / 4, 0f)
                path.lineTo(width / 2, height / 2)
                path.close()
                canvas.drawPath(path, paint)
                
                // 引擎眼 (紅色點)
                paint.color = Color.RED
                canvas.drawCircle(width / 8, 0f, 6f, paint)
            }
            EnemyType.SHOOTER -> {
                // 射擊機：橙黃色飛鏢型
                paint.color = Color.parseColor("#FF9800") // 橙色
                path.reset()
                path.moveTo(-width / 2, 0f)
                path.lineTo(width / 2, -height / 2)
                path.lineTo(width / 6, -height / 8)
                path.lineTo(width / 6, height / 8)
                path.lineTo(width / 2, height / 2)
                path.close()
                canvas.drawPath(path, paint)

                // 機頭點綴
                paint.color = Color.parseColor("#FFFF00") // 黃色
                canvas.drawCircle(-width / 3, 0f, 7f, paint)
            }
            EnemyType.MEDIUM -> {
                // 中型機：暗紅/紫色六角重型轟炸機
                paint.color = Color.parseColor("#C62828") // 深紅
                path.reset()
                path.moveTo(-width / 2, 0f)
                path.lineTo(-width / 4, -height / 2)
                path.lineTo(width / 2, -height / 3)
                path.lineTo(width / 4, 0f)
                path.lineTo(width / 2, height / 3)
                path.lineTo(-width / 4, height / 2)
                path.close()
                canvas.drawPath(path, paint)

                // 畫裝甲條紋
                paint.color = Color.parseColor("#E53935") // 亮紅
                canvas.drawRect(-width / 8, -height / 4, width / 8, height / 4, paint)
            }
        }

        // 繪製血條 (如果受傷了且不是滿血)
        if (hp < maxHp) {
            paint.reset()
            // 背景黑條
            paint.color = Color.BLACK
            val barWidth = width * 0.8f
            val barHeight = 8f
            canvas.drawRect(-barWidth / 2, -height / 2 - 15f, barWidth / 2, -height / 2 - 15f + barHeight, paint)
            // 綠色血條
            paint.color = Color.GREEN
            val hpRatio = hp.toFloat() / maxHp
            canvas.drawRect(-barWidth / 2, -height / 2 - 15f, -barWidth / 2 + barWidth * hpRatio, -height / 2 - 15f + barHeight, paint)
        }

        canvas.restore()
    }
}
