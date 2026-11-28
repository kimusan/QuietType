package dk.schulz.quiettype.models

data class ModelArtifact(
    val url: String,
    val sha256: String,
    val fileName: String,
    val licenseUrl: String,
)
