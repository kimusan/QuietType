package dk.schulz.quiettype.models

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.EmptyCoroutineContext

/** Terminal states for a coordinated download, already stripped of installer internals. */
sealed class ModelDownloadOutcome {
    data class Installed(val installState: ModelInstallState) : ModelDownloadOutcome()
    data object ChecksumMismatch : ModelDownloadOutcome()
    data class InstallFailed(val reason: String) : ModelDownloadOutcome()
    data class Error(val message: String) : ModelDownloadOutcome()
}

/**
 * Runs one model-artifact download at a time on a caller-owned scope, so
 * downloads stop being tied to fire-and-forget threads and get a lifecycle:
 * cancelling the scope abandons the work at the next progress callback (the
 * blocked read loop is left to finish its current buffer; the verified-move
 * and result callbacks never run).
 *
 * [download] performs an atomic single-flight check: while one download is
 * active, further calls are rejected synchronously. Progress and outcome
 * callbacks run on [mainDispatcher]. The installer's read loop is probed
 * between buffers, so cancelling the scope tears down the transfer itself
 * instead of just discarding its result.
 */
class ModelDownloadCoordinator(
    private val scope: CoroutineScope,
    private val downloadDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) {
    @Volatile
    var activeDownloadId: String? = null
        private set

    @Volatile
    private var activeJob: Job? = null

    @Synchronized
    fun download(
        descriptor: ArtifactDescriptor,
        installer: ModelArtifactInstaller,
        onProgress: (ModelDownloadProgress) -> Unit,
        onOutcome: (ModelDownloadOutcome) -> Unit,
    ): Boolean {
        if (activeDownloadId != null) {
            return false
        }
        activeDownloadId = descriptor.id
        val job = scope.launch(downloadDispatcher) {
            val job = requireNotNull(coroutineContext[Job])
            val outcome = try {
                when (
                    val result = installer.install(descriptor) { progress ->
                        if (!job.isActive) {
                            throw CancellationException("Model download abandoned")
                        }
                        // install()'s progress callback is not suspendable, so
                        // hop to the main dispatcher manually.
                        mainDispatcher.dispatch(EmptyCoroutineContext, Runnable { onProgress(progress) })
                    }
                ) {
                    is ModelArtifactInstallResult.Installed ->
                        ModelDownloadOutcome.Installed(result.installState)
                    is ModelArtifactInstallResult.ChecksumMismatch ->
                        ModelDownloadOutcome.ChecksumMismatch
                    is ModelArtifactInstallResult.InstallFailed ->
                        ModelDownloadOutcome.InstallFailed(result.reason)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                ModelDownloadOutcome.Error(error.message ?: error::class.java.simpleName)
            }
            withContext(mainDispatcher) {
                activeDownloadId = null
                onOutcome(outcome)
            }
        }
        activeJob = job
        return true
    }

    /**
     * User-initiated cancel of the active download. The transfer is abandoned
     * at the next progress probe and its outcome callback never runs, so the
     * caller must reset its own download state when this returns true.
     * Returns false when no download is active.
     */
    @Synchronized
    fun cancelActiveDownload(): Boolean {
        if (activeDownloadId == null) {
            return false
        }
        activeJob?.cancel()
        activeJob = null
        activeDownloadId = null
        return true
    }
}
