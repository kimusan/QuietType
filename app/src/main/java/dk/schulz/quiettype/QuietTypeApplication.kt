package dk.schulz.quiettype

import android.app.Application

class QuietTypeApplication : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
