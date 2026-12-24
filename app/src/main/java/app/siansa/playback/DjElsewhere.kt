package app.siansa.playback

import app.siansa.playback.dlna.Dlna

/** The TV or speaker the music plays on, by name; null while it plays on this phone. */
fun playsOn(): String? = Dlna.selected.value?.name ?: Cast.status.value.device

/**
 * A DJ mix on a TV or speaker. The device plays each song by itself, so the mix's songs follow each other without
 * blends, and nothing said so. A short note does, once for each device for as long as the playback service runs: told
 * with every DJ mix, it would only be in the way.
 */
internal class DjElsewhere {
    private val told = HashSet<String>()

    /** The note for a DJ mix ([dj]) that plays on [device] (null on this phone); null when there's nothing to say. */
    fun note(device: String?, dj: Boolean): String? =
        if (device == null || !dj || !told.add(device)) null
        else "On $device the DJ mix plays without blends. On the phone it blends, over Bluetooth too."

    /**
     * Whether to ask about Untouched playback ([untouched]) as [songs] songs come back to the phone: a DJ mix ([dj])
     * started elsewhere wasn't asked about, and couldn't blend here.
     */
    fun asksOnReturn(dj: Boolean, untouched: Boolean, songs: Int): Boolean = dj && untouched && songs > 0
}
