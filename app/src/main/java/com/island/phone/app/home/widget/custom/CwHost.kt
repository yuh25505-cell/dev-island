package com.island.phone.app.home.widget.custom

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.island.phone.app.appearance.LocalAppearance
import kotlinx.coroutines.delay

private fun cwHex(c: Color): String = "#" + String.format("%06X", c.toArgb() and 0xFFFFFF)

private fun cwCanvasSize(node: DomNode, key: String, def: Int): Int =
    (node.attrs[key]?.trim()?.toDoubleOrNull()?.toInt() ?: def).coerceIn(1, 4000)

// 管所有画布：脚本调用 getContext 时在这里建画布，改 width/height 时在这里改尺寸
private class CwCanvasHub(val scale: Float) {
    val states = HashMap<DomNode, CwCanvasState>()
    var ui: CwUi? = null

    fun make(rt: CwRuntime, node: DomNode): JsObject? {
        val old = states[node]
        if (old != null) return old.ctx
        val st = CwCanvasState(cwCanvasSize(node, "width", 300), cwCanvasSize(node, "height", 150), scale)
        val ctx = CwCtx2D(st, rt.wrap(node))
        st.ctx = ctx
        states[node] = st
        ui?.canvases?.put(node, st)
        rt.invalidate()
        return ctx
    }

    fun resize(node: DomNode) {
        val st = states[node] ?: return
        st.resize(cwCanvasSize(node, "width", 300), cwCanvasSize(node, "height", 150))
    }
}

// 自定义组件的入口：给它网页结构、样式、脚本、图片、用户填的字段和存档，它就把组件显示出来并让脚本跑起来
@Composable
internal fun CustomWidgetView(
    html: String,
    css: String,
    images: Map<String, String>,
    fields: Map<String, String>,
    stateJson: String,
    dark: Boolean,
    textColor: Color,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    reloadKey: Int = 0,
    onSave: (String) -> Unit = {},
    onToast: (String) -> Unit = {},
    onErrors: (List<String>) -> Unit = {},
) {
    val density = LocalDensity.current.density
    CwDevice.attach(LocalContext.current)
    // 全局字体或表情字体一换，组件马上整个重新排版重新画，不用滑动桌面
    val appearance = LocalAppearance.current
    val fontKey = "${appearance.fontPath}|${appearance.emojiFontPath}"
    val curSave by rememberUpdatedState(onSave)
    val curToast by rememberUpdatedState(onToast)
    val curErrors by rememberUpdatedState(onErrors)
    val saved = remember(reloadKey) { arrayOf(stateJson) }
    var reloadTick by remember { mutableStateOf(0) }

    // 脚本调用 device.requestLocation() 时，由这里弹出“允许定位”
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) CwWeather.refreshNow()
    }
    DisposableEffect(permLauncher) {
        val hook: () -> Unit = { permLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
        CwDevice.askHooks.add(hook)
        onDispose { CwDevice.askHooks.remove(hook) }
    }

    BoxWithConstraints(modifier.clipToBounds()) {
        val wDp = if (constraints.hasBoundedWidth) maxWidth.value else 200f
        val hDp = if (constraints.hasBoundedHeight) maxHeight.value else 200f

        val ui: CwUi? = remember(html, css, images, fields, reloadKey, reloadTick, wDp, hDp, density, fontKey) {
            try {
                val hub = CwCanvasHub(density)
                val cfg = CwConfig(html, css, images, fields, saved[0], wDp, hDp, dark, cwHex(textColor))
                val rt = CwRuntime(
                    cfg,
                    { json ->
                        saved[0] = json
                        curSave(json)
                    },
                    { msg -> curToast(msg) },
                    { reloadTick = reloadTick + 1 },
                    { r, node -> hub.make(r, node) },
                    { _, node -> hub.resize(node) },
                )
                val u = CwUi(rt, textColor, wDp, hDp)
                u.interactive = interactive
                u.canvases.putAll(hub.states)
                hub.ui = u
                u
            } catch (t: Throwable) {
                null
            }
        }

        LaunchedEffect(ui) {
            val u = ui ?: return@LaunchedEffect
            var seen = -1
            while (true) {
                if (u.rt.errors.size != seen) {
                    seen = u.rt.errors.size
                    curErrors(u.rt.errors.toList())
                }
                if (u.rt.needsTick() || u.animNodes.isNotEmpty()) {
                    u.rt.tick()
                    u.frame.value = System.nanoTime()
                    delay(if (u.rt.hasFrames() || u.animNodes.isNotEmpty()) 16L else 50L)
                } else {
                    u.wake.receive()
                }
            }
        }

        LaunchedEffect(ui, dark) {
            ui?.rt?.setDark(dark)
        }

        LaunchedEffect(ui, interactive) {
            val u = ui ?: return@LaunchedEffect
            if (u.interactive != interactive) {
                u.interactive = interactive
                u.version.value = u.version.value + 1
            }
        }

        DisposableEffect(ui) {
            onDispose { ui?.rt?.flush() }
        }

        if (ui != null) CwRoot(ui, Modifier.fillMaxSize())
    }
}
