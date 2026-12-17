package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.ApkadeApp
import com.example.ui.state.ApkadeViewModel
import com.example.ui.theme.ApkadeTheme
import com.example.ui.theme.ThemeMode
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: ApkadeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val isDark = when (prefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            SideEffect {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val baseContext = LocalContext.current
            val systemLocale = remember {
                val sysLocales = android.content.res.Resources.getSystem().configuration.locales
                if (!sysLocales.isEmpty) sysLocales[0] else Locale.getDefault()
            }
            val resolvedLocale = remember(prefs.languageTag, systemLocale) {
                if (prefs.languageTag == "system") {
                    systemLocale
                } else {
                    Locale.forLanguageTag(prefs.languageTag)
                }
            }
            val localizedConfig = remember(baseContext, resolvedLocale, prefs.languageTag) {
                Locale.setDefault(resolvedLocale)
                Configuration(baseContext.resources.configuration).apply {
                    setLocale(resolvedLocale)
                    setLayoutDirection(resolvedLocale)
                }
            }
            val localizedContext = remember(baseContext, localizedConfig, prefs.languageTag) {
                val curLocales = baseContext.resources.configuration.locales
                val curLang = if (!curLocales.isEmpty) curLocales[0]?.language else null
                if (prefs.languageTag == "system" && curLang == systemLocale.language) {
                    baseContext
                } else {
                    val configCtx = baseContext.createConfigurationContext(localizedConfig)
                    object : ContextWrapper(baseContext) {
                        override fun getResources() = configCtx.resources
                    }
                }
            }
            val layoutDirection = if (resolvedLocale.language in setOf("ar", "he", "fa", "ur")) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                androidx.compose.ui.platform.LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection,
            ) {
                ApkadeTheme(themeMode = prefs.themeMode) {
                    ApkadeApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshInstalledStates()
        viewModel.refreshConnectedGamepads()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && viewModel.onHardwareKeyCaptured(event.keyCode)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
