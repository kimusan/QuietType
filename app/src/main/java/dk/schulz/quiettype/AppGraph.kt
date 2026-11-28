package dk.schulz.quiettype

import android.content.Context
import dk.schulz.quiettype.history.DictationHistoryStore
import dk.schulz.quiettype.models.ModelArtifactInstaller
import dk.schulz.quiettype.settings.AppSettingsStore
import java.io.File

/**
 * Tiny manual dependency graph, owned by [QuietTypeApplication]: one instance
 * per process. Components previously constructed their own stores and
 * installers and re-hardcoded the model root directories ("models",
 * "correction-models") in five places.
 *
 * The correction pipeline deliberately stays out of the graph: its native
 * llama engine must load and die with the accessibility service, not persist
 * process-wide in native memory.
 */
class AppGraph(
    context: Context,
) {
    private val appContext: Context = context.applicationContext

    val modelRootDirectory: File get() = File(appContext.filesDir, "models")
    val correctionModelRootDirectory: File get() = File(appContext.filesDir, "correction-models")

    val settingsStore: AppSettingsStore by lazy { AppSettingsStore(appContext) }
    val historyStore: DictationHistoryStore by lazy { DictationHistoryStore(appContext) }
    val modelInstaller: ModelArtifactInstaller by lazy {
        ModelArtifactInstaller(modelRootDirectory = modelRootDirectory)
    }
    val correctionModelInstaller: ModelArtifactInstaller by lazy {
        ModelArtifactInstaller(modelRootDirectory = correctionModelRootDirectory)
    }
}
