package com.eterno.visualizer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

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
        typography=EternoTypography,shapes=EternoShapes,content=content)
}
