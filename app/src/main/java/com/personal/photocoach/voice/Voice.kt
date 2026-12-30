package com.personal.photocoach.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 음성 듣기 상태 */
sealed interface VoiceState {
    data object Idle : VoiceState
    /** 듣는 중. partial 은 지금까지 들린 말, level 은 0..1 소리 크기 */
    data class Listening(val partial: String = "", val level: Float = 0f) : VoiceState
    data class Error(val message: String) : VoiceState
}

/**
 * 안드로이드 음성 인식 묶음. 기기 안에서 알아듣는 인식기를 먼저 쓰고(인터넷 없이),
 * 한국어 팩이 없으면 폰의 기본 인식기로 다시 한다. 이 앱은 인터넷 권한이 없고,
 * 기본 인식기를 쓸 때는 그 앱(삼성, 구글)이 알아서 처리한다.
 * 메인 스레드에서만 부른다.
 */
class Voice(private val context: Context) {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state

    private var recognizer: SpeechRecognizer? = null
    private var onDevice = false
    /** 사용자가 멈췄다. 이 뒤의 오류로 다시 듣기 시작하지 않는다 */
    private var stopped = false
    /** 멈추라고 하고 답을 기다리는 중 */
    val stopping: Boolean get() = stopped && _state.value is VoiceState.Listening
    private var onResult: ((List<String>) -> Unit)? = null

    val available: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context) || SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    /** 듣기 시작. 다 들으면 후보 문장들(가장 그럴듯한 것부터)을 넘긴다 */
    fun start(onResult: (List<String>) -> Unit) {
        this.onResult = onResult
        val device = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        begin(device)
    }

    private fun begin(device: Boolean) {
        recognizer?.destroy()
        onDevice = device
        stopped = false
        val r = try {
            if (device) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        } catch (_: Exception) {
            null
        }
        if (r == null) {
            _state.value = VoiceState.Error("이 폰에서 음성 인식을 쓸 수 없어요")
            return
        }
        recognizer = r
        r.setRecognitionListener(listener(r))
        _state.value = VoiceState.Listening()
        try {
            r.startListening(intent())
        } catch (_: Exception) {
            // 시작하지 못한 인식기는 바로 놓는다 (다음 시작까지 붙잡고 있지 않게)
            recognizer = null
            r.destroy()
            _state.value = VoiceState.Error("음성 인식을 시작하지 못했어요")
        }
    }

    fun stop() {
        stopped = true
        recognizer?.stopListening()
    }

    fun cancel() {
        onResult = null
        val old = recognizer
        recognizer = null
        old?.cancel()
        old?.destroy()
        _state.value = VoiceState.Idle
    }

    fun clearError() {
        if (_state.value is VoiceState.Error) _state.value = VoiceState.Idle
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    /** 다 들은 인식기를 놓는다. 들고 있으면 다음에 들을 때까지 음성 서비스가 곁에서 계속 돈다 */
    private fun drop(source: SpeechRecognizer) {
        if (recognizer === source) recognizer = null
        source.destroy()
    }

    private fun listener(source: SpeechRecognizer) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            if (source !== recognizer) return
            val s = _state.value
            if (s is VoiceState.Listening) _state.value = s.copy(level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            if (source !== recognizer) return
            if (stopped && error == SpeechRecognizer.ERROR_CLIENT) {
                drop(source)
                _state.value = VoiceState.Idle
                return
            }
            // 기기 안 인식기에 한국어가 없으면 기본 인식기로 한 번 더
            if (onDevice && !stopped && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                    error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                    error == SpeechRecognizer.ERROR_CLIENT)
            ) {
                begin(false)
                return
            }
            drop(source)
            _state.value = VoiceState.Error(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "잘 못 들었어요. 다시 눌러 말해 주세요."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 필요해요"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "인터넷 없이 듣는 한국어 음성 팩이 없어요"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "다른 앱이 마이크를 쓰고 있어요"
                    SpeechRecognizer.ERROR_AUDIO -> "마이크 소리를 받지 못했어요"
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "이 폰에서는 한국어 음성 인식을 쓸 수 없어요"
                    SpeechRecognizer.ERROR_CLIENT -> "음성 인식을 쓸 수 없어요. 잠시 뒤 다시 눌러 주세요."
                    else -> "음성 인식이 멈췄어요 (오류 $error)"
                },
            )
        }

        override fun onResults(results: Bundle?) {
            if (source !== recognizer) return
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            drop(source)
            _state.value = VoiceState.Idle
            if (list.isEmpty()) {
                _state.value = VoiceState.Error("잘 못 들었어요. 다시 눌러 말해 주세요.")
            } else {
                onResult?.invoke(list)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (source !== recognizer) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            val s = _state.value
            if (s is VoiceState.Listening) _state.value = s.copy(partial = text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
