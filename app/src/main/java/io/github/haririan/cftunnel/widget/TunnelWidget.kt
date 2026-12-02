package io.github.haririan.cftunnel.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import io.github.haririan.cftunnel.R
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.Storage
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.service.TunnelService
import io.github.haririan.cftunnel.ui.MainActivity

/** Home-screen widget: live tunnel status with a one-tap connect / disconnect button. */
class TunnelWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Storage.init(ctx); Profiles.load()
        ids.forEach { mgr.updateAppWidget(it, views(ctx)) }
    }

    companion object {
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = runCatching { mgr.getAppWidgetIds(ComponentName(ctx, TunnelWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            val v = views(ctx)
            ids.forEach { mgr.updateAppWidget(it, v) }
        }

        fun views(ctx: Context): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_tunnel)
            val profiles = Profiles.all.value
            val states = TunnelRegistry.states.value
            val wanted = Settings.activeIds.filter { id -> profiles.any { it.id == id } }
            val running = profiles.filter { states[it.id]?.phase?.let { p -> p != Phase.STOPPED } == true || it.id in wanted }
            val up = running.count { states[it.id]?.phase == Phase.CONNECTED }
            val conns = running.sumOf { states[it.id]?.connections ?: 0 }
            val anyError = running.any { states[it.id]?.phase == Phase.ERROR }

            val (status, dot, btn) = when {
                profiles.isEmpty() -> Triple("No tunnels yet. Tap to add", R.drawable.widget_dot_off, R.drawable.widget_btn_off)
                running.isEmpty() -> Triple("Disconnected", R.drawable.widget_dot_off, R.drawable.widget_btn_off)
                anyError && up == 0 -> Triple("Error. Tap to open", R.drawable.widget_dot_err, R.drawable.widget_btn_err)
                up == running.size -> Triple(if (up == 1) "Connected" else "$up tunnels connected", R.drawable.widget_dot_on, R.drawable.widget_btn_on)
                up > 0 -> Triple("$up of ${running.size} connected", R.drawable.widget_dot_warn, R.drawable.widget_btn_warn)
                else -> Triple("Connecting…", R.drawable.widget_dot_warn, R.drawable.widget_btn_warn)
            }
            val detail = when {
                running.isEmpty() && profiles.isNotEmpty() -> "${profiles.size} profile${if (profiles.size > 1) "s" else ""} ready"
                running.isNotEmpty() -> buildString {
                    append(running.joinToString(", ") { it.name })
                    if (conns > 0) append(" · $conns conns")
                    val locs = running.flatMap { states[it.id]?.locations.orEmpty() }.distinct()
                    if (locs.isNotEmpty()) append(" · ").append(locs.take(3).joinToString(" "))
                }
                else -> ""
            }
            val title = if (running.size == 1) running[0].name else ctx.getString(R.string.app_short)
            rv.setTextViewText(R.id.widget_title, title)
            rv.setTextViewText(R.id.widget_status, status)
            rv.setTextViewText(R.id.widget_detail, detail)
            rv.setImageViewResource(R.id.widget_dot, dot)
            rv.setInt(R.id.widget_toggle, "setBackgroundResource", btn)

            val flags = TunnelService.piFlags()
            val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java), flags)
            rv.setOnClickPendingIntent(R.id.widget_root, open)
            if (profiles.isEmpty()) {
                rv.setOnClickPendingIntent(R.id.widget_toggle, open)
            } else {
                val i = TunnelService.intent(ctx, TunnelService.ACTION_TOGGLE_ALL)
                val pi = if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(ctx, 11, i, flags)
                         else PendingIntent.getService(ctx, 11, i, flags)
                rv.setOnClickPendingIntent(R.id.widget_toggle, pi)
            }
            return rv
        }
    }
}
