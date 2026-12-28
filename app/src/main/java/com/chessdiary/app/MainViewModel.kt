package com.chessdiary.app

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.lifecycle.AndroidViewModel
import androidx.room.withTransaction
import androidx.lifecycle.viewModelScope
import com.chessdiary.app.analysis.AnalysisCodec
import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisRequest
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.BoardOutcome
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.ChessMove
import com.chessdiary.app.analysis.GameAnalyzer
import com.chessdiary.app.analysis.OpeningBook
import com.chessdiary.app.analysis.PgnBuilder
import com.chessdiary.app.analysis.PgnParser
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.analysis.WhiteEval
import com.chessdiary.app.analysis.parseSquare
import com.chessdiary.app.data.ChessComClient
import com.chessdiary.app.data.FetchedGame
import com.chessdiary.app.data.db.SavedGameEntity
import com.chessdiary.app.engine.MoveChoiceCandidate
import com.chessdiary.app.engine.UciEngine
import com.chessdiary.app.engine.findMateInOne
import com.chessdiary.app.engine.selectSoftmaxMove
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors

const val BOARD_MODE_ENGINE = "engine"
const val BOARD_MODE_HUMAN = "human"
const val MIN_BOARD_ELO = 800
const val MAX_BOARD_ELO = 3190
const val BOARD_ELO_STEP = 50
const val DEFAULT_BOARD_ELO = 1800

fun snapBoardElo(value: Int): Int {
    val clamped = value.coerceIn(MIN_BOARD_ELO, MAX_BOARD_ELO)
    val offset = clamped - MIN_BOARD_ELO
    val snappedOffset = ((offset + BOARD_ELO_STEP / 2) / BOARD_ELO_STEP) * BOARD_ELO_STEP
    return (MIN_BOARD_ELO + snappedOffset).coerceIn(MIN_BOARD_ELO, MAX_BOARD_ELO)
}

data class ChessComUiState(
    val username: String = "",
    val loading: Boolean = false,
    val games: List<FetchedGame> = emptyList(),
    val error: String? = null,
    val searched: Boolean = false,
)

data class PgnUiState(
    val text: String = "",
    val perspective: String = SIDE_WHITE,
    val error: String? = null,
)

data class PromotionPrompt(
    val from: Int,
    val to: Int,
    val moves: List<ChessMove>,
)

data class BoardEval(
    val fen: String,
    val evalText: String,
    val winWhite: Double,
    val bestMoveUci: String?,
    val depth: Int,
    val terminal: Boolean = false,
)

/** Live review evaluation shared by the eval bar, eval label and win-chance label. */
data class ReviewEvalState(
    val fen: String? = null,
    val eval: WhiteEval? = null,
    val loading: Boolean = false,
)

data class BoardState(
    val moves: List<String> = emptyList(),
    val sanMoves: List<String> = emptyList(),
    val viewPly: Int = 0,
    val board: ChessBoard = ChessBoard.fromFen(ChessBoard.START_FEN),
    val flipped: Boolean = false,
    val selected: Int? = null,
    val targets: List<ChessMove> = emptyList(),
    val promotion: PromotionPrompt? = null,
    val liveEval: BoardEval? = null,
    val evaluating: Boolean = false,
    val error: String? = null,
    val perspective: String = SIDE_WHITE,
    val mode: String = BOARD_MODE_ENGINE,
    val playerSide: String = SIDE_WHITE,
    val engineElo: Int = DEFAULT_BOARD_ELO,
    val clockTimeControl: String = DEFAULT_CLOCK_TIME_CONTROL,
    val clockCustomMinutes: Int = DEFAULT_CUSTOM_CLOCK_MINUTES,
    val clockIncrementEnabled: Boolean = false,
    val clockIncrementOption: String = DEFAULT_CLOCK_INCREMENT_OPTION,
    val clockCustomIncrementSeconds: Int = DEFAULT_CUSTOM_INCREMENT_SECONDS,
    val clock: BoardClockState = BoardClockState(),
)

sealed interface AnalysisState {
    data object Idle : AnalysisState
    data class Running(
        val title: String,
        val current: Int,
        val total: Int,
        val message: String,
    ) : AnalysisState

    data class Completed(val gameId: String) : AnalysisState
    data class Failed(val title: String, val message: String) : AnalysisState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = (application as ChessDiaryApp).database
    private val prefs = application.getSharedPreferences("chess_diary_settings", Context.MODE_PRIVATE)
    private val engine = UciEngine(File(application.applicationInfo.nativeLibraryDir, "libstockfish.so"))
    private val engineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "chess-diary-stockfish").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val openingBook = OpeningBook.cachedOrNull {
        application.assets.open(OpeningBook.assetName)
    }
    private val analyzer = GameAnalyzer(engine, openingBook)
    private val chessComClient = ChessComClient()
    private val moveFeedback = MoveFeedback(application)
    private val haptics = HapticManager(application, { _hapticsEnabled.value })
    private val random = Random()

    private val _chessCom = MutableStateFlow(
        ChessComUiState(username = prefs.getString(KEY_CHESS_COM_USER, "").orEmpty())
    )
    val chessCom: StateFlow<ChessComUiState> = _chessCom.asStateFlow()

    private val _pgn = MutableStateFlow(PgnUiState())
    val pgn: StateFlow<PgnUiState> = _pgn.asStateFlow()

    private val _board = MutableStateFlow(
        BoardState(
            engineElo = snapBoardElo(prefs.getInt(KEY_BOARD_ENGINE_ELO, DEFAULT_BOARD_ELO)),
            clockTimeControl = prefs.getString(KEY_BOARD_CLOCK_TIME_CONTROL, DEFAULT_CLOCK_TIME_CONTROL)
                ?.takeIf { it in CLOCK_TIME_CONTROLS }
                ?: DEFAULT_CLOCK_TIME_CONTROL,
            clockCustomMinutes = prefs.getInt(KEY_BOARD_CLOCK_CUSTOM_MINUTES, DEFAULT_CUSTOM_CLOCK_MINUTES)
                .coerceIn(MIN_CUSTOM_CLOCK_MINUTES, MAX_CUSTOM_CLOCK_MINUTES),
            clockIncrementEnabled = prefs.getBoolean(KEY_BOARD_CLOCK_INCREMENT_ENABLED, false),
            clockIncrementOption = prefs.getString(KEY_BOARD_CLOCK_INCREMENT_OPTION, DEFAULT_CLOCK_INCREMENT_OPTION)
                ?.takeIf { it in CLOCK_INCREMENT_OPTIONS }
                ?: DEFAULT_CLOCK_INCREMENT_OPTION,
            clockCustomIncrementSeconds = prefs.getInt(KEY_BOARD_CLOCK_CUSTOM_INCREMENT, DEFAULT_CUSTOM_INCREMENT_SECONDS)
                .coerceIn(MIN_CUSTOM_INCREMENT_SECONDS, MAX_CUSTOM_INCREMENT_SECONDS),
        )
    )
    val board: StateFlow<BoardState> = _board.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    private val _themeMode = MutableStateFlow(prefs.getString(KEY_THEME, "system") ?: "system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _glassUiEnabled = MutableStateFlow(prefs.getBoolean(KEY_GLASS_UI, false))
    val glassUiEnabled: StateFlow<Boolean> = _glassUiEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(prefs.getBoolean(KEY_HAPTICS, true))
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _soundEnabled = MutableStateFlow(prefs.getBoolean(KEY_SOUND, true))
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _engineDepth = MutableStateFlow(
        prefs.getInt(KEY_ENGINE_DEPTH, DEFAULT_ENGINE_DEPTH)
            .coerceIn(MIN_ENGINE_DEPTH, MAX_ENGINE_DEPTH)
    )
    val engineDepth: StateFlow<Int> = _engineDepth.asStateFlow()

    private val _boardSkinId = MutableStateFlow(
        prefs.getString(KEY_BOARD_SKIN, DEFAULT_BOARD_SKIN) ?: DEFAULT_BOARD_SKIN
    )
    val boardSkinId: StateFlow<String> = _boardSkinId.asStateFlow()

    val savedGames: StateFlow<List<SavedGameEntity>> = db.savedGameDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var fetchJob: Job? = null
    private var analysisJob: Job? = null
    private var liveEvalJob: Job? = null
    private var engineMoveJob: Job? = null
    private var boardClockJob: Job? = null
    private var reviewEvalJob: Job? = null
    private val reviewEvalCache = mutableMapOf<String, WhiteEval>()

    private val _reviewEval = MutableStateFlow(ReviewEvalState())
    val reviewEval: StateFlow<ReviewEvalState> = _reviewEval.asStateFlow()

    // ---------------------------------------------------------------- theme

    fun setThemeMode(mode: String) {
        val normalized = when (mode) {
            "light", "dark" -> mode
            else -> "system"
        }
        prefs.edit().putString(KEY_THEME, normalized).apply()
        _themeMode.value = normalized
    }

    fun toggleGlassUi() {
        val next = !_glassUiEnabled.value
        prefs.edit().putBoolean(KEY_GLASS_UI, next).apply()
        _glassUiEnabled.value = next
    }

    fun toggleHaptics() {
        val next = !_hapticsEnabled.value
        prefs.edit().putBoolean(KEY_HAPTICS, next).apply()
        _hapticsEnabled.value = next
        if (next) haptics.preview()
    }

    fun toggleSound() {
        val next = !_soundEnabled.value
        prefs.edit().putBoolean(KEY_SOUND, next).apply()
        _soundEnabled.value = next
    }

    fun setEngineDepth(depth: Int) {
        val clamped = depth.coerceIn(MIN_ENGINE_DEPTH, MAX_ENGINE_DEPTH)
        if (clamped == _engineDepth.value) return
        prefs.edit().putInt(KEY_ENGINE_DEPTH, clamped).apply()
        _engineDepth.value = clamped
        haptics.sliderTick()
    }

    fun setBoardSkin(id: String) {
        if (id.isBlank()) return
        prefs.edit().putString(KEY_BOARD_SKIN, id).apply()
        _boardSkinId.value = id
    }

    /** Light tick when the board picker settles on a different centred board. */
    fun onBoardPickerCenteredChanged() {
        haptics.softSliderTick()
    }

    /** Called from the UI lifecycle observer when the app leaves the foreground. */
    fun onAppBackground() {
        haptics.pause()
        pauseBoardClock()
    }

    /** Called from the UI lifecycle observer when the app returns. */
    fun onAppForeground() {
        haptics.resume()
    }

    // ------------------------------------------------------------ chess.com

    fun onUsernameChange(value: String) {
        prefs.edit().putString(KEY_CHESS_COM_USER, value).apply()
        _chessCom.update { it.copy(username = value, error = null) }
    }

    fun fetchChessCom() {
        if (_chessCom.value.loading) return
        val entered = _chessCom.value.username.trim()
        val username = entered.removePrefix("@").lowercase()
        if (username.isBlank()) {
            _chessCom.update { it.copy(error = "Enter a chess.com username.") }
            return
        }
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _chessCom.update {
                it.copy(loading = true, error = null, games = emptyList(), searched = false)
            }
            try {
                val games = chessComClient.fetchRecentGames(username, GAME_LIMIT)
                _chessCom.update {
                    it.copy(
                        loading = false,
                        games = games,
                        searched = true,
                        error = if (games.isEmpty()) "No chess games found for this user." else null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _chessCom.update {
                    it.copy(loading = false, searched = true, error = t.message ?: "Could not load games.")
                }
            }
        }
    }

    fun analyzeChessCom(game: FetchedGame) {
        val id = "chesscom-" + sha1(if (game.url.isNotBlank()) game.url else game.pgn).take(20)
        startAnalysis(
            AnalysisRequest(
                id = id,
                source = "chess.com",
                title = "${game.whiteName} vs ${game.blackName}",
                whiteName = game.whiteName,
                blackName = game.blackName,
                whiteRating = game.whiteRating,
                blackRating = game.blackRating,
                result = game.result,
                playedAt = game.endTime.takeIf { it > 0 } ?: nowSeconds(),
                pgn = game.pgn,
                perspective = game.userColor,
            )
        )
    }

    // ----------------------------------------------------------------- PGN

    fun onPgnChange(value: String) {
        _pgn.update { it.copy(text = value, error = null) }
    }

    fun onPgnPerspectiveChange(side: String) {
        _pgn.update { it.copy(perspective = side) }
    }

    fun analyzePgn() {
        val state = _pgn.value
        if (state.text.isBlank()) {
            _pgn.update { it.copy(error = "Paste a PGN first.") }
            return
        }
        val parsed = try {
            PgnParser.parse(state.text)
        } catch (t: Throwable) {
            _pgn.update { it.copy(error = t.message ?: "Could not read that PGN.") }
            return
        }
        if (parsed.moves.isEmpty()) {
            _pgn.update { it.copy(error = "No moves found in that PGN.") }
            return
        }
        val headers = parsed.headers
        val whiteName = headers["White"]?.trim()?.takeIf { it.isNotEmpty() } ?: "White"
        val blackName = headers["Black"]?.trim()?.takeIf { it.isNotEmpty() } ?: "Black"
        val title = if (whiteName == "White" && blackName == "Black") "Pasted PGN" else "$whiteName vs $blackName"
        val result = headers["Result"]?.takeIf { it in RESULTS } ?: "*"
        val id = "pgn-" + sha1(state.text.trim()).take(20)
        startAnalysis(
            AnalysisRequest(
                id = id,
                source = "PGN",
                title = title,
                whiteName = whiteName,
                blackName = blackName,
                whiteRating = headers["WhiteElo"]?.toIntOrNull(),
                blackRating = headers["BlackElo"]?.toIntOrNull(),
                result = result,
                playedAt = pgnPlayedAt(headers) ?: nowSeconds(),
                pgn = state.text,
                perspective = state.perspective,
            )
        )
    }

    // --------------------------------------------------------------- board

    fun ensureBoardEval() {
        val state = _board.value
        if (_analysisState.value is AnalysisState.Running) return
        if (state.evaluating) return
        if (state.liveEval?.fen == state.board.toFen()) return
        scheduleLiveEval(state)
    }

    fun setBoardMode(mode: String) {
        val normalized = if (mode == BOARD_MODE_HUMAN) BOARD_MODE_HUMAN else BOARD_MODE_ENGINE
        _board.update {
            it.copy(
                mode = normalized,
                selected = null,
                targets = emptyList(),
                promotion = null,
                error = null,
            )
        }
    }

    fun setBoardPlayerSide(side: String) {
        val normalized = if (side == SIDE_BLACK) SIDE_BLACK else SIDE_WHITE
        _board.update {
            it.copy(
                playerSide = normalized,
                flipped = normalized == SIDE_BLACK,
                selected = null,
                targets = emptyList(),
                promotion = null,
                error = null,
            )
        }
    }

    fun setBoardEngineElo(elo: Int) {
        val snapped = snapBoardElo(elo)
        if (snapped == _board.value.engineElo) return
        prefs.edit().putInt(KEY_BOARD_ENGINE_ELO, snapped).apply()
        _board.update { it.copy(engineElo = snapped) }
    }

    fun onEloSliderHaptic(view: View, atBoundary: Boolean) {
        haptics.eloSliderStep(view, atBoundary)
    }

    fun setBoardTimeControl(option: String) {
        val normalized = if (option in CLOCK_TIME_CONTROLS) option else DEFAULT_CLOCK_TIME_CONTROL
        prefs.edit().putString(KEY_BOARD_CLOCK_TIME_CONTROL, normalized).apply()
        _board.update { it.copy(clockTimeControl = normalized) }
    }

    fun setBoardCustomClockMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_CUSTOM_CLOCK_MINUTES, MAX_CUSTOM_CLOCK_MINUTES)
        prefs.edit().putInt(KEY_BOARD_CLOCK_CUSTOM_MINUTES, clamped).apply()
        _board.update { it.copy(clockTimeControl = "custom", clockCustomMinutes = clamped) }
    }

    fun setBoardClockIncrementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOARD_CLOCK_INCREMENT_ENABLED, enabled).apply()
        _board.update { it.copy(clockIncrementEnabled = enabled) }
    }

    fun setBoardClockIncrementOption(option: String) {
        val normalized = if (option in CLOCK_INCREMENT_OPTIONS) option else DEFAULT_CLOCK_INCREMENT_OPTION
        prefs.edit().putString(KEY_BOARD_CLOCK_INCREMENT_OPTION, normalized).apply()
        _board.update { it.copy(clockIncrementOption = normalized) }
    }

    fun setBoardCustomIncrementSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(MIN_CUSTOM_INCREMENT_SECONDS, MAX_CUSTOM_INCREMENT_SECONDS)
        prefs.edit().putInt(KEY_BOARD_CLOCK_CUSTOM_INCREMENT, clamped).apply()
        _board.update { it.copy(clockIncrementOption = "custom", clockCustomIncrementSeconds = clamped) }
    }

    fun pauseBoardClock() {
        val clock = _board.value.clock
        if (!clock.running) return
        val now = SystemClock.elapsedRealtime()
        stopBoardClockTicker()
        _board.update { current ->
            if (!current.clock.running) current else current.copy(clock = current.clock.pausedAt(now))
        }
    }

    fun resumeBoardClock() {
        val clock = _board.value.clock
        if (!clock.enabled || clock.finished || !clock.paused) return
        val now = SystemClock.elapsedRealtime()
        val resumed = clock.resumedAt(now)
        _board.update { it.copy(clock = resumed) }
        if (resumed.running) startBoardClockTicker()
    }

    fun toggleBoardClockPause() {
        val clock = _board.value.clock
        if (!clock.enabled || clock.finished) return
        if (clock.paused) resumeBoardClock() else pauseBoardClock()
    }

    fun leaveBoardGame() {
        stopBoardClockTicker()
        val clock = _board.value.clock
        if (clock.enabled && !clock.finished) {
            val now = SystemClock.elapsedRealtime()
            _board.update { it.copy(clock = it.clock.stopped(now)) }
        }
    }

    private fun startBoardClockTicker() {
        boardClockJob?.cancel()
        boardClockJob = viewModelScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val current = _board.value
                val clock = current.clock
                if (!clock.running) break
                val active = clock.activeSide ?: break
                if (clock.remainingMs(active, now) <= 0L) {
                    handleBoardClockTimeout(active, now)
                    break
                }
                _board.update { state ->
                    val latest = state.clock
                    if (latest.running && latest.runningSinceMs == clock.runningSinceMs && latest.activeSide == active) {
                        state.copy(clock = latest.copy(nowMs = now))
                    } else {
                        state
                    }
                }
                delay(100L)
            }
        }
    }

    private fun stopBoardClockTicker() {
        boardClockJob?.cancel()
        boardClockJob = null
    }

    private fun handleBoardClockTimeout(flaggedSide: String, now: Long) {
        val state = _board.value
        val clock = state.clock
        if (!clock.enabled || clock.finished) return
        stopBoardClockTicker()
        val outcome = timeoutOutcome(flaggedSide, state.board)
        _board.update { current ->
            if (!current.clock.enabled || current.clock.finished) {
                current
            } else {
                current.copy(
                    clock = current.clock.stopped(now, outcome),
                    selected = null,
                    targets = emptyList(),
                    promotion = null,
                )
            }
        }
    }

    private fun checkBoardClockLive(now: Long): Boolean {
        val state = _board.value
        val clock = state.clock
        if (!clock.enabled) return true
        if (clock.paused || clock.finished) return false
        val active = clock.activeSide ?: return true
        if (clock.remainingMs(active, now) <= 0L) {
            handleBoardClockTimeout(active, now)
            return false
        }
        return true
    }

    fun startBoardGame() {
        val state = _board.value
        liveEvalJob?.cancel()
        engineMoveJob?.cancel()
        engineMoveJob = null
        stopBoardClockTicker()
        val now = SystemClock.elapsedRealtime()
        val minutes = boardClockMinutes(state.clockTimeControl, state.clockCustomMinutes)
        val incrementSeconds = boardIncrementSeconds(
            state.clockIncrementEnabled,
            state.clockIncrementOption,
            state.clockCustomIncrementSeconds,
        )
        val newClock = if (state.mode == BOARD_MODE_HUMAN && minutes > 0) {
            startBoardClock(minutes, incrementSeconds, now)
        } else {
            BoardClockState()
        }
        val next = state.copy(
            moves = emptyList(),
            sanMoves = emptyList(),
            viewPly = 0,
            board = ChessBoard.fromFen(ChessBoard.START_FEN),
            flipped = state.playerSide == SIDE_BLACK,
            selected = null,
            targets = emptyList(),
            promotion = null,
            liveEval = null,
            evaluating = false,
            error = null,
            clock = newClock,
        )
        _board.value = next
        if (newClock.running) startBoardClockTicker()
        scheduleLiveEval(next)
    }

    /** Shared guards for any user interaction that changes the live board. */
    private fun canInteractWithBoard(state: BoardState): Boolean {
        if (_analysisState.value is AnalysisState.Running) return false
        if (state.promotion != null) return false
        if (state.mode == BOARD_MODE_ENGINE && sideToMove(state.board) != state.playerSide) return false
        if (state.clock.enabled) {
            if (state.clock.paused || state.clock.finished) return false
            if (!checkBoardClockLive(SystemClock.elapsedRealtime())) return false
        }
        return true
    }

    fun boardSelect(square: Int) {
        if (square !in 0..63) return
        val state = _board.value
        if (!canInteractWithBoard(state)) return
        val board = state.board
        val piece = board.pieceAt(square)
        val ownPiece = piece != '.' &&
            (if (board.sideToMove == 'w') piece.isUpperCase() else piece.isLowerCase())
        if (ownPiece) {
            val moves = board.legalMovesFrom(square)
            _board.update {
                it.copy(
                    selected = if (moves.isEmpty()) null else square,
                    targets = moves,
                    error = null,
                )
            }
        } else {
            _board.update { it.copy(selected = null, targets = emptyList()) }
        }
    }

    fun boardTap(square: Int) {
        if (square !in 0..63) return
        val state = _board.value
        if (!canInteractWithBoard(state)) return
        val board = state.board

        val selected = state.selected
        if (selected != null) {
            val candidates = state.targets.filter { it.to == square }
            if (candidates.isNotEmpty()) {
                if (candidates.any { it.promotion != null }) {
                    _board.update {
                        it.copy(
                            promotion = PromotionPrompt(selected, square, candidates.filter { m -> m.promotion != null }),
                            error = null,
                        )
                    }
                } else {
                    playBoardMove(candidates.first())
                }
                return
            }
            if (square == selected) {
                _board.update { it.copy(selected = null, targets = emptyList()) }
                return
            }
        }

        val piece = board.pieceAt(square)
        val ownPiece = piece != '.' &&
            (if (board.sideToMove == 'w') piece.isUpperCase() else piece.isLowerCase())
        if (ownPiece) {
            val moves = board.legalMovesFrom(square)
            _board.update {
                it.copy(
                    selected = if (moves.isEmpty()) null else square,
                    targets = moves,
                    error = null,
                )
            }
        } else {
            _board.update { it.copy(selected = null, targets = emptyList()) }
        }
    }

    fun choosePromotion(piece: Char) {
        val state = _board.value
        if (state.clock.enabled && (state.clock.paused || state.clock.finished)) return
        val prompt = state.promotion ?: return
        val move = prompt.moves.firstOrNull {
            it.promotion?.uppercaseChar() == piece.uppercaseChar()
        } ?: return
        playBoardMove(move)
    }

    fun cancelPromotion() {
        _board.update { it.copy(promotion = null) }
    }

    /**
     * Attempts a drag move from [from] to [to]. Resolves candidates from the
     * position itself instead of the cached selection, so a stale recomposition
     * can never reject a legal move. Returns true if the move was played or a
     * promotion choice was requested.
     */
    fun boardDragMove(from: Int, to: Int): Boolean {
        if (from !in 0..63 || to !in 0..63) return false
        val state = _board.value
        if (!canInteractWithBoard(state)) return false
        val candidates = state.board.legalMovesFrom(from).filter { it.to == to }
        if (candidates.isEmpty()) return false
        val promotionMoves = candidates.filter { it.promotion != null }
        if (promotionMoves.isNotEmpty()) {
            _board.update {
                it.copy(
                    promotion = PromotionPrompt(from, to, promotionMoves),
                    error = null,
                )
            }
            return true
        }
        return playBoardMove(candidates.first())
    }

    private fun playBoardMove(move: ChessMove): Boolean {
        val state = _board.value
        val now = SystemClock.elapsedRealtime()
        if (state.clock.enabled) {
            if (state.clock.paused || state.clock.finished) return false
            if (!checkBoardClockLive(now)) return false
        }
        val baseMoves = state.moves.take(state.viewPly)
        val baseSans = state.sanMoves.take(state.viewPly)
        val before = state.board
        val nextBoard = before.applyMove(move)
        val boardOutcome = nextBoard.outcome()
        val boardTerminal = boardOutcome != BoardOutcome.Ongoing
        val nextClock = if (state.clock.enabled) {
            stopBoardClockTicker()
            state.clock.afterMove(now, sideToMove(before), gameContinues = !boardTerminal)
        } else {
            state.clock
        }
        val newState = state.copy(
            moves = baseMoves + move.uci(),
            sanMoves = baseSans + before.san(move),
            viewPly = baseMoves.size + 1,
            board = nextBoard,
            selected = null,
            targets = emptyList(),
            promotion = null,
            liveEval = null,
            evaluating = false,
            error = null,
            clock = nextClock,
        )
        _board.value = newState
        if (newState.clock.running) startBoardClockTicker()
        val moverSide = sideToMove(before)
        val type = MoveFeedback.typeForMove(
            before = before,
            move = move,
            after = nextBoard,
            terminal = boardTerminal,
            isSelfMove = moverSide == state.playerSide,
        )
        moveFeedback.onMoveMade(
            soundEnabled = _soundEnabled.value,
            hapticsEnabled = _hapticsEnabled.value,
            type = type,
        )
        scheduleLiveEval(newState, knownOutcome = boardOutcome)
        return true
    }

    fun boardUndo() {
        val state = _board.value
        if (state.moves.isEmpty()) return
        if (state.clock.enabled && (state.clock.paused || state.clock.finished)) return
        var drop = 1
        if (state.mode == BOARD_MODE_ENGINE && state.moves.size > 1) {
            val afterOne = replayBoard(state.moves, state.moves.size - 1)
            if (sideToMove(afterOne) != state.playerSide) drop = 2
        }
        val newMoves = state.moves.dropLast(drop)
        val newSans = state.sanMoves.dropLast(drop)
        if (state.clock.enabled) {
            val now = SystemClock.elapsedRealtime()
            val newBoard = replayBoard(newMoves, newMoves.size)
            stopBoardClockTicker()
            val settled = state.clock.settled(now).copy(
                activeSide = sideToMove(newBoard),
                runningSinceMs = now,
                paused = false,
                finished = false,
                outcome = null,
                nowMs = now,
            )
            val newState = state.copy(
                moves = newMoves,
                sanMoves = newSans,
                viewPly = newMoves.size,
                board = newBoard,
                selected = null,
                targets = emptyList(),
                promotion = null,
                liveEval = null,
                evaluating = false,
                error = null,
                clock = settled,
            )
            _board.value = newState
            if (settled.running) startBoardClockTicker()
            scheduleLiveEval(newState)
            return
        }
        updateBoardView(
            state,
            moves = newMoves,
            sans = newSans,
            viewPly = newMoves.size,
        )
    }

    fun boardReset() {
        val state = _board.value
        if (state.clock.enabled) {
            liveEvalJob?.cancel()
            stopBoardClockTicker()
            val now = SystemClock.elapsedRealtime()
            val freshClock = startBoardClock(
                boardClockMinutes(state.clockTimeControl, state.clockCustomMinutes),
                boardIncrementSeconds(
                    state.clockIncrementEnabled,
                    state.clockIncrementOption,
                    state.clockCustomIncrementSeconds,
                ),
                now,
            )
            val newState = state.copy(
                moves = emptyList(),
                sanMoves = emptyList(),
                viewPly = 0,
                board = ChessBoard.fromFen(ChessBoard.START_FEN),
                selected = null,
                targets = emptyList(),
                promotion = null,
                liveEval = null,
                evaluating = false,
                error = null,
                clock = freshClock,
            )
            _board.value = newState
            startBoardClockTicker()
            scheduleLiveEval(newState)
            return
        }
        updateBoardView(state, moves = emptyList(), sans = emptyList(), viewPly = 0)
    }

    fun boardFlip() {
        _board.update { it.copy(flipped = !it.flipped) }
    }

    fun boardFirst() = boardJump(0)
    fun boardLast() = boardJump(_board.value.moves.size)

    fun boardPrev() = boardJump((_board.value.viewPly - 1).coerceAtLeast(0))

    fun boardNext() = boardJump((_board.value.viewPly + 1).coerceAtMost(_board.value.moves.size))

    fun boardJump(ply: Int) {
        val state = _board.value
        val target = ply.coerceIn(0, state.moves.size)
        if (target == state.viewPly) return
        updateBoardView(state, moves = state.moves, sans = state.sanMoves, viewPly = target)
    }

    fun onBoardPerspectiveChange(side: String) {
        _board.update { it.copy(perspective = side) }
    }

    private fun updateBoardView(
        state: BoardState,
        moves: List<String>,
        sans: List<String>,
        viewPly: Int,
    ) {
        val board = replayBoard(moves, viewPly)
        val newState = state.copy(
            moves = moves,
            sanMoves = sans,
            viewPly = viewPly,
            board = board,
            selected = null,
            targets = emptyList(),
            promotion = null,
            liveEval = null,
            evaluating = false,
            error = null,
        )
        _board.value = newState
        scheduleLiveEval(newState)
    }

    private fun replayBoard(moves: List<String>, count: Int): ChessBoard {
        var board = ChessBoard.fromFen(ChessBoard.START_FEN)
        for (index in 0 until count.coerceAtMost(moves.size)) {
            val uci = moves[index]
            val from = parseSquare(uci.take(2)) ?: error("Bad move in history: $uci")
            val to = parseSquare(uci.drop(2).take(2)) ?: error("Bad move in history: $uci")
            val promo = uci.getOrNull(4)?.takeIf { it.isLetter() }?.lowercaseChar()
            val move = board.legalMoves().firstOrNull {
                it.from == from && it.to == to &&
                    (promo == null || it.promotion?.lowercaseChar() == promo)
            } ?: error("Illegal move in history: $uci")
            board = board.applyMove(move)
        }
        return board
    }

    fun analyzeBoard() {
        val state = _board.value
        if (state.clock.running) pauseBoardClock()
        if (state.moves.isEmpty()) {
            _board.update { it.copy(error = "Play at least one move first.") }
            return
        }
        val (pgn, result) = try {
            PgnBuilder.fromBoardMoves(state.moves, LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy.MM.dd")))
        } catch (t: Throwable) {
            _board.update { it.copy(error = t.message ?: "Could not build the game.") }
            return
        }
        val id = "board-" + sha1(pgn).take(20)
        startAnalysis(
            AnalysisRequest(
                id = id,
                source = "Board",
                title = "Board study",
                whiteName = "White",
                blackName = "Black",
                whiteRating = null,
                blackRating = null,
                result = result,
                playedAt = nowSeconds(),
                pgn = pgn,
                perspective = state.perspective,
            )
        )
    }

    private fun sideToMove(board: ChessBoard): String =
        if (board.sideToMove == 'w') SIDE_WHITE else SIDE_BLACK

    private fun findBoardMove(board: ChessBoard, uci: String?): ChessMove? {
        if (uci == null || uci.length < 4) return null
        val from = parseSquare(uci.take(2)) ?: return null
        val to = parseSquare(uci.drop(2).take(2)) ?: return null
        val promo = uci.getOrNull(4)?.takeIf { it.isLetter() }?.lowercaseChar()
        return board.legalMoves().firstOrNull {
            it.from == from && it.to == to &&
                (promo == null || it.promotion?.lowercaseChar() == promo)
        }
    }

    private fun queueEngineMove(fen: String, uci: String?) {
        if (uci == null) return
        engineMoveJob?.cancel()
        engineMoveJob = viewModelScope.launch {
            delay(320)
            val latest = _board.value
            if (latest.board.toFen() != fen) return@launch
            if (latest.mode != BOARD_MODE_ENGINE) return@launch
            if (sideToMove(latest.board) == latest.playerSide) return@launch
            val move = findBoardMove(latest.board, uci) ?: return@launch
            engineMoveJob = null
            playBoardMove(move)
        }
    }

    private fun scheduleLiveEval(
        state: BoardState,
        knownOutcome: BoardOutcome? = null,
    ) {
        liveEvalJob?.cancel()
        engineMoveJob?.cancel()
        engineMoveJob = null
        val board = state.board
        val fen = board.toFen()
        val terminal = AnalysisLogic.terminalWhiteEval(board, knownOutcome ?: board.outcome())
        if (terminal != null) {
            _board.update {
                if (it.board.toFen() == fen) {
                    it.copy(
                        liveEval = BoardEval(
                            fen = fen,
                            evalText = terminal.evalText(),
                            winWhite = terminal.winPct(),
                            bestMoveUci = terminal.bestMoveUci,
                            depth = terminal.depth,
                            terminal = true,
                        ),
                        evaluating = false,
                        error = null,
                    )
                } else {
                    it
                }
            }
            return
        }
        val engineTurn = state.mode == BOARD_MODE_ENGINE && sideToMove(board) != state.playerSide
        if (engineTurn) {
            findMateInOne(board)?.let { mateMove ->
                val whiteMate = board.sideToMove == 'w'
                _board.update {
                    if (it.board.toFen() == fen) {
                        it.copy(
                            liveEval = BoardEval(
                                fen = fen,
                                evalText = if (whiteMate) "M1" else "-M1",
                                winWhite = if (whiteMate) 100.0 else 0.0,
                                bestMoveUci = mateMove.uci(),
                                depth = 0,
                                terminal = false,
                            ),
                            evaluating = false,
                            error = null,
                        )
                    } else {
                        it
                    }
                }
                queueEngineMove(fen, mateMove.uci())
                return
            }
        }
        _board.update {
            if (it.board.toFen() == fen) it.copy(evaluating = true, error = null) else it
        }
        val elo = state.engineElo
        val searchDepth = _engineDepth.value
        liveEvalJob = viewModelScope.launch {
            try {
                val search = onEngine {
                    when {
                        !engineTurn -> engine.evaluate(fen, searchDepth)
                        elo >= UciEngine.MIN_UCI_ELO -> engine.evaluate(
                            fen = fen,
                            eloLimit = elo,
                            movetimeMs = UciEngine.STRENGTH_MOVETIME_MS,
                        )
                        else -> engine.evaluate(
                            fen = fen,
                            depth = searchDepth,
                            multiPv = UciEngine.MAX_MULTIPV,
                        )
                    }
                }
                if (_analysisState.value is AnalysisState.Running) return@launch
                val white = AnalysisLogic.whiteEvalFromUci(search, whiteToMove = board.sideToMove == 'w')
                _board.update { current ->
                    if (current.board.toFen() == fen) {
                        current.copy(
                            liveEval = BoardEval(
                                fen = fen,
                                evalText = white.evalText(),
                                winWhite = white.winPct(),
                                bestMoveUci = white.bestMoveUci,
                                depth = white.depth,
                            ),
                            evaluating = false,
                            error = null,
                        )
                    } else {
                        current
                    }
                }
                val current = _board.value
                if (current.board.toFen() == fen &&
                    current.mode == BOARD_MODE_ENGINE &&
                    sideToMove(current.board) != current.playerSide
                ) {
                    val moveUci = if (elo >= UciEngine.MIN_UCI_ELO) {
                        search.bestMoveUci
                    } else {
                        val candidates = search.lines.mapNotNull { line ->
                            line.pv.firstOrNull()?.let { uci ->
                                MoveChoiceCandidate(uci = uci, cp = line.cp, mate = line.mate)
                            }
                        }
                        selectSoftmaxMove(candidates, elo, random.nextDouble()) ?: search.bestMoveUci
                    }
                    queueEngineMove(fen, moveUci)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _board.update { current ->
                    if (current.board.toFen() == fen) {
                        current.copy(
                            evaluating = false,
                            error = "Engine error: ${t.message ?: "evaluation failed"}",
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    // --------------------------------------------------------- game review

    fun requestReviewEval(fen: String) {
        val cached = reviewEvalCache[fen]
        if (cached != null) {
            reviewEvalJob?.cancel()
            reviewEvalJob = null
            _reviewEval.update { current ->
                current.copy(fen = fen, eval = cached, loading = false)
            }
            return
        }

        val board = runCatching { ChessBoard.fromFen(fen) }.getOrNull()
        if (board == null) {
            reviewEvalJob?.cancel()
            reviewEvalJob = null
            _reviewEval.update { current ->
                current.copy(fen = fen, loading = false)
            }
            return
        }

        val terminal = AnalysisLogic.terminalWhiteEval(board)
        if (terminal != null) {
            reviewEvalCache[fen] = terminal
            reviewEvalJob?.cancel()
            reviewEvalJob = null
            _reviewEval.update { current ->
                current.copy(fen = fen, eval = terminal, loading = false)
            }
            return
        }

        val current = _reviewEval.value
        if (current.fen == fen && current.loading) return

        reviewEvalJob?.cancel()
        // Keep the previous value visible while the new position is loading.
        _reviewEval.update { state -> state.copy(fen = fen, loading = true) }
        reviewEvalJob = viewModelScope.launch {
            try {
                val evaluation = onEngine { engine.evaluate(fen, _engineDepth.value) }
                val white = AnalysisLogic.whiteEvalFromUci(
                    evaluation,
                    whiteToMove = board.sideToMove == 'w',
                )
                reviewEvalCache[fen] = white
                _reviewEval.update { state ->
                    if (state.fen == fen) {
                        state.copy(eval = white, loading = false)
                    } else {
                        state
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _reviewEval.update { state ->
                    if (state.fen == fen) state.copy(loading = false) else state
                }
            }
        }
    }

    fun stopReviewEval() {
        reviewEvalJob?.cancel()
        reviewEvalJob = null
        _reviewEval.update { it.copy(loading = false) }
    }

    // ------------------------------------------------------------ analysis

    private fun startAnalysis(request: AnalysisRequest) {
        if (_analysisState.value is AnalysisState.Running) return
        liveEvalJob?.cancel()
        engineMoveJob?.cancel()
        engineMoveJob = null
        _board.update { it.copy(evaluating = false) }
        val total = runCatching { PgnParser.parse(request.pgn).moves.size }.getOrDefault(0)
        _analysisState.value = AnalysisState.Running(
            title = request.title,
            current = 0,
            total = total,
            message = "Starting Stockfish",
        )
        haptics.startAnalysis()
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val thisJob = coroutineContext[Job]
            try {
                val result: AnalysisResult = onEngine { activeEngine ->
                    analyzer.analyze(request, _engineDepth.value) { current, count, message ->
                        haptics.onProgress(current, count)
                        if (analysisJob === thisJob) {
                            _analysisState.value = AnalysisState.Running(
                                title = request.title,
                                current = current,
                                total = count,
                                message = message,
                            )
                        }
                    }
                }
                val whiteAccuracy = AnalysisLogic.summaryFor(result, SIDE_WHITE).accuracy
                val blackAccuracy = AnalysisLogic.summaryFor(result, SIDE_BLACK).accuracy
                val entity = SavedGameEntity(
                    id = result.id,
                    title = result.title,
                    whiteName = result.whiteName,
                    blackName = result.blackName,
                    result = result.result,
                    source = result.source,
                    playedAt = result.playedAt,
                    savedAt = System.currentTimeMillis(),
                    perspective = result.perspective,
                    whiteAccuracy = whiteAccuracy,
                    blackAccuracy = blackAccuracy,
                    pgn = result.pgn,
                    analysisJson = AnalysisCodec.encode(result),
                )
                withContext(Dispatchers.IO) {
                    db.withTransaction {
                        val dao = db.savedGameDao()
                        dao.upsert(entity)
                        val overflow = dao.count() - MAX_SAVED_GAMES
                        if (overflow > 0) {
                            val oldest = dao.oldestIds(overflow)
                            if (oldest.isNotEmpty()) dao.deleteByIds(oldest)
                        }
                    }
                }
                if (analysisJob === thisJob) {
                    _analysisState.value = AnalysisState.Completed(result.id)
                    haptics.analysisFinished()
                }
            } catch (ce: CancellationException) {
                if (analysisJob === thisJob && _analysisState.value is AnalysisState.Running) {
                    _analysisState.value = AnalysisState.Idle
                }
                haptics.analysisStopped()
                throw ce
            } catch (t: Throwable) {
                if (analysisJob === thisJob) {
                    _analysisState.value = AnalysisState.Failed(
                        title = request.title,
                        message = t.message ?: "Analysis failed.",
                    )
                    haptics.analysisFailed()
                }
            }
        }.also { it.start() }
    }

    fun cancelAnalysis() {
        if (_analysisState.value is AnalysisState.Running) {
            _analysisState.value = AnalysisState.Idle
        }
        analysisJob?.cancel()
        haptics.analysisStopped()
    }

    fun dismissAnalysisError() {
        if (_analysisState.value is AnalysisState.Failed) {
            _analysisState.value = AnalysisState.Idle
        }
    }

    fun onAnalysisCompletedHandled() {
        if (_analysisState.value is AnalysisState.Completed) {
            _analysisState.value = AnalysisState.Idle
        }
    }

    private suspend fun <T> onEngine(block: (UciEngine) -> T): T =
        runInterruptible(engineDispatcher) { block(engine) }

    // ------------------------------------------------------------- library

    fun savedGameFlow(id: String): Flow<SavedGameEntity?> = db.savedGameDao().observeById(id)

    fun deleteSavedGame(id: String) {
        viewModelScope.launch(Dispatchers.IO) { db.savedGameDao().deleteById(id) }
    }

    override fun onCleared() {
        fetchJob?.cancel()
        analysisJob?.cancel()
        liveEvalJob?.cancel()
        engineMoveJob?.cancel()
        boardClockJob?.cancel()
        reviewEvalJob?.cancel()
        moveFeedback.release()
        haptics.release()
        engine.close()
        engineDispatcher.close()
        super.onCleared()
    }

    private fun pgnPlayedAt(headers: Map<String, String>): Long? {
        val raw = headers["UTCDate"] ?: headers["Date"] ?: return null
        if (!raw.matches(Regex("\\d{4}\\.\\d{2}\\.\\d{2}"))) return null
        return runCatching {
            LocalDate.parse(raw.replace('.', '-')).atStartOfDay().toEpochSecond(ZoneOffset.UTC)
        }.getOrNull()
    }

    private fun nowSeconds(): Long = System.currentTimeMillis() / 1000L

    private fun sha1(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    companion object {
        const val MIN_ENGINE_DEPTH = 10
        const val MAX_ENGINE_DEPTH = 20
        const val DEFAULT_ENGINE_DEPTH = 12
        const val GAME_LIMIT = 12
        const val MAX_SAVED_GAMES = 100
        private const val KEY_THEME = "theme_mode"
        private const val KEY_GLASS_UI = "glass_ui_enabled"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_SOUND = "sound_enabled"
        private const val KEY_ENGINE_DEPTH = "engine_depth"
        private const val KEY_BOARD_SKIN = "board_skin_id"
        private const val DEFAULT_BOARD_SKIN = "forest"
        private const val KEY_BOARD_ENGINE_ELO = "board_engine_elo"
        private const val KEY_BOARD_CLOCK_TIME_CONTROL = "board_clock_time_control"
        private const val KEY_BOARD_CLOCK_CUSTOM_MINUTES = "board_clock_custom_minutes"
        private const val KEY_BOARD_CLOCK_INCREMENT_ENABLED = "board_clock_increment_enabled"
        private const val KEY_BOARD_CLOCK_INCREMENT_OPTION = "board_clock_increment_option"
        private const val KEY_BOARD_CLOCK_CUSTOM_INCREMENT = "board_clock_custom_increment"
        private const val KEY_CHESS_COM_USER = "chess_com_username"
        private val RESULTS = setOf("1-0", "0-1", "1/2-1/2")
    }
}
