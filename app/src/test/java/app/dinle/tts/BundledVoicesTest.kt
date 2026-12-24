package app.dinle.tts

import app.dinle.core.model.BookLanguage
import app.dinle.core.tts.EngineKind
import app.dinle.core.tts.EngineProfile
import app.dinle.core.tts.PlaybackError
import app.dinle.data.InstalledModel
import app.dinle.data.ModelRepository
import app.dinle.data.Settings
import app.dinle.data.db.InstalledModelEntity
import app.dinle.data.db.ModelDao
import app.dinle.importer.ManifestResult
import app.dinle.playback.ProfileResolver
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * v1.8.1: voices inside the app. "The lightweight APK over a bundled build" is the same app with no voice asset left
 * while the settings still name them.
 */
class BundledVoicesTest {
    private val main = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
    private val british = "vits-piper-en_GB-cori-medium"
    private val american = "vits-piper-en_US-norman-medium"

    /** What the build scripts put into the app, each file 100 bytes. */
    private val packaged: Map<String, Long> = File("../voicepack/SHA256SUMS").readLines().associate { it.substringAfter("  ") to 100L }

    private fun voices(files: Map<String, Long>) = BundledVoices(assets = null) { files[it] }

    private class Rows(private val rows: List<InstalledModelEntity>) : ModelDao {
        override fun observeAll(): Flow<List<InstalledModelEntity>> = flowOf(rows)
        override suspend fun get(id: String): InstalledModelEntity? = rows.firstOrNull { it.id == id }
        override suspend fun upsert(model: InstalledModelEntity) = Unit
        override suspend fun delete(id: String) = fail("a bundled voice is not in Room")
        override suspend fun updateVoiceCount(id: String, voiceCount: Int) = Unit
    }

    private fun imported(id: String, kind: EngineKind, languages: String) =
        InstalledModelEntity(id, kind.name, id, "/models/$id", languages, 7, 22_050, 1, "L", installedAt = 1)

    private fun repository(files: Map<String, Long>, vararg rows: InstalledModelEntity) = ModelRepository(Rows(rows.toList()), voices(files)::models)

    private suspend fun ModelRepository.models(): List<InstalledModel> = observeModels().first()

    @Test fun aBundledBuildHasThreeVoicesReadyAtFirstLaunch() = runTest {
        val models = repository(packaged).models()
        assertEquals(listOf(main, british, american), models.map { it.id })
        assertTrue(models.all { it.bundled })
        assertEquals(BookLanguage.entries.toSet(), models[0].languages)
        assertEquals(10, models[0].voiceCount) // the pickers list all ten before the first play
        assertEquals(main, ProfileResolver.profile(EngineKind.QUALITY, BookLanguage.TR, Settings(), models)?.modelId)
        assertEquals(british, ProfileResolver.profile(EngineKind.ECO, BookLanguage.EN, Settings(), models)?.modelId)
    }

    @Test fun theLightweightBuildHasNone() = runTest {
        assertTrue(repository(emptyMap()).models().isEmpty())
    }

    @Test fun aVoiceWithAnyFileMissingOrEmptyIsNotOffered() = runTest {
        val needed = packaged.keys.filter { it.endsWith(".onnx") || it.endsWith(".bin") || it.endsWith("tts.json") || it.endsWith("tokens.txt") }
        assertEquals(11, needed.size)
        needed.forEach { file ->
            val owner = file.split('/')[1]
            listOf(packaged - file, packaged + (file to 0L)).forEach { files ->
                assertEquals(file, listOf(main, british, american) - owner, voices(files).models().map { it.id })
                assertTrue(file, voices(files).manifest(owner) is ManifestResult.Rejected)
            }
        }
        assertEquals(listOf(main), voices(packaged - "voices/espeak-data/phontab").models().map { it.id })
    }

    @Test fun theUsersOwnPacksComeFirst() = runTest {
        val mine = "vits-piper-en_US-lessac-medium"
        val models = repository(packaged, imported(mine, EngineKind.ECO, "en")).models()
        assertEquals(mine, ProfileResolver.model(EngineKind.ECO, BookLanguage.EN, Settings(), models)?.id)
        val chosen = Settings(ecoModelIds = mapOf(BookLanguage.EN to american))
        assertEquals(american, ProfileResolver.model(EngineKind.ECO, BookLanguage.EN, chosen, models)?.id)
    }

    @Test fun anImportedCopyOfABundledPackIsListedOnce() = runTest {
        val repository = repository(packaged, imported(main, EngineKind.QUALITY, "en"))
        assertEquals("/models/$main", repository.models().single { it.id == main }.dirPath)
        assertEquals("/models/$main", repository.get(main)?.dirPath)
    }

    // The lightweight APK installed over a bundled build.
    private val leftOver = Settings(
        qualityModelIds = mapOf(BookLanguage.EN to main),
        ecoModelIds = mapOf(BookLanguage.EN to british),
    )

    @Test fun whenTheAssetsAreGoneTheImportedVoiceTakesOver() = runTest {
        val repository = repository(emptyMap(), imported("mine", EngineKind.QUALITY, "en"))
        assertNull(repository.get(british))
        assertEquals("mine", ProfileResolver.profile(EngineKind.QUALITY, BookLanguage.EN, leftOver, repository.models())?.modelId)
    }

    @Test fun whenTheAssetsAreGoneAndNothingIsImportedThereIsNoVoice() = runTest {
        val models = repository(emptyMap()).models()
        EngineKind.entries.forEach { assertNull(ProfileResolver.profile(it, BookLanguage.EN, leftOver, models)) }
    }

    @Test fun aBundledVoiceIsNeverDeleted() = runTest {
        repository(packaged).run { delete(models().first()) }
    }

    /** sherpa-onnx ends the process for a missing asset, so the load must stop before it (it is not on the JVM at all). */
    private suspend fun loadError(files: Map<String, Long>, found: InstalledModel?, availableBytes: Long, id: String = main): EngineLoadException {
        val engines = EngineManager(
            findModel = { found },
            memory = MemoryGuard { MemoryGuard.Memory(availableBytes, low = false) },
            phonemizer = EspeakPhonemizer(File("unused")),
            bundled = voices(files),
        )
        try {
            engines.acquire(EngineProfile(if (id == main) EngineKind.QUALITY else EngineKind.ECO, id, numThreads = 1))
        } catch (e: EngineLoadException) {
            return e
        }
        throw AssertionError("loaded")
    }

    @Test fun loadingAVanishedVoiceIsAnErrorNotACrash() = runTest {
        voices(packaged).models().forEach { stale ->
            assertEquals(PlaybackError.NO_MODEL, loadError(emptyMap(), found = null, Long.MAX_VALUE, stale.id).error)
            assertEquals(PlaybackError.MODEL_LOAD_FAILED, loadError(emptyMap(), stale, Long.MAX_VALUE, stale.id).error)
        }
    }

    @Test fun theMemoryGuardCountsABundledVoiceAtItsRealSize() = runTest {
        val mb = 1024L * 1024L
        val files = packaged.mapValues { (path, _) -> if (path.endsWith("vector_estimator.int8.onnx")) 200 * mb else 1L }
        val model = voices(files).models().first { it.id == main }
        assertEquals(200 * mb + 6, model.sizeBytes)
        // 2.5 × 200 MB + 300 MB of headroom. Counted as 0 bytes, 700 MB would have passed.
        val e = loadError(files, model, availableBytes = 700 * mb)
        assertEquals(PlaybackError.LOW_MEMORY, e.error)
        assertTrue(e.message!!, "need ~500 MB" in e.message!!)
    }

    @Test fun theMemoryGuardLeavesHeadroom() {
        val mb = 1024L * 1024L
        MemoryGuard { MemoryGuard.Memory(550 * mb, low = false) }.check(100 * mb)
        listOf(MemoryGuard.Memory(550 * mb - 1, low = false), MemoryGuard.Memory(4_000 * mb, low = true)).forEach { memory ->
            try {
                MemoryGuard { memory }.check(100 * mb)
                fail("$memory")
            } catch (e: EngineLoadException) {
                assertEquals(PlaybackError.LOW_MEMORY, e.error)
            }
        }
    }
}
