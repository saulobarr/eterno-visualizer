package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

@Composable
internal fun StudioStylesDialog(
    settings: VisualizerSettings,
    onApply: (VisualizerSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var styles by remember { mutableStateOf(StudioStyles.load(context)) }
    var name by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<StudioStyle?>(null) }
    fun persist(list: List<StudioStyle>) { styles = list; StudioStyles.save(context, list) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EternoColors.Surface,
        title = { Text("Meus estilos", color = EternoColors.Text, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Guarda o visual inteiro: template, cores, logos, textos e ajustes. " +
                    "O nome da música não entra.", color = EternoColors.Muted, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(32) },
                        label = { Text("Nome do estilo") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                    Button(onClick = {
                        persist(StudioStyles.add(styles, name, settings, System.currentTimeMillis()))
                        name = ""
                    }, colors = ButtonDefaults.buttonColors(containerColor = EternoColors.Accent)) {
                        Text("Salvar", color = EternoColors.OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
                if (styles.isEmpty()) {
                    Text("Nenhum estilo ainda. Deixe o visual do seu jeito e salve aqui.",
                        color = EternoColors.Muted, fontSize = 12.sp)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(styles, key = { it.id }) { style ->
                            StyleRow(style,
                                onApply = { onApply(StudioStyles.apply(settings, style)); onDismiss() },
                                onDelete = { confirmDelete = style })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )

    confirmDelete?.let { style ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Apagar \"${style.name}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    persist(styles.filterNot { it.id == style.id }); confirmDelete = null
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun StyleRow(style: StudioStyle, onApply: () -> Unit, onDelete: () -> Unit) {
    val palette = style.settings.artPalette()
    Surface(shape = RoundedCornerShape(12.dp), color = EternoColors.Background,
        border = BorderStroke(1.dp, EternoColors.Divider)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).background(
                Brush.verticalGradient(listOf(palette.top, palette.middle, palette.bottom)),
                RoundedCornerShape(9.dp)))
            Column(Modifier.weight(1f)) {
                Text(style.name, color = EternoColors.Text, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(sceneLabel(style.settings.scene), color = EternoColors.Muted, fontSize = 11.sp)
            }
            TextButton(onClick = onDelete) { Text("Apagar", fontSize = 12.sp, color = EternoColors.Muted) }
            Button(onClick = onApply, contentPadding = PaddingValues(horizontal = 14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EternoColors.Accent)) {
                Text("Usar", color = EternoColors.OnAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

internal fun sceneLabel(scene: StudioScene): String =
    scene.name.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::titlecase) }
