package app.geluidsbibliotheek

import android.app.Application

class GeluidsApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
