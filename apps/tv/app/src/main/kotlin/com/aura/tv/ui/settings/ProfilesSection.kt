package com.aura.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.sources.Household
import com.aura.tv.sources.Profile
import com.aura.tv.sources.ProfileStore
import com.aura.tv.ui.common.TvSearchField
import com.aura.tv.ui.profiles.ProfileAvatar

/**
 * Réglages › Profils : renommer, supprimer (avec confirmation : la progression et la liste du
 * profil sont effacées), ajouter. Le dernier profil ne peut pas être supprimé.
 */
@Composable
fun ProfilesSection(household: Household, buttonModifier: (String) -> Modifier) {
    val state by household.store.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.profiles.forEach { p ->
                    ProfileRow(
                        profile = p,
                        active = p.id == state.activeId,
                        canDelete = state.profiles.size > 1,
                        onRename = { household.store.rename(p.id, it) },
                        onDelete = { household.remove(p.id) },
                        buttonModifier = buttonModifier,
                    )
                }
            }
        }
        if (state.profiles.size < ProfileStore.MAX) {
            var name by remember { mutableStateOf("") }
            SettingsCard("Ajouter un profil", "Jusqu'à ${ProfileStore.MAX} profils. Chacun garde sa progression et « Ma liste ».") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvSearchField(name, { name = it.take(20) }, "Prénom", "newProfileName", buttonModifier("newName"), width = 380.dp, icon = AuraIcons.Person)
                    Spacer(Modifier.width(16.dp))
                    AuraButton(
                        "Ajouter",
                        onClick = { if (household.store.add(name) != null) name = "" },
                        icon = AuraIcons.Check,
                        modifier = buttonModifier("newProfile").testTag("newProfile"),
                    )
                }
            }
        } else {
            SettingsCard("Ajouter un profil", "Le nombre maximal de ${ProfileStore.MAX} profils est atteint.")
        }
    }
}

@Composable
private fun ProfileRow(
    profile: Profile,
    active: Boolean,
    canDelete: Boolean,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    buttonModifier: (String) -> Modifier,
) {
    var renaming by remember(profile.id) { mutableStateOf(false) }
    var draft by remember(profile.id) { mutableStateOf(profile.name) }
    var confirmDelete by remember(profile.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AuraColors.SurfaceRaised)
            .padding(horizontal = 18.dp, vertical = 14.dp).testTag("profileRow_${profile.id}"),
    ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProfileAvatar(profile, 52.dp)
        Spacer(Modifier.width(18.dp))
        if (renaming) {
            TvSearchField(draft, { draft = it.take(20) }, "Prénom", "renameField_${profile.id}", buttonModifier("rename:${profile.id}:field"), width = 300.dp, icon = AuraIcons.Person)
            Spacer(Modifier.weight(1f))
            AuraButton("Valider", onClick = { onRename(draft); renaming = false }, icon = AuraIcons.Check,
                modifier = buttonModifier("rename:${profile.id}:ok").testTag("renameOk_${profile.id}"))
        } else {
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = AuraTheme.type.title, maxLines = 1)
                if (active) Text("Profil actuel", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, maxLines = 1)
            }
            if (confirmDelete) {
                AuraButton("Confirmer", onClick = { confirmDelete = false; onDelete() },
                    modifier = buttonModifier("delete:${profile.id}:ok").testTag("deleteProfileOk_${profile.id}"))
                Spacer(Modifier.width(12.dp))
                AuraButton("Annuler", onClick = { confirmDelete = false }, modifier = buttonModifier("delete:${profile.id}:no"))
            } else {
                AuraButton("Renommer", onClick = { draft = profile.name; renaming = true },
                    modifier = buttonModifier("rename:${profile.id}").testTag("renameProfile_${profile.id}"))
                if (canDelete) {
                    Spacer(Modifier.width(12.dp))
                    AuraButton("Supprimer", onClick = { confirmDelete = true },
                        modifier = buttonModifier("delete:${profile.id}").testTag("deleteProfile_${profile.id}"))
                }
            }
        }
    }
    if (confirmDelete) {
        Text(
            "Supprimer ${profile.name} efface aussi sa progression et sa liste.",
            style = AuraTheme.type.body,
            color = AuraColors.OnSurface,
            modifier = Modifier.padding(start = 70.dp, top = 10.dp),
        )
    }
    }
}
