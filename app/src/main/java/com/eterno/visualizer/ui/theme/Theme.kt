package com.eterno.visualizer.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val StudioDark = darkColorScheme(
    primary=EternoColors.Accent,
    onPrimary=EternoColors.OnAccent,
    secondary=EternoColors.Success,
    onSecondary=EternoColors.OnAccent,
    background=EternoColors.Background,
    onBackground=EternoColors.Text,
    surface=EternoColors.Surface,
    onSurface=EternoColors.Text,
    surfaceVariant=EternoColors.Elevated,
    onSurfaceVariant=EternoColors.Muted,
    outline=EternoColors.Divider,
    error=EternoColors.Error
)

@Composable
fun EternoTheme(content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=StudioDark,
        typography=EternoTypography,shapes=EternoShapes) {
        // Material3's default LocalContentColor is black. Screens that draw on the dark
        // background without a Surface (the Ambient Studio did) got black, invisible text.
        // The whole app is dark, so the default content colour is the light text token.
        CompositionLocalProvider(LocalContentColor provides EternoColors.Text, content = content)
    }
}
