package com.example.mozcengine

import android.content.Context
import android.util.Log
import com.google.android.apps.inputmethod.libs.mozc.session.MozcJNI
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Capability
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Command
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.CompositionMode
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Input
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.KeyEvent
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Output
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Request
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.SessionCommand

/** Keep the native keyboard composition in sync with the IME's current conversion target. */
class MozcSession internal constructor(
    private var sessionId: Long,
    private val evaluate: (Input) -> Output,
) {
    private var lastMozcInput: String = ""
    private var lastMode: ConversionMode? = null
    private var lastCandidates: List<ConversionCandidate> = emptyList()
    private var lastCandidateIdByValue: Map<String, Int> = emptyMap()

    // A reset from the IME thread must not interleave with a multi-key edit.
    @Synchronized
    fun convert(input: String, mode: ConversionMode): List<ConversionCandidate> {
        if (input.isEmpty()) {
            resetSession()
            return emptyList()
        }

        val mozcInput = normalizeInput(input, mode)
        ensureMode(mode)
        if (mozcInput == lastMozcInput) return lastCandidates

        var output = editComposition(mozcInput, mode)
        if (mode == ConversionMode.HIRAGANA && !output.matchesComposition(mozcInput)) {
            // Recover once from a rejected key or a native composition that drifted.
            resetSession()
            ensureMode(mode)
            output = sendKey(buildTextInputKey(mozcInput, mode))
            if (!output.matchesComposition(mozcInput)) {
                resetSession()
                return emptyList()
            }
        }

        val previousReadings = CandidateReadingMerger.reusableReadings(
            previousInput = lastMozcInput,
            newInput = mozcInput,
            previousReadings = lastCandidates.associate { it.value to it.reading },
        )
        lastMozcInput = mozcInput
        lastCandidateIdByValue = extractCandidateIdByValue(output)
        lastCandidates = extractCandidates(output, input, previousReadings)
        return lastCandidates
    }

    @Synchronized
    fun suggestNext(mode: ConversionMode, selectedCandidate: String?): List<ConversionCandidate> {
        if (mode != ConversionMode.HIRAGANA) return emptyList()

        ensureMode(mode)
        val hadComposition = lastMozcInput.isNotEmpty()
        val output = when {
            hadComposition && !selectedCandidate.isNullOrEmpty() -> {
                val candidateId = lastCandidateIdByValue[selectedCandidate]
                if (candidateId != null) {
                    submitCandidate(candidateId)
                } else {
                    submitSession()
                }
            }
            hadComposition -> submitSession()
            else -> requestNextWordPrediction()
        }
        clearComposition()
        return extractSuggestionCandidates(output)
    }

    @Synchronized
    fun resetSession() {
        resetContext()
        lastMode = null
        clearComposition()
    }

    private fun clearComposition() {
        lastMozcInput = ""
        lastCandidates = emptyList()
        lastCandidateIdByValue = emptyMap()
    }

    fun addUserHistory(key: String, value: String) {
        if (key.isEmpty() || value.isEmpty()) return
        evaluateGlobal(
            Input.newBuilder()
                .setType(Input.CommandType.ADD_USER_HISTORY)
                .setUserHistoryData(
                    ProtoCommands.UserHistoryData.newBuilder()
                        .setKey(key)
                        .setValue(value)
                        .build(),
                )
                .build(),
        )
    }

    fun clearUserHistory() {
        clearUserHistoryData()
    }

    @Synchronized
    fun deleteSession() {
        if (sessionId == INVALID_SESSION_ID) return
        evaluate(
            Input.newBuilder()
                .setType(Input.CommandType.DELETE_SESSION)
                .setId(sessionId)
                .build(),
        )
        sessionId = INVALID_SESSION_ID
        lastMode = null
        clearComposition()
    }

    private fun ensureMode(mode: ConversionMode) {
        if (lastMode == mode) return
        if (lastMode != null) {
            resetContext()
        }
        switchCompositionMode(mode)
        lastMode = mode
        clearComposition()
    }

    private fun submitSession(): Output {
        val submitOutput = sendCommand(SessionCommand.CommandType.SUBMIT)
        return resolveNextWordOutput(submitOutput)
    }

    private fun submitCandidate(candidateId: Int): Output {
        val submitOutput = sendCommand(SessionCommand.CommandType.SUBMIT_CANDIDATE, candidateId)
        return resolveNextWordOutput(submitOutput)
    }

    private fun requestNextWordPrediction(): Output {
        return resolveNextWordOutput(commitOutput = null)
    }

    /**
     * Prefer zero-query candidates returned by commit commands. REQUEST_NWP is tried last
     * because it resets converter history and expects surrounding text from the client.
     */
    private fun resolveNextWordOutput(commitOutput: Output?): Output {
        if (commitOutput != null && hasSuggestionCandidates(commitOutput)) {
            return commitOutput
        }
        val statusOutput = sendCommand(SessionCommand.CommandType.GET_STATUS)
        if (hasSuggestionCandidates(statusOutput)) {
            return statusOutput
        }
        val nwpOutput = sendCommand(SessionCommand.CommandType.REQUEST_NWP)
        if (hasSuggestionCandidates(nwpOutput)) {
            return nwpOutput
        }
        return Output.getDefaultInstance()
    }

    private fun sendCommand(type: SessionCommand.CommandType, candidateId: Int? = null): Output {
        val commandBuilder = SessionCommand.newBuilder().setType(type)
        candidateId?.let { commandBuilder.setId(it) }
        return evaluate(
            Input.newBuilder()
                .setId(sessionId)
                .setType(Input.CommandType.SEND_COMMAND)
                .setCommand(commandBuilder)
                .build(),
        )
    }

    private fun normalizeInput(input: String, mode: ConversionMode): String {
        return when (mode) {
            ConversionMode.ALPHABET -> AlphabetPredictionSupport.lookupInput(input)
            else -> input
        }
    }

    private fun resetContext() {
        evaluate(
            Input.newBuilder()
                .setId(sessionId)
                .setType(Input.CommandType.SEND_COMMAND)
                .setCommand(
                    SessionCommand.newBuilder()
                        .setType(SessionCommand.CommandType.RESET_CONTEXT),
                )
                .build(),
        )
    }

    private fun switchCompositionMode(mode: ConversionMode) {
        evaluate(
            Input.newBuilder()
                .setId(sessionId)
                .setType(Input.CommandType.SEND_COMMAND)
                .setCommand(
                    SessionCommand.newBuilder()
                        .setType(SessionCommand.CommandType.SWITCH_COMPOSITION_MODE)
                        .setCompositionMode(toCompositionMode(mode)),
                )
                .build(),
        )
    }

    // UPDATE_COMPOSITION is for handwriting. Mixing it with keyboard input leaves
    // the old handwriting query active even after more kana have been typed.
    private fun editComposition(text: String, mode: ConversionMode): Output {
        val prefixLength = lastMozcInput.commonPrefixWith(text).length
        val deletions = lastMozcInput.codePointCount(prefixLength, lastMozcInput.length)
        val suffix = text.substring(prefixLength)
        if (prefixLength == 0 && deletions > 1) {
            // An unrelated target, e.g. the remainder after a partial conversion.
            resetContext()
            clearComposition()
        } else if (deletions > 0) {
            val backspace = KeyEvent.newBuilder().setSpecialKey(KeyEvent.SpecialKey.BACKSPACE).build()
            repeat(deletions) { index ->
                val finalKey = suffix.isEmpty() && index == deletions - 1
                val output = sendKey(backspace, requestSuggestion = finalKey)
                if (finalKey) return output
            }
        }
        return sendKey(buildTextInputKey(suffix, mode))
    }

    private fun Output.matchesComposition(text: String): Boolean {
        return errorCode == Output.ErrorCode.SESSION_SUCCESS && consumed && hasPreedit() &&
            preedit.segmentList.joinToString("") { it.value } == text
    }

    private fun sendKey(key: KeyEvent, requestSuggestion: Boolean = true): Output {
        return evaluate(
            Input.newBuilder()
                .setId(sessionId)
                .setType(Input.CommandType.SEND_KEY)
                .setKey(key)
                .setRequestSuggestion(requestSuggestion)
                .build(),
        )
    }

    private fun buildTextInputKey(input: String, mode: ConversionMode): KeyEvent {
        return KeyEvent.newBuilder()
            .setSpecialKey(KeyEvent.SpecialKey.TEXT_INPUT)
            .setKeyString(input)
            .setInputStyle(KeyEvent.InputStyle.AS_IS)
            .setActivated(true)
            .setMode(toCompositionMode(mode))
            .build()
    }

    private fun toCompositionMode(mode: ConversionMode): CompositionMode {
        return when (mode) {
            ConversionMode.HIRAGANA -> CompositionMode.HIRAGANA
            ConversionMode.ALPHABET -> CompositionMode.HALF_ASCII
            ConversionMode.NUMBER -> CompositionMode.DIRECT
        }
    }

    companion object {
        private const val TAG = "MozcSession"
        private const val INVALID_SESSION_ID = 0L
        private const val MOZC_DATA_ASSET = "mozc.data"

        @Volatile
        private var cachedDataFilePath: String? = null

        fun open(context: Context): MozcSession {
            ensureMozcLoaded(context)
            JapaneseCandidatePrior.loadOnce(context)
            val createOutput = evaluateGlobal(
                Input.newBuilder()
                    .setType(Input.CommandType.CREATE_SESSION)
                    .setCapability(
                        Capability.newBuilder()
                            .setTextDeletion(Capability.TextDeletionCapabilityType.DELETE_PRECEDING_TEXT),
                    )
                    .build(),
            ).output
            val sessionId = createOutput.id

            evaluateGlobal(
                Input.newBuilder()
                    .setId(sessionId)
                    .setType(Input.CommandType.SET_REQUEST)
                    .setRequest(buildSoftwareKeyboardRequest())
                    .build(),
            )

            return MozcSession(sessionId) { input -> evaluateGlobal(input).output }
        }

        fun hasDictionaryData(context: Context): Boolean {
            ensureMozcLoaded(context)
            return getDataVersion().isNotEmpty()
        }

        fun getDataVersion(): String {
            return if (MozcJNI.isLoaded()) {
                MozcJNI.getDataVersion().orEmpty()
            } else {
                ""
            }
        }

        fun clearUserHistory(context: Context) {
            ensureMozcLoaded(context.applicationContext)
            clearUserHistoryData()
        }

        private fun clearUserHistoryData() {
            evaluateGlobal(
                Input.newBuilder()
                    .setType(Input.CommandType.CLEAR_USER_HISTORY)
                    .build(),
            )
            evaluateGlobal(
                Input.newBuilder()
                    .setType(Input.CommandType.CLEAR_USER_PREDICTION)
                    .build(),
            )
        }

        private fun ensureMozcLoaded(context: Context) {
            if (MozcJNI.isLoaded()) return

            val filesDir = context.filesDir
            val profileDir = java.io.File(filesDir, "mozc_profile").apply { mkdirs() }
            val dataFile = resolveDataFile(context, filesDir)

            MozcJNI.load(
                profileDir.absolutePath,
                dataFile?.absolutePath ?: "",
            )
            Log.i(TAG, "Mozc loaded. dataVersion=${MozcJNI.getDataVersion()}")
        }

        private fun resolveDataFile(context: Context, filesDir: java.io.File): java.io.File? {
            cachedDataFilePath?.let { path ->
                val cached = java.io.File(path)
                if (cached.isFile) return cached
            }

            val extracted = java.io.File(filesDir, MOZC_DATA_ASSET)
            if (extracted.isFile) {
                cachedDataFilePath = extracted.absolutePath
                return extracted
            }

            return try {
                context.assets.open(MOZC_DATA_ASSET).use { input ->
                    extracted.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                cachedDataFilePath = extracted.absolutePath
                extracted
            } catch (_: Exception) {
                Log.w(TAG, "mozc.data not found in assets; using minimal engine")
                null
            }
        }

        private fun buildSoftwareKeyboardRequest(): Request {
            return Request.newBuilder()
                .setMixedConversion(true)
                .setZeroQuerySuggestion(true)
                .setUpdateInputModeFromSurroundingText(false)
                .setAutoPartialSuggestion(false)
                .build()
        }

        private fun evaluateGlobal(input: Input): Command {
            val command = Command.newBuilder()
                .setInput(input)
                .build()
            val responseBytes = MozcJNI.evalCommand(command.toByteArray())
            return Command.parseFrom(responseBytes)
        }

        private fun extractCandidateIdByValue(output: Output): Map<String, Int> {
            val map = linkedMapOf<String, Int>()

            if (output.hasAllCandidateWords()) {
                output.allCandidateWords.candidatesList.forEach { word ->
                    if (word.value.isNotEmpty() && word.hasId()) {
                        map[word.value] = word.id
                    }
                }
            }

            if (output.hasCandidateWindow()) {
                output.candidateWindow.candidateList.forEach { candidate ->
                    if (candidate.value.isNotEmpty() && candidate.hasId()) {
                        map.putIfAbsent(candidate.value, candidate.id)
                    }
                }
            }

            return map
        }

        private fun extractCandidateEntries(
            output: Output,
            previousReadings: Map<String, String> = emptyMap(),
            emptyReadingFallback: String = "",
        ): List<ConversionCandidate> {
            val allCandidateWordReadings = if (output.hasAllCandidateWords()) {
                output.allCandidateWords.candidatesList.map { word ->
                    word.value to word.key.orEmpty()
                }
            } else {
                emptyList()
            }
            val candidateWindowValues = if (output.hasCandidateWindow()) {
                output.candidateWindow.candidateList.map { it.value }
            } else {
                emptyList()
            }
            return CandidateReadingMerger.merge(
                allCandidateWordReadings = allCandidateWordReadings,
                candidateWindowValues = candidateWindowValues,
                previousReadings = previousReadings,
                emptyReadingFallback = emptyReadingFallback,
            ).map { (value, reading) -> ConversionCandidate(value, reading) }
        }

        private fun extractCandidateValues(output: Output): List<String> {
            return extractCandidateEntries(output).map { it.value }
        }

        private fun extractSuggestionCandidates(output: Output): List<ConversionCandidate> {
            return extractCandidateEntries(output)
        }

        private fun hasSuggestionCandidates(output: Output): Boolean {
            return extractCandidateValues(output).isNotEmpty()
        }

        private fun extractCandidates(
            output: Output,
            fallbackInput: String,
            previousReadings: Map<String, String>,
        ): List<ConversionCandidate> {
            val entries = extractCandidateEntries(
                output,
                previousReadings = previousReadings,
                emptyReadingFallback = fallbackInput,
            )
            if (entries.isNotEmpty() || !output.hasPreedit()) return entries
            val preedit = output.preedit.segmentList.joinToString("") { it.value }
            return if (preedit.isEmpty()) emptyList() else listOf(ConversionCandidate(preedit, fallbackInput))
        }
    }
}
