package com.aura.tv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.aura.tv.data.CatalogFactory
import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.ProgressRepository
import com.aura.tv.sources.CatalogPrefs
import com.aura.tv.sources.Parental
import com.aura.tv.sources.SourceManager

/**
 * Conteneur de dépendances manuel (ADR : pas de framework d'injection pour une app de cette taille).
 * Le catalogue est fourni par le flavor : démonstration ou production.
 */
class AppContainer(
    val catalog: CatalogRepository,
    val progress: ProgressRepository,
    val favorites: FavoritesRepository,
    /** Sources de l'utilisateur (M3U, Xtream, Jellyfin, Emby). `null` = pas de gestion de sources (tests). */
    val sources: SourceManager? = null,
    /** Numérotation des chaînes (plan Freebox officiel embarqué) : saisie d'un numéro à la télécommande. */
    val channelPlan: ChannelPlan = ChannelPlan.free(),
    /** Contrôle parental (code PIN). `null` = désactivé (tests). */
    val parental: Parental? = null,
    /** Catégories / pays masqués et chaînes favorites. `null` = désactivé (tests). */
    val catalogPrefs: CatalogPrefs? = null,
    /** Profils du foyer (« Qui regarde ? »). `null` = un seul utilisateur (tests). */
    val household: com.aura.tv.sources.Household? = null,
)

class AuraApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.aura.tv.data.CrashReport.install(this)
        container = CatalogFactory.create(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Les téléviseurs ont peu de RAM : cache mémoire plafonné à 20 % de la mémoire de l'app.
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
            .crossfade(true)
            .build()
}
