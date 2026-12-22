package de.einkaufszettel.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import de.einkaufszettel.app.widget.WidgetRefreshWorker

/** Empfängt das Signal «etwas hat sich geändert». Die Liste selbst kommt immer vom eigenen Server. */
class PushService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) = WidgetRefreshWorker.enqueue(this)

    /** Zu viele Signale verpasst, z. B. weil das Handy lange aus war. */
    override fun onDeletedMessages() = WidgetRefreshWorker.enqueue(this)

    /** Antwort auf die Anmeldung bei Google in [PushSetup] */
    override fun onRegistered(installationId: String) {
        PushSetup.onRegistered(this, installationId)
        WidgetRefreshWorker.enqueue(this)
    }
}
