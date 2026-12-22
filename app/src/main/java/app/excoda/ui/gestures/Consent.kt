package app.excoda.ui.gestures

interface Consent {
    suspend fun consentGiven(): Boolean

    suspend fun recordConsent()
}
