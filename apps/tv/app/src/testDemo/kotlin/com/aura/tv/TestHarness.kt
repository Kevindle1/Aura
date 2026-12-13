package com.aura.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.core.app.ApplicationProvider
import com.aura.tv.data.CatalogFactory
import com.aura.tv.sources.Vault
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.LocalSynchronousImages
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.shell.LocalNow
import java.time.ZonedDateTime
import java.time.ZoneId
import java.util.TimeZone

/** Heure figée des tests : samedi 12 décembre 2026, 20:50 (Paris). */
val FIXED_NOW: Long = ZonedDateTime.of(2026, 12, 12, 20, 50, 0, 0, ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()

/** Qualificatifs Robolectric d'un téléviseur 1080p (canevas 960×540 dp, xhdpi). */
const val TV_QUALIFIERS = "w960dp-h540dp-land-television-xhdpi"

class RecordingNavigator {
    val events = mutableListOf<String>()
    val navigator = AuraNavigator(
        openMovie = { events += "movie:${it.value}" },
        openSeries = { events += "series:${it.value}" },
        play = { id, resume -> events += "play:${id.value}:$resume" },
        back = { events += "back" },
        openPlatform = { events += "platform:${it?.id ?: "aura"}" },
        openGuide = { events += "guide:${it?.value.orEmpty()}" },
        openAddSource = { events += "addSource" },
    )
}

fun testContainer(): AppContainer {
    TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
    return CatalogFactory.create(ApplicationProvider.getApplicationContext(), now = FIXED_NOW, clock = { FIXED_NOW }, vault = TestVault())
}

/** Le Keystore Android n'existe pas sous Robolectric : coffre de test (réversible, jamais en clair). */
class TestVault : Vault {
    override fun seal(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    override fun open(sealed: ByteArray) = sealed.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
}

@Composable
fun AuraTestHarness(container: AppContainer, content: @Composable () -> Unit) {
    AuraTheme {
        CompositionLocalProvider(
            LocalAppContainer provides container,
            LocalSynchronousImages provides true,
            LocalNow provides FIXED_NOW,
            com.aura.tv.ui.common.LocalVideoPreview provides false,
        ) {
            // Même fond que la navigation de l'app : les captures montrent ce que voit l'utilisateur.
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize().background(com.aura.tv.designsystem.AuraColors.Background),
            ) { content() }
        }
    }
}
