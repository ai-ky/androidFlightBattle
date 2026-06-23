package com.reboundgame.skyrebound

class GameState {
    enum class State {
        START,
        PLAYING,
        BOSS_INTRO,
        VICTORY,
        GAME_OVER
    }

    var currentState: State = State.START
    var score: Int = 0
    var lives: Int = 3
    var ultimateBombs: Int = 3
    
    // 遊戲時間統計 (毫秒)
    var gameTimeMs: Long = 0
    
    fun reset() {
        currentState = State.PLAYING
        score = 0
        lives = 3
        ultimateBombs = 3
        gameTimeMs = 0
    }
}
