package com.island.phone.app.settings.api

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.core.theme.IslandTheme
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.ApiKindConfig
import com.island.phone.data.settings.ApiStore
import com.island.phone.data.settings.builtinModels
import com.island.phone.net.ModelLister
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ApiModelPickScreen(kindKey: String, onBack: () -> Unit) {
    val colors = IslandTheme.colors
    val kind = ApiKind.fromKey(kindKey) ?: ApiKind.CHAT
    val context = LocalContext.current.applicationContext
    val store = remember { ApiStore(context) }
    val scope = rememberCoroutineScope()
    val configs by rememberApiKindConfigs(store)
    val cfg = configs[kind] ?: ApiKindConfig(stream = kind.chatLike)

    var reload by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(reload) {
        loading = true
        error = null
        val builtin = kind.builtinModels()
        if (builtin.isNotEmpty()) {
            models = builtin
        } else {
            val c = store.kindConfigs.first()[kind]
            when {
                c == null || c.baseUrl.isBlank() -> error = "接口地址还没填"
                c.apiKey.isBlank() -> error = "密钥还没填"
                else -> {
                    val result = ModelLister.fetch(c.format, c.baseUrl.trim(), c.apiKey.trim())
                    val e = result.error
                    if (e != null) error = describeApiError(e) else models = result.models
                }
            }
        }
        loading = false
    }

    val shown = remember(models, query) {
        val q = query.trim()
        models.filter { q.isEmpty() || it.contains(q, ignoreCase = true) }.take(300)
    }

    SettingsPage(title = "选择模型", largeTitle = false, backText = kind.label, onBack = onBack) {
        Spacer(Modifier.height(20.dp))
        SettingsGroup {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索",
                        style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.label, fontSize = 17.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SettingsGap()
        val message = error
        when {
            loading -> CenterText("加载中…")
            message != null -> {
                CenterText(message)
                SettingsGap()
                SettingsGroup {
                    SettingsActionRow(title = "重试") { reload += 1 }
                }
            }
            shown.isEmpty() -> CenterText("没有找到")
            else -> SettingsGroup {
                shown.forEachIndexed { index, id ->
                    ModelRow(
                        title = id,
                        selected = id == cfg.model,
                        divider = index < shown.lastIndex,
                    ) {
                        scope.launch {
                            store.saveKindConfig(kind, cfg.copy(model = id))
                            onBack()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterText(text: String) {
    val colors = IslandTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp)
            .heightIn(min = 80.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = colors.secondaryLabel, fontSize = 17.sp),
        )
    }
}

@Composable
private fun ModelRow(title: String, selected: Boolean, divider: Boolean, onClick: () -> Unit) {
    val colors = IslandTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = colors.label, fontSize = 17.sp),
            )
            if (selected) {
                Canvas(Modifier.padding(start = 12.dp).size(16.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.08f, size.height * 0.55f)
                        lineTo(size.width * 0.4f, size.height * 0.85f)
                        lineTo(size.width * 0.92f, size.height * 0.15f)
                    }
                    drawPath(
                        path = path,
                        color = colors.accent,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
        if (divider) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
    }
}
