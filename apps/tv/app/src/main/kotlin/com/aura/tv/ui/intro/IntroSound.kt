package com.aura.tv.ui.intro

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.aura.tv.R

/** Son joué à l'ouverture d'AURA. Choix mémorisé sur l'appareil (Réglages › Lecture et son). */
enum class IntroSound(val label: String, val description: String, val cues: IntroCues) {
    ELEGANT("Élégant", "Un coup feutré et un accord qui s'ouvre.", IntroCues(tick = 0, bloom = 250, sheen = 1_250)),
    FUN("Prout", "Le « ta-dam » d'AURA, version prout.", IntroCues(tick = 50, bloom = 420, sheen = 1_620)),
    OFF("Muet", "L'animation sans le son.", IntroCues(tick = 0, bloom = 250, sheen = 1_250)),
    ;

    val raw: Int? get() = when (this) {
        FUN -> R.raw.intro_fun
        ELEGANT -> R.raw.intro_elegant
        OFF -> null
    }
}

/** Instants (ms) où l'animation suit le son : éclat, ouverture du halo, reflet sur le logo. */
data class IntroCues(val tick: Int, val bloom: Int, val sheen: Int)

/** Préférences de l'ouverture : son choisi et animation affichée ou non. */
class IntroPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("aura_intro", Context.MODE_PRIVATE)

    var sound: IntroSound
        get() = prefs.getString(KEY_SOUND, null)?.let { runCatching { IntroSound.valueOf(it) }.getOrNull() } ?: IntroSound.ELEGANT
        set(value) = prefs.edit().putString(KEY_SOUND, value.name).apply()

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    private companion object {
        const val KEY_SOUND = "sound"
        const val KEY_ENABLED = "enabled"
    }
}

/** Joue un son court et libère le lecteur à la fin. Sans effet si le son est coupé ou indisponible. */
object IntroPlayer {
    private var current: MediaPlayer? = null

    fun play(context: Context, sound: IntroSound) {
        val res = sound.raw ?: return
        stop()
        current = runCatching {
            MediaPlayer.create(
                context.applicationContext, res,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                0,
            )?.apply {
                setOnCompletionListener { mp -> mp.release(); if (current === mp) current = null }
                start()
            }
        }.getOrNull()
    }

    fun stop() {
        current?.let { runCatching { it.stop(); it.release() } }
        current = null
    }
}
