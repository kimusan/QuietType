package dk.schulz.quiettype.models

import java.net.URI

/**
 * The size-, license-, and host-aware summary shown before any download
 * starts, so nothing fetches tens or hundreds of MB without explicit
 * confirmation — including the downloads that used to auto-start on a
 * language-profile or correction-model switch.
 */
data class ModelDownloadConfirmation(
    val modelId: String,
    val name: String,
    val sizeMegabytes: Int,
    val license: String,
    val licenseUrl: String,
    val downloadHost: String,
    val isNetworkMetered: Boolean,
) {
    companion object {
        fun fromVoiceModel(model: VoiceModel, isNetworkMetered: Boolean): ModelDownloadConfirmation = from(
            modelId = model.id,
            name = model.name,
            sizeMegabytes = model.sizeMegabytes,
            license = model.license,
            artifactUrl = model.artifact.url,
            licenseUrl = model.artifact.licenseUrl,
            isNetworkMetered = isNetworkMetered,
        )

        fun from(
            modelId: String,
            name: String,
            sizeMegabytes: Int,
            license: String,
            artifactUrl: String,
            licenseUrl: String,
            isNetworkMetered: Boolean,
        ): ModelDownloadConfirmation = ModelDownloadConfirmation(
            modelId = modelId,
            name = name,
            sizeMegabytes = sizeMegabytes,
            license = license,
            licenseUrl = licenseUrl,
            downloadHost = hostOf(artifactUrl),
            isNetworkMetered = isNetworkMetered,
        )

        /** The HTTPS host the bytes come from, shown so the source is explicit. */
        private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull() ?: url
    }
}
