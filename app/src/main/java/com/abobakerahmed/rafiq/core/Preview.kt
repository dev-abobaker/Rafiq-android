package com.abobakerahmed.rafiq.core

/**
 * A preview opened from the settings: the tone and the screen it drives start together and stop
 * together. The screen listens for [ACTION_STOP] and closes itself; the settings screen sends it
 * when the same button is tapped again.
 */
object Preview {
    const val EXTRA = "preview"
    const val ACTION_STOP = "abobaker.rafiq.action.PREVIEW_STOP"

    /**
     * Sent by the preview screen itself when it ends, however it ends: its own stop button, back,
     * or being dismissed. The settings screen stops whatever it was playing, so no sound outlives
     * the screen that was showing it.
     */
    const val ACTION_STOPPED = "abobaker.rafiq.action.PREVIEW_STOPPED"
}

/**
 * The sound a preview is playing, held in one place so that whoever ends the preview can end the
 * sound too, including a full-screen screen that was opened over the settings and does not own the
 * player itself.
 */
object PreviewAudio {
    private var player: android.media.MediaPlayer? = null

    val playing: Boolean get() = player != null

    /** Plays one sound id once, so the preview is the real tone. */
    fun play(context: android.content.Context, id: String) {
        stop()
        val uri = SoundStore.uri(context, SoundStore.safeId(context, id)) ?: return
        player = runCatching {
            android.media.MediaPlayer().apply {
                setAudioAttributes(Notifications.attributesOf(context))
                setDataSource(context, uri)
                prepare()
                start()
            }
        }.getOrNull()
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }
}
