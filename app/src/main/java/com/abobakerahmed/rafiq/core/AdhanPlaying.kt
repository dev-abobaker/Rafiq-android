package com.abobakerahmed.rafiq.core

/**
 * True while the adhan is sounding. The app's other alerts (salawat, adhkar, reminders) read it and
 * post themselves silently instead of talking over the adhan, then return to normal when it stops.
 */
object AdhanPlaying {
    @Volatile
    var on: Boolean = false
}
