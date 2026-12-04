package com.chessshovel.android.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chessshovel_config")

data class AppConfig(
    // Engine
    val enabled: Boolean = true,
    val mode: String = "best",           // best | top3 | human
    val depth: Int = 16,
    val stockfishElo: Int = 1800,
    val humanMode: Boolean = false,
    val humanStyle: String = "map",      // map | cube
    val maiaEnabled: Boolean = false,
    val maiaRating: Int = 1500,
    val maiaArrows: Boolean = false,

    // Display
    val arrowStyle: String = "arrow",    // arrow | thin | thick | squares | cube | gradient
    val arrowCount: Int = 3,
    val arrowColor: String = "#65d9e0",
    val arrowOpacity: Float = 0.85f,
    val showEval: Boolean = true,
    val evalBar: Boolean = true,
    val panel: Boolean = true,
    val wdl: Boolean = true,
    val classify: Boolean = true,
    val visualsEnabled: Boolean = true,
    val cubeColor: String = "#29d28b",

    // Human mode colors
    val humanSafeColor: String = "#22c55e",
    val humanUnsafeColor: String = "#ef5b6b",
    val humanSelectedColor: String = "#f5c451",

    // Alerts
    val forkMode: Boolean = false,
    val brilliantMode: Boolean = true,
    val brilliantMarker: Boolean = true,
    val brilliantVoice: Boolean = false,
    val mateAlertEnabled: Boolean = true,

    // Auto
    val autoStealth: Boolean = false,

    // Playing style
    val playingStyle: String = "balanced", // balanced | aggressive | defensive

    // Board calibration (mobile-specific)
    val boardSkin: String = "auto",       // auto | chessdotcom | lichess | chess24
    val captureRegionX: Int = 0,
    val captureRegionY: Int = 0,
    val captureRegionW: Int = 0,
    val captureRegionH: Int = 0,
    val manualFen: String = "",
    val sideToMove: String = "auto",      // auto | w | b
    val castlingRights: String = "KQkq",

    // Opening mode
    val openingModeActive: Boolean = false,
    val openingId: String = "queens-gambit",
    val openingSide: String = "w",
    val openingStyle: String = "normal",

    // Gambit
    val gambitChoice: String = "",
    val gambitAutoApply: Boolean = false,

    // Explain
    val explainEnabled: Boolean = true,
    val explainBrilliant: Boolean = true,
    val explainMate: Boolean = true,

    // Screen effect
    val screenEffect: String = "none",

    // Orb position
    val orbX: Int = -1,
    val orbY: Int = -1,

    // Theme accent
    val appAccentColor: String = "#7b5cfa",
)

object ConfigKeys {
    val ENABLED             = booleanPreferencesKey("enabled")
    val MODE                = stringPreferencesKey("mode")
    val DEPTH               = intPreferencesKey("depth")
    val STOCKFISH_ELO       = intPreferencesKey("stockfishElo")
    val HUMAN_MODE          = booleanPreferencesKey("humanMode")
    val HUMAN_STYLE         = stringPreferencesKey("humanStyle")
    val MAIA_ENABLED        = booleanPreferencesKey("maiaEnabled")
    val MAIA_RATING         = intPreferencesKey("maiaRating")
    val MAIA_ARROWS         = booleanPreferencesKey("maiaArrows")
    val ARROW_STYLE         = stringPreferencesKey("arrowStyle")
    val ARROW_COUNT         = intPreferencesKey("arrowCount")
    val ARROW_COLOR         = stringPreferencesKey("arrowColor")
    val ARROW_OPACITY       = floatPreferencesKey("arrowOpacity")
    val SHOW_EVAL           = booleanPreferencesKey("showEval")
    val EVAL_BAR            = booleanPreferencesKey("evalBar")
    val PANEL               = booleanPreferencesKey("panel")
    val WDL                 = booleanPreferencesKey("wdl")
    val CLASSIFY            = booleanPreferencesKey("classify")
    val VISUALS_ENABLED     = booleanPreferencesKey("visualsEnabled")
    val FORK_MODE           = booleanPreferencesKey("forkMode")
    val BRILLIANT_MODE      = booleanPreferencesKey("brilliantMode")
    val MATE_ALERT          = booleanPreferencesKey("mateAlertEnabled")
    val AUTO_STEALTH        = booleanPreferencesKey("autoStealth")
    val PLAYING_STYLE       = stringPreferencesKey("playingStyle")
    val BOARD_SKIN          = stringPreferencesKey("boardSkin")
    val SIDE_TO_MOVE        = stringPreferencesKey("sideToMove")
    val MANUAL_FEN          = stringPreferencesKey("manualFen")
    val OPENING_MODE        = booleanPreferencesKey("openingModeActive")
    val OPENING_ID          = stringPreferencesKey("openingId")
    val OPENING_SIDE        = stringPreferencesKey("openingSide")
    val GAMBIT_CHOICE       = stringPreferencesKey("gambitChoice")
    val EXPLAIN_ENABLED     = booleanPreferencesKey("explainEnabled")
    val SCREEN_EFFECT       = stringPreferencesKey("screenEffect")
    val ORB_X               = intPreferencesKey("orbX")
    val ORB_Y               = intPreferencesKey("orbY")
    val APP_ACCENT_COLOR    = stringPreferencesKey("appAccentColor")
    val CAPTURE_REGION_X    = intPreferencesKey("captureRegionX")
    val CAPTURE_REGION_Y    = intPreferencesKey("captureRegionY")
    val CAPTURE_REGION_W    = intPreferencesKey("captureRegionW")
    val CAPTURE_REGION_H    = intPreferencesKey("captureRegionH")
}

class ConfigStore(private val context: Context) {

    val configFlow: Flow<AppConfig> = context.dataStore.data.map { prefs ->
        AppConfig(
            enabled          = prefs[ConfigKeys.ENABLED] ?: true,
            mode             = prefs[ConfigKeys.MODE] ?: "best",
            depth            = prefs[ConfigKeys.DEPTH] ?: 16,
            stockfishElo     = prefs[ConfigKeys.STOCKFISH_ELO] ?: 1800,
            humanMode        = prefs[ConfigKeys.HUMAN_MODE] ?: false,
            humanStyle       = prefs[ConfigKeys.HUMAN_STYLE] ?: "map",
            maiaEnabled      = prefs[ConfigKeys.MAIA_ENABLED] ?: false,
            maiaRating       = prefs[ConfigKeys.MAIA_RATING] ?: 1500,
            maiaArrows       = prefs[ConfigKeys.MAIA_ARROWS] ?: false,
            arrowStyle       = prefs[ConfigKeys.ARROW_STYLE] ?: "arrow",
            arrowCount       = prefs[ConfigKeys.ARROW_COUNT] ?: 3,
            arrowColor       = prefs[ConfigKeys.ARROW_COLOR] ?: "#65d9e0",
            arrowOpacity     = prefs[ConfigKeys.ARROW_OPACITY] ?: 0.85f,
            showEval         = prefs[ConfigKeys.SHOW_EVAL] ?: true,
            evalBar          = prefs[ConfigKeys.EVAL_BAR] ?: true,
            panel            = prefs[ConfigKeys.PANEL] ?: true,
            wdl              = prefs[ConfigKeys.WDL] ?: true,
            classify         = prefs[ConfigKeys.CLASSIFY] ?: true,
            visualsEnabled   = prefs[ConfigKeys.VISUALS_ENABLED] ?: true,
            forkMode         = prefs[ConfigKeys.FORK_MODE] ?: false,
            brilliantMode    = prefs[ConfigKeys.BRILLIANT_MODE] ?: true,
            mateAlertEnabled = prefs[ConfigKeys.MATE_ALERT] ?: true,
            autoStealth      = prefs[ConfigKeys.AUTO_STEALTH] ?: false,
            playingStyle     = prefs[ConfigKeys.PLAYING_STYLE] ?: "balanced",
            boardSkin        = prefs[ConfigKeys.BOARD_SKIN] ?: "auto",
            sideToMove       = prefs[ConfigKeys.SIDE_TO_MOVE] ?: "auto",
            manualFen        = prefs[ConfigKeys.MANUAL_FEN] ?: "",
            openingModeActive = prefs[ConfigKeys.OPENING_MODE] ?: false,
            openingId        = prefs[ConfigKeys.OPENING_ID] ?: "queens-gambit",
            openingSide      = prefs[ConfigKeys.OPENING_SIDE] ?: "w",
            gambitChoice     = prefs[ConfigKeys.GAMBIT_CHOICE] ?: "",
            explainEnabled   = prefs[ConfigKeys.EXPLAIN_ENABLED] ?: true,
            screenEffect     = prefs[ConfigKeys.SCREEN_EFFECT] ?: "none",
            orbX             = prefs[ConfigKeys.ORB_X] ?: -1,
            orbY             = prefs[ConfigKeys.ORB_Y] ?: -1,
            appAccentColor   = prefs[ConfigKeys.APP_ACCENT_COLOR] ?: "#7b5cfa",
            captureRegionX   = prefs[ConfigKeys.CAPTURE_REGION_X] ?: 0,
            captureRegionY   = prefs[ConfigKeys.CAPTURE_REGION_Y] ?: 0,
            captureRegionW   = prefs[ConfigKeys.CAPTURE_REGION_W] ?: 0,
            captureRegionH   = prefs[ConfigKeys.CAPTURE_REGION_H] ?: 0,
        )
    }

    suspend fun update(block: suspend (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    suspend fun setEnabled(v: Boolean)        = update { it[ConfigKeys.ENABLED] = v }
    suspend fun setMode(v: String)            = update { it[ConfigKeys.MODE] = v }
    suspend fun setDepth(v: Int)              = update { it[ConfigKeys.DEPTH] = v }
    suspend fun setStockfishElo(v: Int)       = update { it[ConfigKeys.STOCKFISH_ELO] = v }
    suspend fun setHumanMode(v: Boolean)      = update { it[ConfigKeys.HUMAN_MODE] = v }
    suspend fun setMaiaEnabled(v: Boolean)    = update { it[ConfigKeys.MAIA_ENABLED] = v }
    suspend fun setArrowStyle(v: String)      = update { it[ConfigKeys.ARROW_STYLE] = v }
    suspend fun setArrowCount(v: Int)         = update { it[ConfigKeys.ARROW_COUNT] = v }
    suspend fun setArrowColor(v: String)      = update { it[ConfigKeys.ARROW_COLOR] = v }
    suspend fun setShowEval(v: Boolean)       = update { it[ConfigKeys.SHOW_EVAL] = v }
    suspend fun setEvalBar(v: Boolean)        = update { it[ConfigKeys.EVAL_BAR] = v }
    suspend fun setForkMode(v: Boolean)       = update { it[ConfigKeys.FORK_MODE] = v }
    suspend fun setBrilliantMode(v: Boolean)  = update { it[ConfigKeys.BRILLIANT_MODE] = v }
    suspend fun setSideToMove(v: String)      = update { it[ConfigKeys.SIDE_TO_MOVE] = v }
    suspend fun setManualFen(v: String)       = update { it[ConfigKeys.MANUAL_FEN] = v }
    suspend fun setBoardSkin(v: String)       = update { it[ConfigKeys.BOARD_SKIN] = v }
    suspend fun setOrbPosition(x: Int, y: Int) = update {
        it[ConfigKeys.ORB_X] = x; it[ConfigKeys.ORB_Y] = y
    }
    suspend fun setCaptureRegion(x: Int, y: Int, w: Int, h: Int) = update {
        it[ConfigKeys.CAPTURE_REGION_X] = x
        it[ConfigKeys.CAPTURE_REGION_Y] = y
        it[ConfigKeys.CAPTURE_REGION_W] = w
        it[ConfigKeys.CAPTURE_REGION_H] = h
    }
}
