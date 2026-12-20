package com.jmcomic.android

import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import coil.compose.LocalImageLoader
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.navigation.AppNav
import com.jmcomic.android.ui.theme.JmAccent
import com.jmcomic.android.ui.theme.JmTheme
import com.jmcomic.android.ui.theme.JmThemeMode
import com.jmcomic.android.ui.settings.FontImporter
import com.jmcomic.android.util.LocaleUtil
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleUtil.wrap(newBase))
    }

    override fun onResume() {
        super.onResume()
        AppGraph.scope.launch { runCatching { AppGraph.auth.validateSession() } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        setContent {
            val ready by AppGraph.settings.ready.collectAsState()
            val settings by AppGraph.settings.state.collectAsState()
            LaunchedEffect(Unit) {
                AppGraph.auth.events.collect { message ->
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
            }
            LaunchedEffect(settings.LockOrientation) {
                requestedOrientation = if (settings.LockOrientation != 0) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            val themeMode = when (settings.ThemeIndex) {
                1 -> JmThemeMode.Light
                2 -> JmThemeMode.Dark
                else -> JmThemeMode.Auto
            }
            val accent = if (settings.ThemeColorIndex == 1) JmAccent.Pink else JmAccent.Orange
            val fontFamily = remember(settings.FontName) {
                val file = FontImporter.fontFile(this@MainActivity, settings.FontName)
                if (file != null) {
                    runCatching {
                        androidx.compose.ui.text.font.FontFamily(
                            androidx.compose.ui.text.font.Font(file)
                        )
                    }.getOrDefault(androidx.compose.ui.text.font.FontFamily.Default)
                } else {
                    androidx.compose.ui.text.font.FontFamily.Default
                }
            }
            JmTheme(mode = themeMode, accent = accent, fontFamily = fontFamily) {
                if (!ready) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val base = LocalDensity.current
                    val scale = if (settings.IsUseScaleFactor != 0) {
                        (settings.ScaleFactor.coerceIn(85, 130) / 100f)
                    } else {
                        1f
                    }
                    val fontScale = if (settings.FontSize.toIntOrNull() != null) {
                        (settings.FontSize.toInt() / 16f).coerceIn(0.75f, 1.6f)
                    } else {
                        base.fontScale
                    }
                    val imageLoader = remember(
                        settings.EnableDoh,
                        settings.ipShuntEnabled,
                        settings.PreferCDNIP,
                        settings.PreferCDNIPImg,
                        settings.IsHttpProxy,
                        settings.HttpProxy,
                        settings.Sock5Proxy,
                    ) {
                        com.jmcomic.android.core.net.CoilClients.buildImageLoader(
                            this@MainActivity, settings, AppGraph.config,
                        )
                    }
                    CompositionLocalProvider(
                        LocalDensity provides Density(base.density * scale, fontScale),
                        LocalImageLoader provides imageLoader,
                    ) {
                        AppNav()
                    }
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
    }
}
