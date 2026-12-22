package de.einkaufszettel.app

import android.app.Application
import de.einkaufszettel.app.data.ApiClient
import de.einkaufszettel.app.data.SessionStore
import de.einkaufszettel.app.push.PushSetup

class EinkaufszettelApp : Application() {
    val api by lazy { ApiClient() }
    val sessionStore by lazy { SessionStore(this) }

    override fun onCreate() {
        super.onCreate()
        PushSetup.restore(this)
    }
}
