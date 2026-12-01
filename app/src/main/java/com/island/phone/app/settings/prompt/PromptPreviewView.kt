package com.island.phone.app.settings.prompt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.ai.prompt.PromptAssembler
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.ai.prompt.PromptStats
import com.island.phone.ai.prompt.PromptTask
import com.island.phone.ai.prompt.StickerSet
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsRow
import com.island.phone.app.settings.SettingsSwitchRow
import com.island.phone.app.settings.SettingsValueRow
import com.island.phone.core.theme.IslandTheme

// 预览视图：选 App，看体检提示，看真实拼出来的整条提示词（按段落分色）
// 选 App 的弹窗由外面的页面负责显示
@Composable
fun PromptPreviewView(
    preset: PromptPreset,
    limits: Map<String, WordLimit>,
    task: PromptTask,
    sample: Boolean,
    onOpenTask: () -> Unit,
    onSample: (Boolean) -> Unit,
) {
    val colors = IslandTheme.colors
    val blocks = if (sample) PromptAssembler.sampleBlocks() else emptyMap()
    val stickers = if (sample) PromptAssembler.sampleStickers() else StickerSet.NONE
    val assembled = PromptAssembler.assemble(preset, blocks, task, limits, stickers = stickers)
    val hints = PromptStats.check(preset, task, limits)

    Spacer(Modifier.height(4.dp))
    SettingsGroup {
        SettingsRow(title = "App", value = task.label) { onOpenTask() }
        SettingsSwitchRow(title = "填入示例内容", checked = sample, onChange = onSample)
        SettingsValueRow(title = "总字数", value = "${assembled.text.length}字", divider = false)
    }
    SettingsGap()
    SettingsGroup {
        if (hints.isEmpty()) {
            HintRow(text = "体检通过", color = colors.green)
        } else {
            hints.forEach { HintRow(text = it, color = colors.orange) }
        }
    }
    SettingsGap()
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (assembled.parts.isEmpty()) {
                BasicText(text = "空", style = TextStyle(color = colors.secondaryLabel, fontSize = 15.sp))
            }
            assembled.parts.forEach { part ->
                val color = when (part.segment) {
                    "A" -> colors.accent
                    "B" -> colors.green
                    else -> colors.orange
                }
                val name = preset.module(part.moduleId)?.name ?: part.title
                BasicText(
                    text = name,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(color.copy(alpha = 0.12f))
                        .padding(12.dp),
                ) {
                    BasicText(
                        text = part.rendered,
                        style = TextStyle(color = colors.label, fontSize = 14.sp, lineHeight = 20.sp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HintRow(text: String, color: Color) {
    val colors = IslandTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        BasicText(text = text, style = TextStyle(color = colors.label, fontSize = 15.sp, lineHeight = 20.sp))
    }
}
