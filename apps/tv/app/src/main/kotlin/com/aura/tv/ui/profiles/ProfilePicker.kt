package com.aura.tv.ui.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraSerif
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.sources.Household
import com.aura.tv.sources.Profile
import com.aura.tv.sources.ProfileStore
import com.aura.tv.ui.common.TvSearchField
import com.aura.tv.ui.common.tryRequestFocus
import com.aura.tv.ui.home.AuroraBackground

/** Couleurs des avatars : uniquement la palette AURA (verts et gris). */
private val AvatarColors = listOf(
    AuraColors.Accent to AuraColors.OnSurface,
    AuraColors.AccentBright to AuraColors.OnSurface,
    AuraColors.OnSurfaceMuted to AuraColors.Background,
    AuraColors.OnSurface to AuraColors.Background,
    AuraColors.SurfaceRaised to AuraColors.OnSurface,
)

fun avatarColors(profile: Profile): Pair<Color, Color> = AvatarColors[profile.color.mod(AvatarColors.size)]

/** Pastille ronde à l'initiale du profil. */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, modifier: Modifier = Modifier) {
    val (bg, fg) = avatarColors(profile)
    Box(
        modifier.size(size).clip(CircleShape).background(bg)
            .then(if (bg == AuraColors.SurfaceRaised) Modifier.border(1.dp, AuraColors.OnSurfaceMuted.copy(alpha = 0.5f), CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            profile.initial,
            style = AuraTheme.type.headline.copy(fontFamily = AuraSerif, fontSize = (size.value * 0.48f).sp, lineHeight = (size.value * 0.56f).sp),
            color = fg,
        )
    }
}

/**
 * « Qui regarde ? » : affiché au lancement, puis depuis l'avatar de la barre du haut.
 * Chaque profil a sa propre progression et sa propre « Ma liste ».
 */
@Composable
fun ProfilePickerScreen(household: Household, onChosen: () -> Unit, onBack: (() -> Unit)? = null) {
    val state by household.store.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    val activeFocus = remember { FocusRequester() }

    if (onBack != null) BackHandler(enabled = !adding) { onBack() }

    Box(Modifier.fillMaxSize().background(AuraColors.Background).testTag("profilePicker")) {
        AuroraBackground()
        Column(
            Modifier.fillMaxSize().padding(top = 100.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("AURA", style = AuraTheme.type.title, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(18.dp))
            Text(
                if (adding) "Nouveau profil" else "Qui regarde ?",
                style = AuraTheme.type.display.copy(fontFamily = AuraSerif),
                color = AuraColors.OnSurface,
            )
            Spacer(Modifier.height(56.dp))
            if (adding) {
                AddProfileForm(
                    onCreate = { name ->
                        household.store.add(name)?.let { household.store.select(it.id); adding = false; onChosen() }
                    },
                    onCancel = { adding = false },
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(44.dp)) {
                    state.profiles.forEach { p ->
                        ProfileTile(
                            label = p.name,
                            tag = "profile_${p.id}",
                            modifier = if (p.id == state.activeId) Modifier.focusRequester(activeFocus) else Modifier,
                            onClick = { household.store.select(p.id); onChosen() },
                        ) { ProfileAvatar(p, 124.dp) }
                    }
                    if (state.profiles.size < ProfileStore.MAX) {
                        ProfileTile(label = "Ajouter", tag = "profileAdd", onClick = { adding = true }) {
                            Box(
                                Modifier.size(124.dp).clip(CircleShape)
                                    .border(2.dp, AuraColors.OnSurfaceMuted.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("+", style = AuraTheme.type.display, color = AuraColors.OnSurfaceMuted)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(56.dp))
                Text(
                    "Chaque profil garde sa progression et sa liste.",
                    style = AuraTheme.type.body,
                    color = AuraColors.OnSurfaceMuted,
                    textAlign = TextAlign.Center,
                )
                LaunchedEffect(Unit) { activeFocus.tryRequestFocus() }
            }
        }
    }
}

@Composable
private fun ProfileTile(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatar: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, label = "profileScale")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = modifier.onFocusChanged { focused = it.isFocused }.testTag(tag),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
        ) {
            Box(
                Modifier.scale(scale).padding(6.dp)
                    .border(4.dp, if (focused) AuraColors.FocusRing else Color.Transparent, CircleShape)
                    .padding(8.dp),
            ) { avatar() }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            label,
            style = AuraTheme.type.title,
            color = if (focused) AuraColors.OnSurface else AuraColors.OnSurfaceMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun AddProfileForm(onCreate: (String) -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf("") }
    BackHandler { onCancel() }
    val first = remember { FocusRequester() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TvSearchField(
            query = name,
            onQueryChange = { name = it.take(20) },
            placeholder = "Prénom",
            tag = "profileName",
            modifier = Modifier.focusRequester(first),
            width = 520.dp,
            icon = AuraIcons.Person,
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            PillButton("Créer le profil", "profileCreate", enabled = ProfileStore.cleanName(name) != null) { onCreate(name) }
            PillButton("Annuler", "profileCancel", onClick = onCancel)
        }
    }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
}

@Composable
internal fun PillButton(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(52.dp).testTag(tag),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(26.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.Surface,
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
            disabledContainerColor = AuraColors.Surface.copy(alpha = 0.5f),
            disabledContentColor = AuraColors.OnSurfaceMuted,
        ),
    ) {
        Box(Modifier.height(52.dp).padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Text(label, style = AuraTheme.type.label, color = androidx.tv.material3.LocalContentColor.current)
        }
    }
}
