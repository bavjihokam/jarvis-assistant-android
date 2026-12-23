package com.myjarvis.assistant.core

import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.data.model.TaskProgressState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object JarvisRuntimeState {
    private val _state = MutableStateFlow(ConversationState.OFF)
    val state: StateFlow<ConversationState> = _state.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _lastUserText = MutableStateFlow("")
    val lastUserText: StateFlow<String> = _lastUserText.asStateFlow()

    private val _lastJarvisText = MutableStateFlow("Tap the Orb or Power to wake JARVIS.")
    val lastJarvisText: StateFlow<String> = _lastJarvisText.asStateFlow()

    private val _screenShareActive = MutableStateFlow(false)
    val screenShareActive: StateFlow<Boolean> = _screenShareActive.asStateFlow()

    private val _cameraVisionActive = MutableStateFlow(false)
    val cameraVisionActive: StateFlow<Boolean> = _cameraVisionActive.asStateFlow()

    private val _cameraLensFront = MutableStateFlow(false)
    val cameraLensFront: StateFlow<Boolean> = _cameraLensFront.asStateFlow()

    private val _notificationListenerActive = MutableStateFlow(false)
    val notificationListenerActive: StateFlow<Boolean> = _notificationListenerActive.asStateFlow()

    private val _lastNotificationSummary = MutableStateFlow<String?>(null)
    val lastNotificationSummary: StateFlow<String?> = _lastNotificationSummary.asStateFlow()

    private val _voskReady = MutableStateFlow(false)
    val voskReady: StateFlow<Boolean> = _voskReady.asStateFlow()

    private val _speakerModelReady = MutableStateFlow(false)
    val speakerModelReady: StateFlow<Boolean> = _speakerModelReady.asStateFlow()

    private val _accessibilityActive = MutableStateFlow(false)
    val accessibilityActive: StateFlow<Boolean> = _accessibilityActive.asStateFlow()

    private val _privacyPausedPackage = MutableStateFlow<String?>(null)
    val privacyPausedPackage: StateFlow<String?> = _privacyPausedPackage.asStateFlow()

    private val _lastDetectedOtp = MutableStateFlow<String?>(null)
    val lastDetectedOtp: StateFlow<String?> = _lastDetectedOtp.asStateFlow()

    private val _taskProgress = MutableStateFlow(TaskProgressState())
    val taskProgress: StateFlow<TaskProgressState> = _taskProgress.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    @Volatile
    var latestScreenFrameJpeg: ByteArray? = null

    @Volatile
    var latestScreenFrameTimeMs: Long = 0L

    fun setState(newState: ConversationState) {
        _state.value = newState
    }

    fun setAudioLevel(level: Float) {
        _audioLevel.value = level.coerceIn(0f, 1f)
    }

    fun setUserText(text: String) {
        _lastUserText.value = text
    }

    fun setJarvisText(text: String) {
        _lastJarvisText.value = text
    }

    fun setScreenShareActive(active: Boolean) {
        _screenShareActive.value = active
        if (!active) {
            latestScreenFrameJpeg = null
            latestScreenFrameTimeMs = 0L
        }
    }

    fun setCameraVisionActive(active: Boolean, front: Boolean) {
        _cameraVisionActive.value = active
        _cameraLensFront.value = front
    }

    fun setNotificationListenerActive(active: Boolean) {
        _notificationListenerActive.value = active
    }

    fun setLastNotificationSummary(summary: String?) {
        _lastNotificationSummary.value = summary
    }

    fun setVoskReady(modelReady: Boolean, spkReady: Boolean) {
        _voskReady.value = modelReady
        _speakerModelReady.value = spkReady
    }

    fun setAccessibilityActive(active: Boolean) {
        _accessibilityActive.value = active
    }

    fun setPrivacyPausedPackage(pkg: String?) {
        _privacyPausedPackage.value = pkg
    }

    fun setDetectedOtp(code: String?) {
        _lastDetectedOtp.value = code
    }

    fun setMicMuted(muted: Boolean) {
        _isMicMuted.value = muted
    }

    fun setStatusBanner(message: String?) {
        _statusBanner.value = message
    }

    fun startTask(goal: String) {
        _taskProgress.value = TaskProgressState(
            active = true,
            goal = goal,
            currentStep = "Starting: $goal",
            stepsCompleted = 0,
            recentSteps = listOf("Task started: $goal")
        )
    }

    fun updateTaskStep(step: String) {
        val cur = _taskProgress.value
        val updated = (cur.recentSteps + step).takeLast(6)
        _taskProgress.value = cur.copy(
            active = true,
            currentStep = step,
            stepsCompleted = cur.stepsCompleted + 1,
            recentSteps = updated
        )
    }

    fun finishTask(summary: String) {
        val cur = _taskProgress.value
        _taskProgress.value = cur.copy(
            active = false,
            currentStep = summary,
            recentSteps = (cur.recentSteps + summary).takeLast(6)
        )
    }

    fun clearTask() {
        _taskProgress.value = TaskProgressState()
    }
}
