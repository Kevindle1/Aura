package com.aura.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.ui.AuraApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AuraApplication).container
        setContent {
            AuraTheme {
                AuraApp(container, showIntro = savedInstanceState == null)
            }
        }
    }

    /** Retour au premier plan (veille, autre app) : catalogues et guide de plus de 12 h rafraîchis en arrière-plan. */
    override fun onStart() {
        super.onStart()
        (application as AuraApplication).container.sources?.refreshStale()
    }
}
