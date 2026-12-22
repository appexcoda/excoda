package app.excoda.ui

import java.util.concurrent.ConcurrentHashMap

class MsczOpenGate {

    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun <T> open(source: String, convert: suspend () -> T): T? {
        if (!inFlight.add(source)) return null
        try {
            return convert()
        } finally {
            inFlight.remove(source)
        }
    }
}
