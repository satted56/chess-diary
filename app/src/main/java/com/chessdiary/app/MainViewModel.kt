package com.chessdiary.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.chessdiary.app.analysis.AnalysisScheduler
import com.chessdiary.app.data.db.AppDatabase
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.data.db.MoveEntity
import com.chessdiary.app.data.prefs.UserPrefs
import com.chessdiary.app.sync.SyncWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class UiState(
    val usernameInput: String = "",
    val savedUsername: String? = null,
    val isEditingUsername: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.IDLE,
    val syncMessage: String = "Connect your chess.com account to sync games.",
    val lastSyncEpoch: Long? = null,
    val games: List<GameEntity> = emptyList(),
    val selectedGameId: String? = null,
    val activeAnalysisGameId: String? = null,
    val queuedGameIds: List<String> = emptyList(),
    val selectedGameMoves: List<MoveEntity> = emptyList(),
)

enum class SyncStatus { IDLE, SYNCING, ERROR, NOT_FOUND, UP_TO_DATE }

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private val prefs = UserPrefs(application)
    private val workManager = WorkManager.getInstance(application)

    private val usernameInput = MutableStateFlow("")
    private val editing = MutableStateFlow(false)
    private val selectedGameId = MutableStateFlow<String?>(null)

    private val workState: StateFlow<SyncStatus> =
        workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.UNIQUE_ONCE)
            .map { infos -> infos.firstOrNull()?.toSyncStatus() ?: SyncStatus.IDLE }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncStatus.IDLE)

    private val analysisWorkInfos: Flow<List<WorkInfo>> =
        workManager.getWorkInfosByTagFlow(AnalysisScheduler.ANALYSIS_TAG)

    private val selectedMovesFlow: Flow<List<MoveEntity>> =
        combine(selectedGameId, db.gameDao().observeAll()) { selected, games ->
            selected ?: games.firstOrNull()?.id
        }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else db.moveDao().observeForGame(id)
        }

    val uiState: StateFlow<UiState> = combine(
        usernameInput,
        prefs.usernameFlow,
        editing,
        prefs.lastSyncMessageFlow,
        prefs.lastSyncEpochFlow,
        db.gameDao().observeAll(),
        selectedGameId,
        workState,
        analysisWorkInfos,
        selectedMovesFlow,
    ) { values ->
        val input = values[0] as String
        val saved = values[1] as String?
        val isEditing = values[2] as Boolean
        val lastSyncMsg = values[3] as String?
        val lastSyncEpoch = values[4] as Long?
        @Suppress("UNCHECKED_CAST")
        val games = values[5] as List<GameEntity>
        val selected = values[6] as String?
        val wState = values[7] as SyncStatus
        @Suppress("UNCHECKED_CAST")
        val analysisInfos = values[8] as List<WorkInfo>
        @Suppress("UNCHECKED_CAST")
        val selectedMoves = values[9] as List<MoveEntity>

        val status = resolveStatus(saved, wState, lastSyncMsg)
        val message = resolveMessage(status, lastSyncEpoch, lastSyncMsg)
        val activeWork = AnalysisScheduler.orderedActiveWork(analysisInfos)
        val activeGameId = activeWork.firstOrNull()?.let(AnalysisScheduler::gameIdFrom)
        val queuedIds = activeWork.drop(1).mapNotNull(AnalysisScheduler::gameIdFrom)

        UiState(
            usernameInput = if (!isEditing && saved != null && input.isEmpty()) saved else input,
            savedUsername = saved,
            isEditingUsername = isEditing || saved == null,
            syncStatus = status,
            syncMessage = message,
            lastSyncEpoch = lastSyncEpoch,
            games = games,
            selectedGameId = selected ?: games.firstOrNull()?.id,
            activeAnalysisGameId = activeGameId,
            queuedGameIds = queuedIds,
            selectedGameMoves = selectedMoves,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    init {
        // Ensure periodic sync is scheduled if we have a username. Sync never starts analysis.
        viewModelScope.launch {
            val name = prefs.getUsername()
            if (!name.isNullOrBlank()) {
                SyncWorker.ensurePeriodic(getApplication())
            }
        }
    }

    fun onUsernameChange(value: String) {
        usernameInput.value = value
    }

    fun onConnect() {
        val name = usernameInput.value.trim()
        if (name.isBlank()) return
        viewModelScope.launch {
            prefs.setUsername(name)
            editing.value = false
            SyncWorker.enqueueNow(getApplication())
            SyncWorker.ensurePeriodic(getApplication())
        }
    }

    fun onChangeAccount() {
        val current = uiState.value.savedUsername.orEmpty()
        usernameInput.value = current
        editing.value = true
    }

    fun onGameSelected(id: String) {
        selectedGameId.value = id
    }

    fun onStartAnalysis(gameId: String) {
        viewModelScope.launch {
            runCatching { AnalysisScheduler.enqueue(getApplication(), gameId) }
        }
    }

    fun onCancelAnalysis(gameId: String) {
        viewModelScope.launch {
            runCatching { AnalysisScheduler.cancel(getApplication(), gameId) }
        }
    }

    fun latestGame(): GameEntity? = uiState.value.games.firstOrNull()

    fun selectedGame(): GameEntity? {
        val s = uiState.value
        return s.games.firstOrNull { it.id == s.selectedGameId } ?: s.games.firstOrNull()
    }

    private fun resolveStatus(saved: String?, wState: SyncStatus, lastSyncMsg: String?): SyncStatus {
        if (saved.isNullOrBlank()) return SyncStatus.IDLE
        return when (wState) {
            SyncStatus.SYNCING -> SyncStatus.SYNCING
            SyncStatus.ERROR -> if (lastSyncMsg == "user_not_found") SyncStatus.NOT_FOUND else SyncStatus.ERROR
            SyncStatus.UP_TO_DATE -> SyncStatus.UP_TO_DATE
            SyncStatus.NOT_FOUND -> SyncStatus.NOT_FOUND
            SyncStatus.IDLE -> {
                when {
                    lastSyncMsg == "user_not_found" -> SyncStatus.NOT_FOUND
                    lastSyncMsg == "ok" -> SyncStatus.UP_TO_DATE
                    lastSyncMsg?.startsWith("retry:") == true -> SyncStatus.ERROR
                    else -> SyncStatus.IDLE
                }
            }
        }
    }

    private fun resolveMessage(status: SyncStatus, lastSyncEpoch: Long?, lastSyncMsg: String?): String {
        return when (status) {
            SyncStatus.IDLE -> "Connect your chess.com account to sync games."
            SyncStatus.SYNCING -> "Syncing..."
            SyncStatus.NOT_FOUND -> "User not found."
            SyncStatus.ERROR -> {
                val detail = lastSyncMsg?.removePrefix("retry:")
                if (!detail.isNullOrBlank() && detail != lastSyncMsg) "Sync issue: $detail. Will retry automatically."
                else "Couldn't sync. Will retry automatically."
            }
            SyncStatus.UP_TO_DATE -> {
                val time = lastSyncEpoch?.let { formatSyncTime(it) }
                if (time != null) "Up to date. Last synced $time. New games are synced automatically."
                else "Up to date. New games are synced automatically."
            }
        }
    }

    private fun formatSyncTime(epochSeconds: Long): String {
        val dt = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
        val fmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
        return dt.format(fmt)
    }
}

private fun WorkInfo.toSyncStatus(): SyncStatus = when (state) {
    WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> SyncStatus.SYNCING
    WorkInfo.State.SUCCEEDED -> SyncStatus.UP_TO_DATE
    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> SyncStatus.ERROR
}
