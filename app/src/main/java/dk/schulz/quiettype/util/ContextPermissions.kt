package dk.schulz.quiettype.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/** Shared microphone-permission check (previously copy-pasted in three components). */
fun Context.hasMicrophonePermission(): Boolean = ContextCompat.checkSelfPermission(
    this,
    Manifest.permission.RECORD_AUDIO,
) == PackageManager.PERMISSION_GRANTED
