package com.meliora.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

data class IconPreset(val alias: String, val c: Color)

val ICON_PRESETS = listOf(
    IconPreset("IconLime", Color(0xFFC8F31D)),
    IconPreset("IconCyan", Color(0xFF1FD8D8)),
    IconPreset("IconBlue", Color(0xFF3D8BFF)),
    IconPreset("IconPurple", Color(0xFF9A6BFF)),
    IconPreset("IconPink", Color(0xFFF2509F)),
    IconPreset("IconOrange", Color(0xFFFF8A1F)),
    IconPreset("IconRed", Color(0xFFF0484B)),
    IconPreset("IconGreen", Color(0xFF3FD86B))
)

fun nearestPreset(c: Color): IconPreset = ICON_PRESETS.minByOrNull { p ->
    val dr = p.c.red - c.red
    val dg = p.c.green - c.green
    val db = p.c.blue - c.blue
    dr * dr + dg * dg + db * db
}!!

/** Switches the launcher icon to the preset closest to [c]. The new one is enabled first so an icon always exists. */
fun applyLauncherIcon(ctx: Context, c: Color) {
    val target = nearestPreset(c)
    val pm = ctx.packageManager
    fun comp(p: IconPreset) = ComponentName(ctx.packageName, "com.meliora.app." + p.alias)
    pm.setComponentEnabledSetting(comp(target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    ICON_PRESETS.filter { it !== target }.forEach {
        pm.setComponentEnabledSetting(comp(it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

/** Adds a home-screen shortcut whose icon is drawn in exactly the chosen colour. */
fun pinExactIcon(ctx: Context, c: Color): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
    val size = 432
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val light = androidx.compose.ui.graphics.lerp(c, Color.White, 0.18f)
    val dark = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.14f)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.shader = android.graphics.LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), light.toArgb(), dark.toArgb(), android.graphics.Shader.TileMode.CLAMP)
    cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
    val fg = android.graphics.BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_fg)
    if (fg != null) cv.drawBitmap(fg, 0f, 0f, null)
    val intent = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
    val info = ShortcutInfoCompat.Builder(ctx, "meliora_" + c.toArgb())
        .setShortLabel("Meliora")
        .setIcon(IconCompat.createWithAdaptiveBitmap(bmp))
        .setIntent(intent)
        .build()
    return ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
}
