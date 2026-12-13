package com.aura.tv.ui.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import java.util.Locale

/**
 * Langues préférées (audio, sous-titres), mémorisées au dernier choix fait dans le panneau du lecteur
 * et appliquées à toutes les lectures suivantes. Aucune donnée sensible.
 */
class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("aura_player", Context.MODE_PRIVATE)

    /** Code de langue audio (« fr », « en »…) ; par défaut la langue du téléviseur. */
    var audioLanguage: String?
        get() = prefs.getString(KEY_AUDIO, null)
        set(value) = prefs.edit().putString(KEY_AUDIO, value).apply()

    /** Code de langue des sous-titres ; `null` = désactivés. */
    var textLanguage: String?
        get() = prefs.getString(KEY_TEXT, null)
        set(value) = prefs.edit().putString(KEY_TEXT, value).apply()

    fun applyTo(params: TrackSelectionParameters): TrackSelectionParameters =
        params.buildUpon()
            .setPreferredAudioLanguage(audioLanguage ?: Locale.getDefault().language)
            .apply {
                val text = textLanguage
                if (text == null) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(text)
            }
            .build()

    private companion object {
        const val KEY_AUDIO = "audio_language"
        const val KEY_TEXT = "text_language"
    }
}
