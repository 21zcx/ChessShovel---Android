package com.chessshovel.android.overlay

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.chessshovel.android.config.AppConfig
import com.chessshovel.android.engine.EngineResult
import com.chessshovel.android.ui.theme.*

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MenuPanel(
    visible: Boolean,
    config: AppConfig,
    engineResult: EngineResult?,
    onConfigChange: (AppConfig) -> Unit,
    onScanBoard: () -> Unit,
    onClose: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            transformOrigin = TransformOrigin(0f, 1f),
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f)
        ) + fadeIn(animationSpec = tween(180)),
        exit = scaleOut(
            transformOrigin = TransformOrigin(0f, 1f),
            animationSpec = tween(160)
        ) + fadeOut(animationSpec = tween(140)),
    ) {
        GlassCard(
            modifier = Modifier
                .width(320.dp)
                .heightIn(max = 580.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {

                // ── Header ────────────────────────────────────────
                PanelHeader(config, engineResult, onConfigChange, onClose)

                Divider(color = GlassStroke, thickness = 1.dp, modifier = Modifier.padding(vertical = 10.dp))

                ScrollContent(config, onConfigChange, onScanBoard)
            }
        }
    }
}

@Composable
private fun PanelHeader(
    config: AppConfig,
    result: EngineResult?,
    onConfigChange: (AppConfig) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Title + eval badge
        Column {
            Text("ChessShovel", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("Stockfish 19 · Maia", fontSize = 11.sp, color = TextSecondary)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Eval display
            if (config.showEval && result != null) {
                EvalBadge(result)
            }

            // Master toggle
            Switch(
                checked = config.enabled,
                onCheckedChange = { onConfigChange(config.copy(enabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BrandBG0,
                    checkedTrackColor = BrandGlowA,
                    uncheckedTrackColor = BrandBG2,
                )
            )

            // Close
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Text("✕", color = TextSecondary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun EvalBadge(result: EngineResult) {
    val cp = result.evalCp
    val mateIn = result.mateIn
    val label = when {
        mateIn != null -> if (mateIn > 0) "+M$mateIn" else "-M${-mateIn}"
        cp > 0 -> "+%.1f".format(cp / 100f)
        else -> "%.1f".format(cp / 100f)
    }
    val color = when {
        mateIn != null -> BrandBrilliant
        cp > 50  -> BrandSafe
        cp < -50 -> BrandDanger
        else -> TextSecondary
    }
    Box(
        modifier = Modifier
            .background(BrandBG2, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ScrollContent(
    config: AppConfig,
    onConfigChange: (AppConfig) -> Unit,
    onScanBoard: () -> Unit,
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ── Move display mode ─────────────────────────────────────
        SectionHeader("Move Display")
        SegmentedControl(
            options = listOf("Best" to "best", "Top 3" to "top3", "Human" to "human"),
            selected = config.mode,
            onSelect = { onConfigChange(config.copy(mode = it)) }
        )

        // ── Arrow style ───────────────────────────────────────────
        SectionHeader("Arrow Style")
        ArrowStylePicker(config, onConfigChange)

        // ── Engine settings ───────────────────────────────────────
        SectionHeader("Engine")
        LabeledSlider(
            label = "Elo  ${config.stockfishElo}",
            value = config.stockfishElo.toFloat(),
            range = 300f..3190f,
            onValueChange = { onConfigChange(config.copy(stockfishElo = it.toInt())) }
        )
        LabeledSlider(
            label = "Depth  ${config.depth}",
            value = config.depth.toFloat(),
            range = 8f..24f,
            onValueChange = { onConfigChange(config.copy(depth = it.toInt())) }
        )

        // Playing style
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Style", color = TextSecondary, fontSize = 13.sp)
            SegmentedControl(
                options = listOf("Bal" to "balanced", "Agg" to "aggressive", "Def" to "defensive"),
                selected = config.playingStyle,
                onSelect = { onConfigChange(config.copy(playingStyle = it)) },
                small = true,
            )
        }

        Divider(color = GlassStroke, thickness = 1.dp)

        // ── Feature toggles ───────────────────────────────────────
        SectionHeader("Features")
        ToggleRow("Eval Bar",     config.evalBar)    { onConfigChange(config.copy(evalBar = it)) }
        ToggleRow("WDL Bar",      config.wdl)        { onConfigChange(config.copy(wdl = it)) }
        ToggleRow("Classify Moves",config.classify)  { onConfigChange(config.copy(classify = it)) }
        ToggleRow("Fork Alerts",  config.forkMode)   { onConfigChange(config.copy(forkMode = it)) }
        ToggleRow("Brilliant ✦",  config.brilliantMode) { onConfigChange(config.copy(brilliantMode = it)) }
        ToggleRow("Mate Alert ☠", config.mateAlertEnabled) { onConfigChange(config.copy(mateAlertEnabled = it)) }
        ToggleRow("Explain Moves",config.explainEnabled) { onConfigChange(config.copy(explainEnabled = it)) }
        ToggleRow("Human Mode",   config.humanMode)  { onConfigChange(config.copy(humanMode = it)) }
        ToggleRow("Maia AI",      config.maiaEnabled) { onConfigChange(config.copy(maiaEnabled = it)) }

        // Maia rating (shows only when Maia enabled)
        if (config.maiaEnabled) {
            LabeledSlider(
                label = "Maia Rating  ${config.maiaRating}",
                value = config.maiaRating.toFloat(),
                range = 1100f..1900f,
                onValueChange = { onConfigChange(config.copy(maiaRating = it.toInt())) }
            )
        }

        Divider(color = GlassStroke, thickness = 1.dp)

        // ── Board calibration ─────────────────────────────────────
        SectionHeader("Board Calibration")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Side to move", color = TextSecondary, fontSize = 13.sp)
            SegmentedControl(
                options = listOf("Auto" to "auto", "White" to "w", "Black" to "b"),
                selected = config.sideToMove,
                onSelect = { onConfigChange(config.copy(sideToMove = it)) },
                small = true,
            )
        }
        Button(
            onClick = onScanBoard,
            colors = ButtonDefaults.buttonColors(containerColor = BrandGlowA),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("⟳  Scan Board", fontWeight = FontWeight.SemiBold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Board skin", color = TextSecondary, fontSize = 13.sp)
            SegmentedControl(
                options = listOf("Auto" to "auto", "CC" to "chessdotcom", "Li" to "lichess"),
                selected = config.boardSkin,
                onSelect = { onConfigChange(config.copy(boardSkin = it)) },
                small = true,
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

// ── Reusable components ───────────────────────────────────────────

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .background(
                brush = Brush.verticalGradient(listOf(BrandBG2.copy(alpha = 0.95f), BrandBG1.copy(alpha = 0.90f))),
                shape = RoundedCornerShape(28.dp)
            )
            .border(1.dp, GlassStroke, RoundedCornerShape(28.dp))
            .shadow(elevation = 24.dp, shape = RoundedCornerShape(28.dp), clip = false)
    ) {
        content()
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, color = BrandGlowB, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.scale(0.78f),
            colors = SwitchDefaults.colors(
                checkedTrackColor = BrandGlowA,
                uncheckedTrackColor = BrandBG2,
            )
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        Slider(
            value = value, onValueChange = onValueChange, valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = BrandGlowA, activeTrackColor = BrandGlowA,
                inactiveTrackColor = BrandBG2,
            ),
        )
    }
}

@Composable
fun SegmentedControl(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    small: Boolean = false,
) {
    Row(
        modifier = Modifier
            .background(BrandBG2, RoundedCornerShape(10.dp))
            .border(1.dp, GlassStroke, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (label, value) ->
            val active = value == selected
            Text(
                label,
                modifier = Modifier
                    .background(
                        if (active) BrandGlowA else Color.Transparent,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = if (small) 8.dp else 12.dp, vertical = if (small) 4.dp else 6.dp),
                color = if (active) Color.White else TextSecondary,
                fontSize = if (small) 11.sp else 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun ArrowStylePicker(config: AppConfig, onConfigChange: (AppConfig) -> Unit) {
    val styles = listOf(
        "arrow"          to "Arrow",
        "thin"           to "Thin",
        "thick"          to "Thick",
        "squares"        to "Squares",
        "cube"           to "Cube",
        "gradient_trail" to "Trail",
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(styles) { (key, label) ->
            val active = config.arrowStyle == key
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(44.dp)
                    .background(
                        if (active) BrandGlowA.copy(alpha = 0.25f) else BrandBG2,
                        RoundedCornerShape(10.dp)
                    )
                    .border(
                        1.dp,
                        if (active) BrandGlowA else GlassStroke,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onConfigChange(config.copy(arrowStyle = key)) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(arrowStyleIcon(key), fontSize = 14.sp)
                    Text(label, fontSize = 9.sp, color = if (active) BrandGlowA else TextSecondary)
                }
            }
        }
    }
}

private fun arrowStyleIcon(style: String) = when (style) {
    "arrow"          -> "→"
    "thin"           -> "⟶"
    "thick"          -> "⟹"
    "squares"        -> "□"
    "cube"           -> "⬛"
    "gradient_trail" -> "✦"
    else             -> "→"
}
