package de.einkaufszettel.app

import android.app.Application
import de.einkaufszettel.app.data.ApiClient
import de.einkaufszettel.app.data.SessionStore

class EinkaufszettelApp : Application() {
    val api by lazy { ApiClient() }
    val sessionStore by lazy { SessionStore(this) }
}
