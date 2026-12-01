package com.eterno.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/** One row of a layer list: name, selection and visibility. */
@Composable
private fun LayerRow(name: String, detail: String, selected: Boolean, visible: Boolean,
                     onSelect: () -> Unit, onVisible: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (selected) EternoColors.Selected else EternoColors.Card)
            .border(1.dp, if (selected) EternoColors.Accent else EternoColors.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (visible) EternoColors.Text else EternoColors.Muted)
            Text(detail, fontSize = 11.sp, color = EternoColors.Muted, maxLines = 1)
        }
        Switch(checked = visible, onCheckedChange = onVisible)
    }
}

@Composable
private fun SmallAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        Text(label, fontSize = 12.sp)
    }
}

/** Elements: library, user PNGs, order, transform and motion of the selected element. */
@Composable
internal fun AmbientElementsPanel(cfg: AmbientConfig, onChange: (AmbientConfig) -> Unit, onImportPng: () -> Unit) {
    var selectedId by remember { mutableStateOf(cfg.elements.lastOrNull()?.id) }
    val selected = cfg.elements.firstOrNull { it.id == selectedId }
    Text("Adicionar elemento", fontWeight = FontWeight.SemiBold)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AmbientEdit.LIBRARY.forEach { item ->
            AssistChip(onClick = {
                val next = AmbientEdit.add(cfg, item); onChange(next); selectedId = next.elements.lastOrNull()?.id
            }, label = { Text(item.label) })
        }
        AssistChip(onClick = onImportPng, label = { Text("Importar PNG") })
    }
    if (cfg.elements.size >= AmbientCompositionJson.MAX_ELEMENTS)
        Text("Limite de ${AmbientCompositionJson.MAX_ELEMENTS} elementos atingido.", fontSize = 12.sp, color = EternoColors.Warning)
    Text("Camadas · a de cima fica na frente", fontWeight = FontWeight.SemiBold)
    // Front-most first, like layer panels in design tools.
    cfg.elements.asReversed().forEach { e ->
        LayerRow(e.name, if (e.anim == AmbientAnim.NONE) "Parado" else e.anim.label, e.id == selectedId, e.visible,
            onSelect = { selectedId = e.id }, onVisible = { onChange(AmbientEdit.replace(cfg, e.copy(visible = it))) })
    }
    val e = selected ?: return
    HorizontalDivider(color = EternoColors.Divider)
    Text(e.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallAction("Para frente") { onChange(AmbientEdit.move(cfg, e.id, +1)) }
        SmallAction("Para trás") { onChange(AmbientEdit.move(cfg, e.id, -1)) }
        SmallAction("Duplicar") { val n = AmbientEdit.duplicate(cfg, e.id); onChange(n); selectedId = n.elements.getOrNull(n.elements.indexOfFirst { it.id == e.id } + 1)?.id }
        SmallAction(if (e.locked) "Desbloquear" else "Bloquear") { onChange(AmbientEdit.replace(cfg, e.copy(locked = !e.locked))) }
        SmallAction("Remover", enabled = !e.locked) { onChange(AmbientEdit.remove(cfg, e.id)); selectedId = null }
    }
    if (e.locked) { Text("Elemento bloqueado: desbloqueie para editar.", fontSize = 12.sp, color = EternoColors.Muted); return }
    fun set(n: AmbientElement) = onChange(AmbientEdit.replace(cfg, n))
    AmbientField("Nome", e.name) { set(e.copy(name = it.take(60))) }
    AmbientSlider("Posição X", e.x, -.2f..1.2f) { set(e.copy(x = it)) }
    AmbientSlider("Posição Y", e.y, -.2f..1.2f) { set(e.copy(y = it)) }
    AmbientSlider("Tamanho", e.scale, .03f..1.4f) { set(e.copy(scale = it)) }
    AmbientSlider("Rotação", e.rotation, -180f..180f) { set(e.copy(rotation = it)) }
    AmbientSlider("Opacidade", e.opacity, 0f..1f) { set(e.copy(opacity = it)) }
    AmbientToggle("Espelhar", e.flip) { set(e.copy(flip = it)) }
    AmbientSlider("Sombra", e.shadow, 0f..1f) { set(e.copy(shadow = it)) }
    if (!e.asset.startsWith("proc:")) {
        Text("Animação", fontWeight = FontWeight.SemiBold)
        AmbientChoices(AmbientAnim.values().filter { it != AmbientAnim.FLICKER }, e.anim, { it.label }) { set(e.copy(anim = it)) }
    }
    if (e.anim != AmbientAnim.NONE) {
        AmbientSlider("Intensidade da animação", e.animAmount, 0f..2f) { set(e.copy(animAmount = it)) }
        AmbientSlider("Velocidade", e.animSpeed, .2f..2.5f) { set(e.copy(animSpeed = it)) }
        AmbientSlider("Defasagem", e.animPhase, 0f..6.28f) { set(e.copy(animPhase = it)) }
        if (e.anim == AmbientAnim.PENDULUM || e.anim == AmbientAnim.CHIME || e.anim == AmbientAnim.BREATHE)
            AmbientSlider("Reflexo no metal", e.glint, 0f..1f) { set(e.copy(glint = it)) }
        Text("A velocidade é ajustada para fechar o ciclo do loop sem emenda.", fontSize = 11.sp, color = EternoColors.Muted)
    }
}

/** Particle layers: several at once, each in its own depth plane. */
@Composable
internal fun AmbientParticlesPanel(cfg: AmbientConfig, onChange: (AmbientConfig) -> Unit) {
    var selectedId by remember { mutableStateOf(cfg.particleLayers.firstOrNull()?.id) }
    Text("Adicionar camada de partículas", fontWeight = FontWeight.SemiBold)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AmbientParticleKind.values().forEach { k ->
            AssistChip(enabled = cfg.particleLayers.size < AmbientCompositionJson.MAX_PARTICLE_LAYERS,
                onClick = { val n = AmbientEdit.addParticles(cfg, k); onChange(n); selectedId = n.particleLayers.lastOrNull()?.id },
                label = { Text(k.label) })
        }
    }
    cfg.particleLayers.forEach { layer ->
        LayerRow(layer.kind.label, layer.depth.label + " · " + layer.density, layer.id == selectedId, layer.visible,
            onSelect = { selectedId = layer.id }, onVisible = { onChange(AmbientEdit.replace(cfg, layer.copy(visible = it))) })
    }
    val p = cfg.particleLayers.firstOrNull { it.id == selectedId } ?: return
    fun set(n: AmbientParticleLayer) = onChange(AmbientEdit.replace(cfg, n))
    HorizontalDivider(color = EternoColors.Divider)
    AmbientChoices(AmbientDepth.values().toList(), p.depth, { it.label }) { set(p.copy(depth = it)) }
    AmbientSlider("Densidade", p.density.toFloat(), 0f..AmbientCompositionJson.MAX_PARTICLES.toFloat()) { set(p.copy(density = it.toInt())) }
    AmbientSlider("Velocidade", p.speed, .1f..3f) { set(p.copy(speed = it)) }
    AmbientSlider("Tamanho mínimo", p.sizeMin, .3f..20f) { set(p.copy(sizeMin = it, sizeMax = maxOf(it, p.sizeMax))) }
    AmbientSlider("Tamanho máximo", p.sizeMax, .3f..40f) { set(p.copy(sizeMax = maxOf(it, p.sizeMin))) }
    AmbientSlider("Vento", p.wind, -2f..2f) { set(p.copy(wind = it)) }
    AmbientSlider("Turbulência", p.turbulence, 0f..2f) { set(p.copy(turbulence = it)) }
    AmbientSlider("Opacidade", p.opacity, 0f..1f) { set(p.copy(opacity = it)) }
    AmbientSlider("Desfoque", p.blur, 0f..1f) { set(p.copy(blur = it)) }
    AmbientField("Cor · HEX", "#%06X".format(p.color and 0xFFFFFF)) { hex ->
        runCatching { android.graphics.Color.parseColor(hex.trim()) }.getOrNull()?.let { set(p.copy(color = it)) }
    }
    AmbientSlider("Variação (seed)", p.seed.toFloat(), 1f..500f) { set(p.copy(seed = it.toInt())) }
    SmallAction("Remover camada") { onChange(AmbientEdit.removeParticles(cfg, p.id)); selectedId = null }
}

/** Light sets: tree, garland, windows, candles. */
@Composable
internal fun AmbientLightsPanel(cfg: AmbientConfig, onChange: (AmbientConfig) -> Unit) {
    if (cfg.lights.isEmpty()) { Text("Este template não tem luzes.", color = EternoColors.Muted); return }
    var selectedId by remember { mutableStateOf(cfg.lights.first().id) }
    cfg.lights.forEach { l ->
        LayerRow(l.name, l.mode.label + " · " + l.count + " luzes", l.id == selectedId, l.visible,
            onSelect = { selectedId = l.id }, onVisible = { onChange(AmbientEdit.replace(cfg, l.copy(visible = it))) })
    }
    val l = cfg.lights.firstOrNull { it.id == selectedId } ?: return
    fun set(n: AmbientLights) = onChange(AmbientEdit.replace(cfg, n))
    HorizontalDivider(color = EternoColors.Divider)
    Text("Modo", fontWeight = FontWeight.SemiBold)
    AmbientChoices(AmbientLightMode.values().toList(), l.mode, { it.label }) { set(l.copy(mode = it)) }
    Text("Cores", fontWeight = FontWeight.SemiBold)
    AmbientChoices(AmbientLightPalette.values().toList(), l.palette, { it.label }) { set(l.copy(palette = it)) }
    AmbientSlider("Intensidade", l.intensity, 0f..1.5f) { set(l.copy(intensity = it)) }
    AmbientSlider("Velocidade", l.speed, .1f..3f) { set(l.copy(speed = it)) }
    AmbientSlider("Tamanho", l.radius, 1f..if (l.radius > 30f) 160f else 30f) { set(l.copy(radius = it)) }
    AmbientSlider("Variação (seed)", l.seed.toFloat(), 1f..200f) { set(l.copy(seed = it.toInt())) }
}
