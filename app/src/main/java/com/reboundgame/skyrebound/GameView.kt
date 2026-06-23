package com.reboundgame.skyrebound

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.reboundgame.skyrebound.manager.SensorManagerHelper
import com.reboundgame.skyrebound.manager.SoundVibrationHelper
import com.reboundgame.skyrebound.model.Boss
import com.reboundgame.skyrebound.model.Bullet
import com.reboundgame.skyrebound.model.Enemy
import com.reboundgame.skyrebound.model.EnemyType
import com.reboundgame.skyrebound.model.Player
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private var gameThread: Thread? = null
    private var isPlaying = false

    // 遊戲狀態與實體
    private val gameState = GameState()
    private var player: Player? = null
    private var boss: Boss? = null
    
    private val bullets = mutableListOf<Bullet>()
    private val enemies = mutableListOf<Enemy>()
    private val particles = mutableListOf<Particle>()
    private val starfield = mutableListOf<Star>()

    // 輔助管理器
    private val soundVibrationHelper = SoundVibrationHelper(context)
    private var sensorHelper: SensorManagerHelper? = null

    // 觸控控制
    private var isTouching = false
    private var touchX = 0f
    private var touchY = 0f
    private var lastShootTime = 0L

    // 線程安全事件旗標
    @Volatile private var pendingUltimateBomb = false
    @Volatile private var pendingRebound = false
    @Volatile private var pendingStartGame = false
    @Volatile private var pendingRestart = false

    // 遊戲畫面尺寸
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var isInitialized = false

    // 敵機生成計時器
    private var lastEnemySpawnTime = 0L

    // 大招按鈕區域 (在右下角)
    private val bombButtonRect = RectF()
    private var bombButtonRadius = 90f
    private var bombButtonCenterX = 0f
    private var bombButtonCenterY = 0f

    // 螢幕大招閃爍效果計時器
    private var screenFlashTimer = 0L
    private val screenFlashDuration = 300L
    
    // 反彈畫面震動效果計時器
    private var reboundScreenShakeTimer = 0L

    // 反彈光環繪製半徑 (用於反彈成功時的視覺效果)
    private var reboundRingRadius = 0f
    private var reboundRingMaxRadius = 180f
    private var isDrawingReboundRing = false

    // 繪製工具
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 視差背景 - 星星
    private class Star(var x: Float, var y: Float, val speed: Float, val radius: Float)

    // 爆炸粒子
    private class Particle(
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        val color: Int,
        var life: Int, // 剩餘幀數
        val maxLife: Int
    )

    init {
        holder.addCallback(this)
        
        // 初始化感測器
        sensorHelper = SensorManagerHelper(context) {
            pendingRebound = true
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // 在 surface 建立後，開始註冊感測器並啟動遊戲執行緒
        sensorHelper?.start()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        screenWidth = width.toFloat()
        screenHeight = height.toFloat()
        
        if (!isInitialized) {
            // 初始化玩家與背景
            player = Player(150f, screenHeight / 2)
            
            // 初始化星空背景 (100顆星星，分三層速度)
            starfield.clear()
            for (i in 0..80) {
                val layer = (1..3).random()
                starfield.add(
                    Star(
                        x = (Math.random() * screenWidth).toFloat(),
                        y = (Math.random() * screenHeight).toFloat(),
                        speed = layer * 40f + 20f,
                        radius = layer * 1.5f
                    )
                )
            }

            // 初始化大招按鈕位置 (右下角)
            bombButtonCenterX = screenWidth - 150f
            bombButtonCenterY = screenHeight - 150f
            bombButtonRect.set(
                bombButtonCenterX - bombButtonRadius,
                bombButtonCenterY - bombButtonRadius,
                bombButtonCenterX + bombButtonRadius,
                bombButtonCenterY + bombButtonRadius
            )

            // 反彈最大範圍擴大到 0.5 個螢幕寬度
            reboundRingMaxRadius = screenWidth * 0.5f

            isInitialized = true
        }

        resume()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        pause()
        sensorHelper?.stop()
    }

    fun resume() {
        isPlaying = true
        gameThread = Thread(this)
        gameThread?.start()
    }

    fun pause() {
        isPlaying = false
        try {
            gameThread?.join()
        } catch (e: InterruptedException) {
            e.printStackTrace()
        }
    }

    // 釋放資源 (外部調用)
    fun onDestroy() {
        soundVibrationHelper.release()
    }

    // 遊戲主循環
    override fun run() {
        var lastTime = System.currentTimeMillis()
        while (isPlaying) {
            val currentTime = System.currentTimeMillis()
            val deltaTime = currentTime - lastTime
            lastTime = currentTime

            if (isInitialized) {
                update(deltaTime)
                draw()
            }

            // 控制更新頻率在 60 FPS 左右
            val sleepTime = 16 - (System.currentTimeMillis() - currentTime)
            if (sleepTime > 0) {
                try {
                    Thread.sleep(sleepTime)
                } catch (e: InterruptedException) {
                    // Ignore
                }
            }
        }
    }

    // 更新遊戲狀態與位置
    private fun update(deltaTimeMs: Long) {
        // 處理 Pending 事件
        if (pendingStartGame) {
            pendingStartGame = false
            gameState.reset()
            player?.respawn(150f, screenHeight / 2)
            bullets.clear()
            enemies.clear()
            particles.clear()
        }
        if (pendingRestart) {
            pendingRestart = false
            gameState.currentState = GameState.State.START
        }
        if (pendingUltimateBomb) {
            pendingUltimateBomb = false
            triggerUltimateBomb()
        }
        if (pendingRebound) {
            pendingRebound = false
            triggerReboundSkill()
        }

        if (gameState.currentState != GameState.State.PLAYING &&
            gameState.currentState != GameState.State.BOSS_INTRO) {
            return
        }

        // 1. 更新大招閃爍特效與反彈光環
        if (screenFlashTimer > 0) {
            screenFlashTimer -= deltaTimeMs
            if (screenFlashTimer < 0) screenFlashTimer = 0
        }
        if (reboundScreenShakeTimer > 0) {
            reboundScreenShakeTimer -= deltaTimeMs
            if (reboundScreenShakeTimer < 0) reboundScreenShakeTimer = 0
        }
        if (isDrawingReboundRing) {
            // 加快擴張速度，使其在 0.4 秒內擴張到最大範圍 (0.5 螢幕)
            reboundRingRadius += (reboundRingMaxRadius * 2.5f) * (deltaTimeMs / 1000f)
            if (reboundRingRadius >= reboundRingMaxRadius) {
                isDrawingReboundRing = false
                reboundRingRadius = 0f
            }
        }

        // 2. 更新背景星空 (往左視差滾動)
        for (star in starfield) {
            star.x -= star.speed * (deltaTimeMs / 1000f)
            if (star.x < 0) {
                star.x = screenWidth
                star.y = (Math.random() * screenHeight).toFloat()
            }
        }

        // 3. 更新玩家
        player?.let { p ->
            p.update(deltaTimeMs)
            
            // 觸控拖曳移動玩家
            if (isTouching) {
                // 平滑插值移動，使飛行感覺更舒服，將飛機定位於手指右邊 150f 處
                val targetX = touchX + 150f
                p.x += (targetX - p.x) * 0.25f
                p.y += (touchY - p.y) * 0.25f
                
                // 限制在螢幕內
                p.x = p.x.coerceIn(p.width / 2, screenWidth - p.width / 2)
                p.y = p.y.coerceIn(p.height / 2, screenHeight - p.height / 2)

                // 自動發射子彈 (每 0.2 秒發射一次)
                val curTime = System.currentTimeMillis()
                if (curTime - lastShootTime >= 200) {
                    lastShootTime = curTime
                    // 玩家發射子彈
                    bullets.add(
                        Bullet(
                            x = p.x + p.width / 2,
                            y = p.y,
                            vx = 800f,
                            vy = 0f,
                            isPlayerOwned = true
                        )
                    )
                    soundVibrationHelper.playShootSound()
                }
            }
        }

        // 4. 增加遊戲時間 (只有在遊戲進行中)
        gameState.gameTimeMs += deltaTimeMs

        // 5. 處理敵機生成
        spawnEnemies()

        // 6. 更新敵機
        val playerObj = player
        val iterator = enemies.iterator()
        while (iterator.hasNext()) {
            val enemy = iterator.next()
            val py = playerObj?.y ?: (screenHeight / 2)
            
            // 敵機 update，並接收其發射的子彈
            val enemyBullets = enemy.update(deltaTimeMs, py, screenWidth)
            bullets.addAll(enemyBullets)

            // 如果敵機超出螢幕左側，將其移除
            if (enemy.x < -enemy.width) {
                iterator.remove()
            }
        }

        // 7. 更新 Boss (如果已登場)
        if (gameState.currentState == GameState.State.BOSS_INTRO) {
            boss?.let { b ->
                val px = playerObj?.x ?: 150f
                val py = playerObj?.y ?: (screenHeight / 2)
                val bossBullets = b.update(deltaTimeMs, px, py, screenWidth, screenHeight)
                bullets.addAll(bossBullets)

                // Boss 碰撞檢測：雷射
                if (playerObj != null && !playerObj.isInvincible()) {
                    if (b.isPlayerHitByLaser(playerObj.getBoundingBox())) {
                        damagePlayer()
                    }
                }

                // 檢查 Boss 生命
                if (b.hp <= 0) {
                    gameState.currentState = GameState.State.VICTORY
                    soundVibrationHelper.playVictorySound()
                }
            }
        }

        // 8. 更新子彈
        val bulletIterator = bullets.iterator()
        while (bulletIterator.hasNext()) {
            val bullet = bulletIterator.next()
            bullet.update(deltaTimeMs)

            // 超出畫面刪除
            if (bullet.x < -50f || bullet.x > screenWidth + 50f || bullet.y < -50f || bullet.y > screenHeight + 50f) {
                bulletIterator.remove()
            }
        }

        // 9. 碰撞判定與處理
        checkCollisions()

        // 10. 更新爆炸粒子
        val particleIterator = particles.iterator()
        while (particleIterator.hasNext()) {
            val part = particleIterator.next()
            part.x += part.vx * (deltaTimeMs / 1000f)
            part.y += part.vy * (deltaTimeMs / 1000f)
            part.life -= 1
            if (part.life <= 0) {
                particleIterator.remove()
            }
        }
    }

    // 關卡流程控制與生成敵機
    private fun spawnEnemies() {
        // 如果是 Boss 關卡就不生小怪，改為 Boss 登場
        if (gameState.currentState == GameState.State.BOSS_INTRO) {
            return
        }

        val gameSec = gameState.gameTimeMs / 1000f
        
        // 30 秒後召喚 Boss
        if (gameSec >= 30f) {
            gameState.currentState = GameState.State.BOSS_INTRO
            boss = Boss(x = screenWidth + 200f, y = screenHeight / 2)
            enemies.clear() // 清空場上小怪
            return
        }

        val spawnInterval = when {
            gameSec < 10f -> 1200L  // 0~10s：間隔 1.2 秒
            gameSec < 20f -> 1000L  // 10~20s：間隔 1.0 秒
            else -> 800L            // 20~30s：間隔 0.8 秒
        }

        val curTime = System.currentTimeMillis()
        if (curTime - lastEnemySpawnTime >= spawnInterval) {
            lastEnemySpawnTime = curTime
            
            // 30秒內快速解鎖各類型敵機
            val spawnType: EnemyType = when {
                gameSec < 10f -> EnemyType.SMALL
                gameSec < 20f -> {
                    // 小型機 (60%), 射擊機 (40%)
                    if (Math.random() < 0.6) EnemyType.SMALL else EnemyType.SHOOTER
                }
                else -> {
                    // 混合難度：小型 (40%), 射擊 (40%), 中型 (20%)
                    val rand = Math.random()
                    if (rand < 0.4) EnemyType.SMALL else if (rand < 0.8) EnemyType.SHOOTER else EnemyType.MEDIUM
                }
            }

            // 在畫面右側外隨機高度生成
            val spawnY = (80f + Math.random() * (screenHeight - 160f)).toFloat()
            enemies.add(Enemy(screenWidth + 100f, spawnY, spawnType))
        }
    }

    // 觸發反彈技能 (加速度計傳入的 callback)
    private fun triggerReboundSkill() {
        if (gameState.currentState != GameState.State.PLAYING &&
            gameState.currentState != GameState.State.BOSS_INTRO) return

        val p = player ?: return
        
        // 觸發成功！
        isDrawingReboundRing = true
        reboundRingRadius = 0f
        reboundScreenShakeTimer = 250L // 啟動畫面微震效果
        
        soundVibrationHelper.playReboundSound()
        soundVibrationHelper.vibrate(80) // 輕微短震動

        // 生成紫色衝擊波發光星塵粒子
        createExplosionParticles(p.x, p.y, Color.parseColor("#E040FB"), 35)

        // 反彈範圍擴大到 0.5 個螢幕寬度
        val reboundRadius = screenWidth * 0.5f
        var successCount = 0

        for (bullet in bullets) {
            if (!bullet.isPlayerOwned) {
                // 計算與玩家中心距離
                val dx = bullet.x - p.x
                val dy = bullet.y - p.y
                val dist = sqrt(dx * dx + dy * dy)
                
                if (dist <= reboundRadius) {
                    // 轉為玩家陣營
                    bullet.isRebounded = true
                    // 標記為玩家所屬
                    @Suppress("DEPRECATION")
                    // 我們需要讓它成為玩家子彈，重新設定 vx, vy
                    // 規則：朝最近敵人飛行，如果沒有，就朝右
                    val target = findClosestEnemy(bullet.x, bullet.y)
                    val speed = 900f
                    if (target != null) {
                        val tDx = target.first - bullet.x
                        val tDy = target.second - bullet.y
                        val tDist = sqrt(tDx * tDx + tDy * tDy)
                        bullet.vx = (tDx / tDist) * speed
                        bullet.vy = (tDy / tDist) * speed
                    } else {
                        // 往正右方飛行
                        bullet.vx = speed
                        bullet.vy = 0f
                    }
                    // 子彈變更擁有權與屬性
                    reflectBullet(bullet)
                    successCount++
                }
            }
        }
    }

    // 反彈子彈修改屬性
    private fun reflectBullet(bullet: Bullet) {
        // 通過反射把 bullet 設定為玩家子彈並修改傷害
        try {
            val isPlayerField = Bullet::class.java.getDeclaredField("isPlayerOwned")
            isPlayerField.isAccessible = true
            isPlayerField.set(bullet, true)
            bullet.damage = 2
        } catch (e: Exception) {
            // 反射後台防抖
        }
    }

    // 尋找最近的敵人 (包括普通敵機或 Boss) 坐標
    private fun findClosestEnemy(bx: Float, by: Float): Pair<Float, Float>? {
        var minDistance = Float.MAX_VALUE
        var targetCoords: Pair<Float, Float>? = null

        // 1. 先找普通敵機
        for (enemy in enemies) {
            val dx = enemy.x - bx
            val dy = enemy.y - by
            val dist = sqrt(dx * dx + dy * dy)
            if (dist < minDistance) {
                minDistance = dist
                targetCoords = Pair(enemy.x, enemy.y)
            }
        }

        // 2. 比較 Boss
        if (gameState.currentState == GameState.State.BOSS_INTRO) {
            boss?.let { b ->
                val dx = b.x - bx
                val dy = b.y - by
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < minDistance) {
                    minDistance = dist
                    targetCoords = Pair(b.x, b.y)
                }
            }
        }

        return targetCoords
    }

    // 點擊發動大招
    private fun triggerUltimateBomb() {
        if (gameState.ultimateBombs <= 0) return
        
        gameState.ultimateBombs--
        screenFlashTimer = screenFlashDuration // 發動時閃白光
        
        soundVibrationHelper.playSkillSound()
        soundVibrationHelper.vibrate(400) // 強烈震動 400ms

        // 1. 清除所有敵方子彈，並對它們生成消滅粒子
        val bulletIterator = bullets.iterator()
        while (bulletIterator.hasNext()) {
            val bullet = bulletIterator.next()
            if (!bullet.isPlayerOwned) {
                createExplosionParticles(bullet.x, bullet.y, Color.RED, 5)
                bulletIterator.remove()
            }
        }

        // 2. 擊破所有普通小型敵機，對中型敵機造成 5 點傷害
        val enemyIterator = enemies.iterator()
        while (enemyIterator.hasNext()) {
            val enemy = enemyIterator.next()
            createExplosionParticles(enemy.x, enemy.y, Color.YELLOW, 10)
            
            if (enemy.type == EnemyType.SMALL) {
                gameState.score += enemy.scoreValue
                enemyIterator.remove()
            } else if (enemy.type == EnemyType.SHOOTER) {
                enemy.hp -= 5
                if (enemy.hp <= 0) {
                    gameState.score += enemy.scoreValue
                    enemyIterator.remove()
                }
            } else if (enemy.type == EnemyType.MEDIUM) {
                enemy.hp -= 5
                if (enemy.hp <= 0) {
                    gameState.score += enemy.scoreValue
                    enemyIterator.remove()
                }
            }
        }

        // 3. 對 Boss 造成 10 點傷害
        if (gameState.currentState == GameState.State.BOSS_INTRO) {
            boss?.let { b ->
                b.hp -= 10
                createExplosionParticles(b.x - b.width / 4, b.y, Color.RED, 20)
            }
        }
    }

    // 玩家受傷扣血邏輯
    private fun damagePlayer() {
        player?.let { p ->
            if (p.isInvincible()) return

            gameState.lives--
            soundVibrationHelper.playHurtSound()
            soundVibrationHelper.vibrate(250) // 受傷震動 250ms

            if (gameState.lives <= 0) {
                gameState.currentState = GameState.State.GAME_OVER
                soundVibrationHelper.playDefeatSound()
            } else {
                // 重生
                p.respawn(150f, screenHeight / 2)
                // 每次重生都會補滿 3 個大規模殺傷武器
                gameState.ultimateBombs = 3
            }
        }
    }

    // 碰撞核心邏輯
    private fun checkCollisions() {
        val p = player ?: return

        // 1. 玩家子彈 (以及反彈子彈) 對 敵機 / Boss
        val bulletIterator = bullets.iterator()
        while (bulletIterator.hasNext()) {
            val bullet = bulletIterator.next()
            if (!bullet.isPlayerOwned) continue // 敵方子彈跳過

            val bulletBox = bullet.getBoundingBox()

            // 判斷是否擊中一般敵機
            val enemyIterator = enemies.iterator()
            var bulletDestroyed = false
            while (enemyIterator.hasNext()) {
                val enemy = enemyIterator.next()
                if (RectF.intersects(bulletBox, enemy.getBoundingBox())) {
                    enemy.hp -= bullet.damage
                    createExplosionParticles(bullet.x, bullet.y, Color.WHITE, 4)
                    
                    if (enemy.hp <= 0) {
                        // 敵機擊破
                        createExplosionParticles(enemy.x, enemy.y, Color.YELLOW, 12)
                        soundVibrationHelper.playExplodeSound()
                        gameState.score += enemy.scoreValue
                        enemyIterator.remove()
                    }
                    bulletDestroyed = true
                    break
                }
            }

            if (bulletDestroyed) {
                bulletIterator.remove()
                continue
            }

            // 判斷是否擊中 Boss
            if (gameState.currentState == GameState.State.BOSS_INTRO) {
                boss?.let { b ->
                    if (RectF.intersects(bulletBox, b.getBoundingBox())) {
                        b.hp -= bullet.damage
                        createExplosionParticles(bullet.x, bullet.y, Color.WHITE, 4)
                        soundVibrationHelper.vibrate(30)
                        
                        if (b.hp <= 0) {
                            createExplosionParticles(b.x, b.y, Color.RED, 30)
                            soundVibrationHelper.playExplodeSound()
                        }
                        bulletIterator.remove()
                    }
                }
            }
        }

        // 2. 敵方子彈 對 玩家
        if (!p.isInvincible()) {
            val pBox = p.getBoundingBox()
            val bIterator = bullets.iterator()
            while (bIterator.hasNext()) {
                val bullet = bIterator.next()
                if (bullet.isPlayerOwned) continue // 玩家自己的子彈

                if (RectF.intersects(bullet.getBoundingBox(), pBox)) {
                    damagePlayer()
                    bIterator.remove()
                    break
                }
            }
        }

        // 3. 敵機本體 對 玩家
        if (!p.isInvincible()) {
            val pBox = p.getBoundingBox()
            val enemyIterator = enemies.iterator()
            while (enemyIterator.hasNext()) {
                val enemy = enemyIterator.next()
                if (RectF.intersects(enemy.getBoundingBox(), pBox)) {
                    // 扣血且撞毀敵機
                    createExplosionParticles(enemy.x, enemy.y, Color.YELLOW, 15)
                    soundVibrationHelper.playExplodeSound()
                    damagePlayer()
                    enemyIterator.remove()
                    break
                }
            }
        }

        // 4. Boss 本體 對 玩家
        if (!p.isInvincible() && gameState.currentState == GameState.State.BOSS_INTRO) {
            boss?.let { b ->
                if (RectF.intersects(b.getBoundingBox(), p.getBoundingBox())) {
                    damagePlayer()
                }
            }
        }
    }

    // 生成爆炸粒子效果
    private fun createExplosionParticles(cx: Float, cy: Float, color: Int, count: Int) {
        for (i in 0 until count) {
            val angle = Math.random() * 2.0 * Math.PI
            val speed = 100f + Math.random().toFloat() * 300f
            val vx = (cos(angle) * speed).toFloat()
            val vy = (sin(angle) * speed).toFloat()
            val life = 15 + (Math.random() * 15).toInt()
            particles.add(Particle(cx, cy, vx, vy, color, life, life))
        }
    }

    // 繪製畫布
    private fun draw() {
        if (!holder.surface.isValid) return

        val canvas = holder.lockCanvas() ?: return

        // 畫面微小震動以增強反彈與大招視覺衝擊
        val isShaking = reboundScreenShakeTimer > 0
        if (isShaking) {
            canvas.save()
            val rx = (Math.random() * 16 - 8).toFloat()
            val ry = (Math.random() * 16 - 8).toFloat()
            canvas.translate(rx, ry)
        }

        // 1. 清除螢幕 (繪製夜空黑色背景)
        canvas.drawColor(Color.parseColor("#0D1117"))

        // 2. 繪製星空視差背景
        paint.reset()
        paint.color = Color.WHITE
        paint.style = Paint.Style.FILL
        for (star in starfield) {
            // 根據不同層級調整星星透明度，營造立體感
            paint.alpha = if (star.speed > 100f) 255 else if (star.speed > 60f) 180 else 100
            canvas.drawCircle(star.x, star.y, star.radius, paint)
        }

        // 3. 繪製爆炸粒子
        paint.reset()
        paint.style = Paint.Style.FILL
        for (part in particles) {
            paint.color = part.color
            // 粒子淡出
            paint.alpha = (part.life.toFloat() / part.maxLife * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(part.x, part.y, 6f, paint)
        }

        // 4. 根據狀態繪製遊戲主體
        when (gameState.currentState) {
            GameState.State.START -> drawStartScreen(canvas)
            GameState.State.PLAYING, GameState.State.BOSS_INTRO -> {
                // 繪製子彈
                for (bullet in bullets) {
                    bullet.draw(canvas)
                }

                // 繪製普通敵機
                for (enemy in enemies) {
                    enemy.draw(canvas)
                }

                // 繪製 Boss (雷射會被畫在 Boss 身後)
                if (gameState.currentState == GameState.State.BOSS_INTRO) {
                    boss?.draw(canvas)
                }

                // 繪製玩家飛機
                player?.draw(canvas)

                // 繪製玩家的反彈多重衝擊波光環 (視覺衝擊特化)
                if (isDrawingReboundRing) {
                    player?.let { p ->
                        paint.reset()
                        paint.style = Paint.Style.STROKE
                        
                        // 1. 外環 (霓虹紫)
                        paint.strokeWidth = 8f * (1f - (reboundRingRadius / reboundRingMaxRadius))
                        paint.color = Color.parseColor("#E040FB")
                        paint.alpha = ((1f - (reboundRingRadius / reboundRingMaxRadius)) * 255).toInt().coerceIn(0, 255)
                        canvas.drawCircle(p.x, p.y, reboundRingRadius, paint)
                        
                        // 2. 中環 (青色)
                        val midRadius = reboundRingRadius * 0.8f
                        paint.strokeWidth = 12f * (1f - (midRadius / reboundRingMaxRadius))
                        paint.color = Color.parseColor("#00E5FF")
                        paint.alpha = ((1f - (midRadius / reboundRingMaxRadius)) * 180).toInt().coerceIn(0, 255)
                        canvas.drawCircle(p.x, p.y, midRadius, paint)
                        
                        // 3. 內環 (白色強光核心)
                        val innerRadius = reboundRingRadius * 0.6f
                        paint.strokeWidth = 16f * (1f - (innerRadius / reboundRingMaxRadius))
                        paint.color = Color.WHITE
                        paint.alpha = ((1f - (innerRadius / reboundRingMaxRadius)) * 120).toInt().coerceIn(0, 255)
                        canvas.drawCircle(p.x, p.y, innerRadius, paint)
                    }
                }

                // 繪製 UI (HUD)
                drawHUD(canvas)

                // 繪製大招發動時的全螢幕閃爍 (白光)
                if (screenFlashTimer > 0) {
                    paint.reset()
                    paint.color = Color.WHITE
                    paint.alpha = ((screenFlashTimer.toFloat() / screenFlashDuration) * 120).toInt().coerceIn(0, 255)
                    canvas.drawRect(0f, 0f, screenWidth, screenHeight, paint)
                }
            }
            GameState.State.VICTORY -> drawVictoryScreen(canvas)
            GameState.State.GAME_OVER -> drawGameOverScreen(canvas)
        }

        if (isShaking) {
            canvas.restore()
        }
        holder.unlockCanvasAndPost(canvas)
    }

    // 繪製抬頭顯示 HUD
    private fun drawHUD(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        paint.textSize = 50f
        paint.color = Color.WHITE

        // 1. 分數
        canvas.drawText("SCORE: ${gameState.score}", 50f, 80f, paint)

        // 2. 玩家生命 (用精緻的 ❤️ 形圖案繪製)
        paint.color = Color.parseColor("#FF1744")
        paint.textSize = 45f
        var startHeartX = 50f
        val startHeartY = 140f
        for (i in 0 until gameState.lives) {
            canvas.drawText("❤️", startHeartX, startHeartY, paint)
            startHeartX += 60f
        }

        // 3. 反彈技能冷卻狀態 (左下角繪製圓環與百分比)
        paint.reset()
        paint.isAntiAlias = true
        paint.textSize = 35f
        paint.color = Color.parseColor("#B0BEC5")
        
        val progress = sensorHelper?.getCooldownProgress() ?: 1f
        val isReady = progress >= 1f
        
        paint.color = if (isReady) Color.parseColor("#E040FB") else Color.GRAY
        canvas.drawText("SHAKE FOR REBOUND", 50f, screenHeight - 80f, paint)
        
        // 繪製冷卻條
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        canvas.drawLine(50f, screenHeight - 60f, 250f, screenHeight - 60f, paint)
        paint.color = Color.parseColor("#E040FB")
        canvas.drawLine(50f, screenHeight - 60f, 50f + 200f * progress, screenHeight - 60f, paint)

        // 4. 右下角大招按鈕 (圓形發光按鈕)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        
        // 根據大招是否有剩餘，調整按鈕顏色
        if (gameState.ultimateBombs > 0) {
            // 發光漸層
            val bombShader = LinearGradient(
                bombButtonCenterX, bombButtonCenterY - bombButtonRadius,
                bombButtonCenterX, bombButtonCenterY + bombButtonRadius,
                intArrayOf(Color.parseColor("#FF6D00"), Color.parseColor("#FFAB00")),
                null, Shader.TileMode.CLAMP
            )
            paint.shader = bombShader
        } else {
            paint.color = Color.DKGRAY
        }
        canvas.drawCircle(bombButtonCenterX, bombButtonCenterY, bombButtonRadius, paint)
        paint.shader = null

        // 按鈕邊框
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = Color.WHITE
        canvas.drawCircle(bombButtonCenterX, bombButtonCenterY, bombButtonRadius, paint)

        // 大招文字 "BOMB"
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = 40f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("BOMB", bombButtonCenterX, bombButtonCenterY + 5f, paint)
        
        // 大招個數
        paint.textSize = 30f
        canvas.drawText("x${gameState.ultimateBombs}", bombButtonCenterX, bombButtonCenterY + 45f, paint)

        // 5. Boss 血條 (僅在 BOSS_INTRO 且 Boss 存在時)
        if (gameState.currentState == GameState.State.BOSS_INTRO) {
            boss?.let { b ->
                paint.reset()
                paint.isAntiAlias = true
                
                // 血條外殼 (黑色)
                val barWidth = screenWidth * 0.5f
                val barHeight = 25f
                val barLeft = (screenWidth - barWidth) / 2
                val barTop = 50f
                paint.color = Color.DKGRAY
                canvas.drawRect(barLeft, barTop, barLeft + barWidth, barTop + barHeight, paint)

                // 血條填充 (紅色/漸變)
                val hpRatio = b.hp.toFloat() / b.maxHp
                paint.color = Color.parseColor("#FF1744")
                canvas.drawRect(barLeft, barTop, barLeft + barWidth * hpRatio, barTop + barHeight, paint)

                // 邊框
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.WHITE
                canvas.drawRect(barLeft, barTop, barLeft + barWidth, barTop + barHeight, paint)

                // Boss 名稱
                paint.reset()
                paint.isAntiAlias = true
                paint.color = Color.WHITE
                paint.textSize = 35f
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("雷霆母艦 Thunder Carrier", screenWidth / 2, barTop - 10f, paint)
            }
        }
    }

    // 繪製開始畫面
    private fun drawStartScreen(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.parseColor("#00E5FF")
        paint.textSize = 100f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("反彈空戰: Sky Rebound", screenWidth / 2, screenHeight / 2 - 80f, paint)

        paint.color = Color.WHITE
        paint.textSize = 45f
        canvas.drawText("TAP TO START", screenWidth / 2, screenHeight / 2 + 50f, paint)

        paint.color = Color.parseColor("#B0BEC5")
        paint.textSize = 30f
        canvas.drawText("Drag plane to move & auto-fire. Shake phone to REBOUND bullets!", screenWidth / 2, screenHeight / 2 + 150f, paint)
    }

    // 繪製勝利畫面
    private fun drawVictoryScreen(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.GREEN
        paint.textSize = 110f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("MISSION ACCOMPLISHED", screenWidth / 2, screenHeight / 2 - 60f, paint)

        paint.color = Color.WHITE
        paint.textSize = 50f
        canvas.drawText("FINAL SCORE: ${gameState.score}", screenWidth / 2, screenHeight / 2 + 40f, paint)
        canvas.drawText("TAP TO PLAY AGAIN", screenWidth / 2, screenHeight / 2 + 130f, paint)
    }

    // 繪製失敗畫面
    private fun drawGameOverScreen(canvas: Canvas) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.RED
        paint.textSize = 120f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("GAME OVER", screenWidth / 2, screenHeight / 2 - 60f, paint)

        paint.color = Color.WHITE
        paint.textSize = 50f
        canvas.drawText("FINAL SCORE: ${gameState.score}", screenWidth / 2, screenHeight / 2 + 40f, paint)
        canvas.drawText("TAP TO RESTART", screenWidth / 2, screenHeight / 2 + 130f, paint)
    }

    // 處理螢幕觸控輸入
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) return false

        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                when (gameState.currentState) {
                    GameState.State.START -> {
                        pendingStartGame = true
                    }
                    GameState.State.VICTORY, GameState.State.GAME_OVER -> {
                        pendingRestart = true
                    }
                    GameState.State.PLAYING, GameState.State.BOSS_INTRO -> {
                        // 檢查是否點擊到大招按鈕
                        val dx = x - bombButtonCenterX
                        val dy = y - bombButtonCenterY
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist <= bombButtonRadius) {
                            pendingUltimateBomb = true
                        } else {
                            isTouching = true
                            touchX = x
                            touchY = y
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (gameState.currentState == GameState.State.PLAYING ||
                    gameState.currentState == GameState.State.BOSS_INTRO) {
                    touchX = x
                    touchY = y
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isTouching = false
            }
        }
        return true
    }
}
