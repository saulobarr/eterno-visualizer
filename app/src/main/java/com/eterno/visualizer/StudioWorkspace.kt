package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Deep = Color(0xFF080A12)
private val Panel = Color(0xFF141824)
private val Edge = Color(0xFF292F40)
private val Glow = Color(0xFFB5A1FF)
private val TextWhite = Color(0xFFF3F3FA)
private val Secondary = Color(0xFF99A6BA)
private val Mint = Color(0xFF7DE2DB)

@Composable
internal fun StudioWorkspace(
    projects: List<StudioProject>, hasSession: Boolean,
    onNew: () -> Unit, onImport: () -> Unit,
    onBackup: () -> Unit, onRestore: () -> Unit, onContinue: () -> Unit,
    onOpen: (String) -> Unit, onTemplate: (StudioPreset) -> Unit,
    onRename: (String, String) -> Unit, onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    var section by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<StudioProject?>(null) }
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<StudioProject?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Deep).navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 38.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(43.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Glow, Mint))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("∞", color = Deep, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("ETERNO", color = TextWhite, fontSize = 17.sp,
                        fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("CREATIVE WORKSPACE", color = Secondary, fontSize = 9.sp,
                        letterSpacing = 1.6.sp)
                }
                Spacer(Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF29243E),
                    border = BorderStroke(1.dp, Glow.copy(alpha = .25f))) {
                    Text("STUDIO 5.5", color = Glow, fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }
        item {
            Column {
                Spacer(Modifier.height(12.dp))
                Text("WORKSPACE  /  01", color = Mint, letterSpacing = 1.6.sp,
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Text("Sua próxima ideia\ncomeça aqui.", color = TextWhite,
                    fontSize = 35.sp, lineHeight = 39.sp,
                    letterSpacing = (-1f).sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(10.dp))
                Text("Crie, experimente e organize suas composições.",
                    color = Secondary, fontSize = 13.sp)
            }
        }
        item {
            Box(Modifier.fillMaxWidth().height(178.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(
                    Color(0xFF2D214A), Color(0xFF111B31), Color(0xFF101822)
                )))) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width * .67f, size.height * .47f)
                    val radius = size.height * .29f
                    for (i in 0 until 128) {
                        val a = i * 6.2831853f / 128f
                        val r = radius * (1f + .13f * sin(a * 5f) + .07f * cos(a * 11f))
                        drawCircle(if (i % 3 == 0) Mint else Glow.copy(alpha = .73f),
                            radius = if (i % 4 == 0) 2f else 1.45f,
                            center = Offset(center.x + r * cos(a), center.y + r * sin(a)))
                    }
                    for (k in 1..4) {
                        drawCircle(Glow.copy(alpha = .055f), radius = radius * (1f + k * .17f),
                            center = center)
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                    Text("VISUAL ENGINE", color = Mint, letterSpacing = 1.6.sp,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("Transforme som em imagem", color = TextWhite,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onNew, modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Glow)) {
                    Text("+  Novo projeto", color = Deep, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onImport,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Edge)) {
                    Text("↥  Importar áudio", color = TextWhite, fontSize = 12.sp)
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = Panel,
                border = BorderStroke(1.dp, Edge)) {
                Column(Modifier.fillMaxWidth().padding(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("✧", color = Mint, fontSize = 20.sp)
                        Spacer(Modifier.width(9.dp))
                        Text("Proteja suas criações", color = TextWhite,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text("Backup JSON portátil das configurações. As músicas não são copiadas.",
                        color = Secondary, fontSize = 11.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = onBackup, enabled = projects.isNotEmpty()) {
                            Text("↓ Exportar backup", fontSize = 12.sp)
                        }
                        TextButton(onClick = onRestore) {
                            Text("↑ Restaurar", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        if (hasSession) {
            item {
                Surface(Modifier.fillMaxWidth().clickable(onClick = onContinue),
                    shape = RoundedCornerShape(14.dp), color = Panel,
                    border = BorderStroke(1.dp, Edge)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("▶", color = Mint)
                        Spacer(Modifier.width(12.dp))
                        Text("Retomar sessão de áudio", color = TextWhite,
                            fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("›", color = Glow, fontSize = 24.sp)
                    }
                }
            }
        }
        item {
            Column {
                Text("BIBLIOTECA CRIATIVA", color = Secondary, fontSize = 10.sp,
                    letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkspaceFilter("Meus projetos", section == 0) { section = 0 }
                    WorkspaceFilter("Estilos", section == 1) { section = 1 }
                }
                Spacer(Modifier.height(15.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (section == 0) "Projetos recentes" else "Comece com um estilo",
                        color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.weight(1f))
                    if (section == 0) Text(StudioPreviewPresentation.savedProjectCount(projects.size),
                        color = Secondary, fontSize = 11.sp)
                }
            }
        }
        if (section == 0) {
            if (projects.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(18.dp), color = Panel,
                        border = BorderStroke(1.dp, Edge)) {
                        Column(Modifier.fillMaxWidth().padding(25.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("✧", color = Glow, fontSize = 35.sp)
                            Text("Sua biblioteca começa aqui", color = TextWhite,
                                fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text("Crie um projeto ou explore os estilos disponíveis.",
                                color = Secondary, fontSize = 12.sp)
                        }
                    }
                }
            }
            items(projects, key = { it.id }) { project ->
                WorkspaceProjectCard(
                    project = project, onOpen = { onOpen(project.id) },
                    onRename = { renaming = project; name = project.name },
                    onDuplicate = { onDuplicate(project.id) },
                    onDelete = { deleting = project }
                )
            }
        } else {
            item {
                Text("Bases para começar ou recriar o visual do seu .viz.",
                    color = Secondary, fontSize = 12.sp)
            }
            items(listOf(
                StudioPreset.NEBULA_PULSE, StudioPreset.NEON_GRID,
                StudioPreset.LIQUID_AURA, StudioPreset.KALEIDO_BLOOM,
                StudioPreset.CINEMATIC_EQ, StudioPreset.AVEE_REFERENCE,
                StudioPreset.AURA, StudioPreset.MINIMAL,
                StudioPreset.NIGHTDRIVE, StudioPreset.PRISM_ORB)) { preset ->
                Surface(Modifier.fillMaxWidth().clickable { onTemplate(preset) },
                    shape = RoundedCornerShape(17.dp), color = Panel,
                    border = BorderStroke(1.dp, Edge)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(49.dp).clip(RoundedCornerShape(13.dp))
                            .background(Brush.linearGradient(listOf(
                                preset.apply().artPalette().middle, Color(0xFF10121C)
                            ))), contentAlignment = Alignment.Center) {
                            Text("✦", color = TextWhite, fontSize = 21.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(preset.label, color = TextWhite,
                                fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(preset.subtitle, color = Secondary, fontSize = 11.sp)
                        }
                        Text("›", color = Glow, fontSize = 24.sp)
                    }
                }
            }
        }
        item {
            Text("ETERNO STUDIO  /  CREATIVE FOUNDATION",
                color = Secondary.copy(alpha = .6f), letterSpacing = 1.2.sp, fontSize = 10.sp)
        }
    }

    renaming?.let { project ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Renomear projeto") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it.take(48) },
                label = { Text("Nome") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                onRename(project.id, name); renaming = null
            }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } }
        )
    }
    deleting?.let { project ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Excluir projeto?") },
            text = { Text("O projeto “" + project.name +
                "” será excluído deste aparelho. O arquivo de áudio original não será apagado.") },
            confirmButton = { TextButton(onClick = {
                onDelete(project.id); deleting = null
            }) { Text("Excluir", color = Color(0xFFFF9098)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun WorkspaceFilter(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (active) Color(0xFF29243D) else Panel,
        border = BorderStroke(1.dp, if (active) Glow.copy(alpha = .55f) else Edge)) {
        Text(label, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            color = if (active) Glow else Secondary, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WorkspaceProjectCard(
    project: StudioProject, onOpen: () -> Unit, onRename: () -> Unit,
    onDuplicate: () -> Unit, onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val tint = when (project.scene) {
        StudioScene.CHROME_PULSE -> Color(0xFFE0E5FC)
        StudioScene.FLAME_REACTOR -> Color(0xFFFFA47C)
        StudioScene.TIDAL_FLOW -> Color(0xFF78DCF4)
        StudioScene.AURORA_DREAM -> Color(0xFF81EACB)
        StudioScene.PRISM_ORB -> Color(0xFFC4A2FF)
        StudioScene.AURA -> Color(0xFFB5A1FF)
        else -> Glow
    }
    Surface(Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(17.dp), color = Panel,
        border = BorderStroke(1.dp, Edge)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(66.dp).clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = .33f),
                    Color(0xFF131724)))), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(45.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    for (i in 0..39) {
                        val a = i / 40f * 6.2831853f
                        val r = size.minDimension * (.29f + .07f * sin(a * 7f))
                        drawCircle(tint, 1.35f,
                            Offset(center.x + r * cos(a), center.y + r * sin(a)))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(project.name, color = TextWhite, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(if (project.audioUri == null && project.audioName != null)
                    project.audioName + " · revincular" else
                    project.audioName ?: "Sem faixa vinculada",
                    color = Secondary, fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text(SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
                    .format(Date(project.updatedAt)), color = Secondary.copy(alpha = .72f),
                    fontSize = 10.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("•••", color = TextWhite) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Abrir") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Renomear") },
                        onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicar") },
                        onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Excluir", color = Color(0xFFFF9098)) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
