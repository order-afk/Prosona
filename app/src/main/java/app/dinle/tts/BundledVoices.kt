package app.dinle.tts

import android.content.res.AssetManager
import app.dinle.core.model.BookLanguage
import app.dinle.core.tts.EngineKind
import app.dinle.data.InstalledModel
import app.dinle.importer.ManifestResult
import app.dinle.importer.ModelManifest
import app.dinle.importer.Rejection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * v1.8.1: the voices inside the Play bundle (install-time asset pack) and the -with-voice APK. The lightweight APK has
 * the same code and none of the files.
 *
 * They are never written to Room: what is there is read from the app's own assets, so a lightweight APK installed over
 * a bundled build leaves no row behind that points at nothing. A settings choice that names a voice no longer there
 * falls back like one whose pack was deleted (ProfileResolver). The ids are those of the upstream packs, so a choice
 * made here also holds for the same pack imported by hand, and an imported one takes the bundled one's place.
 *
 * [sizeOf] is the size of an asset in bytes, null when the app does not carry it; sherpa-onnx reads them from [assets].
 */
class BundledVoices(val assets: AssetManager?, private val sizeOf: (path: String) -> Long?) {
    private class Voice(val id: String, val kind: EngineKind, val voiceCount: Int, val licenseName: String)

    // The assets of an installed app cannot change while it runs.
    private val present: List<InstalledModel> by lazy { CATALOG.mapNotNull(::installed) }

    /** The voices this build really carries, complete ones only. */
    suspend fun models(): List<InstalledModel> = withContext(Dispatchers.IO) { present }

    /**
     * The files of a bundled voice, looked up again before every native load: sherpa-onnx ends the whole process when
     * an asset it is given is not there.
     */
    fun manifest(id: String): ManifestResult {
        val voice = CATALOG.firstOrNull { it.id == id } ?: return ManifestResult.Rejected(Rejection.Unrecognized)
        val manifest = files(voice)
        val required = manifest.requiredFiles + if (manifest is ModelManifest.Eco) ESPEAK_FILES else emptyList()
        val missing = required.filter { (sizeOf(it.path) ?: 0L) <= 0L }
        return if (missing.isEmpty()) ManifestResult.Valid(manifest) else ManifestResult.Rejected(Rejection.MissingFiles(missing.map { it.name }))
    }

    /** The model files' real size. Assets have no `File.length()`: it would read 0 and hide a load too big for memory. */
    fun sizeBytes(manifest: ModelManifest): Long = manifest.requiredFiles.sumOf { sizeOf(it.path) ?: 0L }

    private fun installed(voice: Voice): InstalledModel? {
        val manifest = (manifest(voice.id) as? ManifestResult.Valid)?.manifest ?: return null
        return InstalledModel(
            id = voice.id,
            kind = voice.kind,
            displayName = voice.id,
            dirPath = manifest.dir.path,
            languages = manifest.languages,
            sizeBytes = sizeBytes(manifest),
            sampleRate = if (voice.kind == EngineKind.QUALITY) 44_100 else 22_050,
            voiceCount = voice.voiceCount,
            licenseName = voice.licenseName,
            installedAt = 0, // older than any pack the user added, so theirs stays the default
            bundled = true,
        )
    }

    private fun files(voice: Voice): ModelManifest {
        // Relative File paths are asset paths here; nothing opens them as files.
        val dir = File(ROOT, voice.id)
        return when (voice.kind) {
            EngineKind.QUALITY -> ModelManifest.Quality(
                dir = dir,
                durationPredictor = File(dir, "duration_predictor.int8.onnx"),
                textEncoder = File(dir, "text_encoder.int8.onnx"),
                vectorEstimator = File(dir, "vector_estimator.int8.onnx"),
                vocoder = File(dir, "vocoder.int8.onnx"),
                ttsJson = File(dir, "tts.json"),
                unicodeIndexer = File(dir, "unicode_indexer.bin"),
                voiceBin = File(dir, "voice.bin"),
            )
            EngineKind.ECO -> ModelManifest.Eco(
                dir = dir,
                model = File(dir, voice.id.removePrefix("vits-piper-") + ".onnx"),
                tokens = File(dir, "tokens.txt"),
                espeakData = File(ROOT, ESPEAK_DIR),
                language = BookLanguage.EN,
            )
        }
    }

    companion object {
        private const val ROOT = "voices"
        private const val ESPEAK_DIR = "espeak-data"
        private val ESPEAK_FILES = listOf("phondata", "phonindex", "phontab", "en_dict").map { File("$ROOT/$ESPEAK_DIR", it) }

        // The same three as scripts/bundled_voices.py. The first Piper voice is the default lighter one for English.
        private val CATALOG = listOf(
            Voice("sherpa-onnx-supertonic-3-tts-int8-2026-05-11", EngineKind.QUALITY, voiceCount = 10, "BigScience OpenRAIL-M"),
            Voice("vits-piper-en_GB-cori-medium", EngineKind.ECO, voiceCount = 1, "License: public domain"),
            Voice("vits-piper-en_US-norman-medium", EngineKind.ECO, voiceCount = 1, "License: public domain"),
        )

        fun of(assets: AssetManager): BundledVoices = BundledVoices(assets, assets::sizeOf)
    }
}

private fun AssetManager.sizeOf(path: String): Long? = try {
    openFd(path).use { it.length }
} catch (_: IOException) {
    // Not there, or compressed, as the small files are: an asset stream then knows its unpacked length.
    try {
        open(path).use { it.available().toLong() }
    } catch (_: IOException) {
        null
    }
}

/** Copies the asset directory [path] to [target]; an asset directory is never empty, so no children means a file. */
internal fun AssetManager.copyTree(path: String, target: File) {
    val children = list(path).orEmpty()
    if (children.isEmpty()) {
        open(path).use { input -> target.outputStream().use { input.copyTo(it) } }
    } else {
        target.mkdirs()
        children.forEach { copyTree("$path/$it", File(target, it)) }
    }
}
