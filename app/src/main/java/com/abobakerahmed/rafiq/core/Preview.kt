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

    /**
     * Set by a preview screen the moment it ends, and read once by the page that opened it. The
     * broadcast is sent while that page is paused, so a page that only listens for it can miss it;
     * this flag is read again when the page comes back to the front, which cannot be missed.
     */
    @Volatile
    private var endedFlag = false

    fun markEnded() {
        endedFlag = true
    }

    fun takeEnded(): Boolean {
        val was = endedFlag
        endedFlag = false
        return was
    }
}

/**
 * The sound a preview is playing, held in one place so that whoever ends the preview can end the
 * sound too, including a full-screen screen that was opened over the settings and does not own the
 * player itself.
 */
object PreviewAudio {
    private var player: android.media.MediaPlayer? = null

    /**
     * A screen that plays its own tone (the reminder and occasion editors) hands over the way to
     * stop it, so the volume keys and «إيقاف» reach that sound too. Without this the sound was
     * invisible to the shared layer and a key press did nothing while it played.
     */
    private var adoptedStop: (() -> Unit)? = null

    val playing: Boolean get() = player != null || adoptedStop != null

    /** Takes over a sound another screen is playing, by the one call that ends it. */
    fun adopt(context: android.content.Context, stop: () -> Unit) {
        adoptedStop = stop
        AlertSession.start(context)
    }

    /** Called when the adopting screen has ended its sound by itself. */
    fun releaseAdopted() {
        adoptedStop = null
        AlertSession.stopIfSilent()
    }

    /** The stream the preview is on, for «مستوى الصوت». */
    @Volatile
    var playingStream: Int = android.media.AudioManager.STREAM_NOTIFICATION
        private set

    /** A screen that adopted its own player tells the layer which stream that player is on. */
    fun playingStreamOf(stream: Int) { playingStream = stream }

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
        playingStream = Notifications.attributesOf(context).volumeControlStream
        // The preview sounds exactly as the alert will: the chosen type's own level.
        runCatching { player?.setVolume(Notifications.levelOf(context), Notifications.levelOf(context)) }
        if (player != null) AlertSession.start(context)
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        onVolumeKey = null
        val adopted = adoptedStop
        adoptedStop = null
        runCatching { adopted?.invoke() }
        AlertSession.stopIfSilent()
    }

    /**
     * What the volume keys do while a preview is playing. The settings page sets this when it starts
     * one, so «إجراءات أزرار الصوت» works in «وضع معاينة» exactly as it does on a live alert.
     */
    var onVolumeKey: ((Int, Boolean) -> Unit)? = null

    /** Silences the preview without ending it, for the mute action. */
    fun mute() {
        runCatching { player?.setVolume(0f, 0f) }
        // A screen's own player has no mute of its own: silencing it means ending it.
        val adopted = adoptedStop
        adoptedStop = null
        runCatching { adopted?.invoke() }
    }

    /** The preview's own loudness, for «مستوى الصوت». */
    fun setLevel(level: Float) {
        runCatching { player?.setVolume(level, level) }
    }
}
