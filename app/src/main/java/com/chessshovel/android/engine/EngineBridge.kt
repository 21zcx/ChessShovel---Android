package com.chessshovel.android.engine

import android.content.Context
import android.webkit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class EngineResult(
    val bestMove: String,       // e.g. "e2e4"
    val ponder: String = "",
    val evalCp: Int = 0,        // centipawns, positive = white winning
    val mateIn: Int? = null,    // null if no forced mate
    val depth: Int = 0,
    val wdl: Triple<Int, Int, Int>? = null,  // win/draw/loss
    val topMoves: List<TopMove> = emptyList(),
    val classification: MoveClass = MoveClass.NORMAL,
)

data class TopMove(
    val uci: String,
    val evalCp: Int,
    val mateIn: Int? = null,
    val rank: Int,
)

enum class MoveClass(val label: String, val color: Long) {
    BRILLIANT("!!", 0xFFAB8DFF),
    GREAT("!",      0xFF7B5CFA),
    BEST("★",       0xFF65D9E0),
    GOOD("",        0xFF22C55E),
    NORMAL("",      0xFF65D9E0),
    INACCURACY("?", 0xFFF59E0B),
    MISTAKE("??",   0xFFEF8B3A),
    BLUNDER("???",  0xFFEF5B6B),
    FORCED("□",     0xFFAAAAAA),
}

data class MaiaResult(
    val move: String,
    val probability: Float,
    val topMoves: List<Pair<String, Float>> = emptyList(),
)

class EngineBridge(private val context: Context) {

    private var webView: WebView? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val reqCounter = AtomicInteger(0)
    private val pending = mutableMapOf<Int, CompletableDeferred<EngineResult>>()
    private var ready = false
    private val readyChannel = Channel<Unit>(1)

    // ── Stockfish config ──────────────────────────────────────────
    private var currentDepth = 16
    private var currentElo = 1800
    private var currentMultiPV = 3

    fun init() {
        scope.launch {
            webView = WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccessFromFileURLs = true
                    allowUniversalAccessFromFileURLs = true
                    domStorageEnabled = true
                    // Allow WASM
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }
                addJavascriptInterface(EngineJsInterface(), "ChessShovelEngine")
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(msg: ConsoleMessage): Boolean = false
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        // Page ready, Stockfish init fires from JS side
                    }
                }
                loadUrl("file:///android_asset/engine/stockfish.html")
            }
        }
    }

    private inner class EngineJsInterface {
        @JavascriptInterface
        fun onReady() {
            scope.launch {
                ready = true
                readyChannel.trySend(Unit)
            }
        }

        @JavascriptInterface
        fun onResult(json: String) {
            scope.launch {
                try {
                    val obj = JSONObject(json)
                    val reqId = obj.getInt("reqId")
                    val deferred = pending.remove(reqId) ?: return@launch

                    val topMovesArr = obj.optJSONArray("topMoves")
                    val topMoves = mutableListOf<TopMove>()
                    if (topMovesArr != null) {
                        for (i in 0 until topMovesArr.length()) {
                            val m = topMovesArr.getJSONObject(i)
                            topMoves.add(TopMove(
                                uci    = m.getString("uci"),
                                evalCp = m.optInt("evalCp", 0),
                                mateIn = if (m.has("mateIn")) m.getInt("mateIn") else null,
                                rank   = m.getInt("rank"),
                            ))
                        }
                    }

                    val wdlArr = obj.optJSONArray("wdl")
                    val wdl = if (wdlArr != null && wdlArr.length() == 3)
                        Triple(wdlArr.getInt(0), wdlArr.getInt(1), wdlArr.getInt(2))
                    else null

                    val result = EngineResult(
                        bestMove       = obj.optString("bestMove", ""),
                        ponder         = obj.optString("ponder", ""),
                        evalCp         = obj.optInt("evalCp", 0),
                        mateIn         = if (obj.has("mateIn")) obj.getInt("mateIn") else null,
                        depth          = obj.optInt("depth", 0),
                        wdl            = wdl,
                        topMoves       = topMoves,
                        classification = classifyMove(obj.optInt("evalCp", 0), obj.optInt("prevEvalCp", 0)),
                    )
                    deferred.complete(result)
                } catch (e: Exception) {
                    // ignore malformed result
                }
            }
        }

        @JavascriptInterface
        fun onError(msg: String) {
            scope.launch {
                pending.values.forEach { it.cancel(CancellationException(msg)) }
                pending.clear()
            }
        }
    }

    suspend fun analyze(
        fen: String,
        depth: Int = currentDepth,
        elo: Int = currentElo,
        multiPV: Int = currentMultiPV,
        playingStyle: String = "balanced",
    ): EngineResult {
        if (!ready) readyChannel.receive()

        val id = reqCounter.incrementAndGet()
        val deferred = CompletableDeferred<EngineResult>()
        pending[id] = deferred

        val js = buildString {
            append("ChessShovelSF.analyze({")
            append("reqId:$id,")
            append("fen:'${fen.replace("'", "\\'")}',")
            append("depth:$depth,")
            append("elo:$elo,")
            append("multiPV:$multiPV,")
            append("style:'$playingStyle'")
            append("})")
        }

        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript(js, null)
        }

        return withTimeoutOrNull(10_000L) { deferred.await() }
            ?: EngineResult(bestMove = "")
    }

    fun stopAnalysis() {
        scope.launch(Dispatchers.Main) {
            webView?.evaluateJavascript("ChessShovelSF.stop()", null)
        }
        pending.values.forEach { it.cancel() }
        pending.clear()
    }

    fun setElo(elo: Int)       { currentElo = elo }
    fun setDepth(depth: Int)   { currentDepth = depth }
    fun setMultiPV(n: Int)     { currentMultiPV = n }

    fun destroy() {
        scope.cancel()
        webView?.destroy()
        webView = null
    }

    // ── Move classification (matches ChessShovel browser logic) ──
    private fun classifyMove(evalCp: Int, prevEvalCp: Int): MoveClass {
        val loss = prevEvalCp - evalCp  // centipawn loss from previous position
        return when {
            loss <= -150 -> MoveClass.BRILLIANT
            loss <= -50  -> MoveClass.GREAT
            loss <= 0    -> MoveClass.BEST
            loss <= 20   -> MoveClass.GOOD
            loss <= 50   -> MoveClass.NORMAL
            loss <= 100  -> MoveClass.INACCURACY
            loss <= 200  -> MoveClass.MISTAKE
            else         -> MoveClass.BLUNDER
        }
    }
}
