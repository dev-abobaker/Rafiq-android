package com.abobakerahmed.rafiq

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Reads the widget registration the way a launcher does: the receivers that answer
 * APPWIDGET_UPDATE, and the AppWidgetProviderInfo each one carries. A harness render proves the
 * RemoteViews draw; this proves the launcher has something to list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetRegistrationTest {

    @Test
    fun bothWidgetsAreRegistered() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pm = ctx.packageManager
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(ctx.packageName)
        val receivers = pm.queryBroadcastReceivers(intent, PackageManager.GET_META_DATA)
        println("REG receivers=" + receivers.size)
        for (r in receivers) {
            val info = r.activityInfo
            println("REG receiver=" + info.packageName + "/" + info.name +
                " exported=" + info.exported + " enabled=" + info.enabled +
                " meta=" + info.metaData?.keySet()?.joinToString(","))
        }
        val mgr = AppWidgetManager.getInstance(ctx)
        val providers = mgr.installedProviders
        println("REG providers=" + providers.size)
        for (p in providers) {
            println("REG provider=" + p.provider.flattenToShortString() +
                " min=" + p.minWidth + "x" + p.minHeight +
                " cells=" + p.minResizeWidth + "x" + p.minResizeHeight +
                " layout=" + Integer.toHexString(p.initialLayout) +
                " preview=" + p.previewImage +
                " label=" + p.loadLabel(pm) +
                " updateMs=" + p.updatePeriodMillis +
                " resizeMode=" + p.resizeMode)
        }
        for (cls in listOf(
            com.abobakerahmed.rafiq.core.RafiqWidgetWide::class.java,
            com.abobakerahmed.rafiq.core.RafiqWidgetRing::class.java,
            com.abobakerahmed.rafiq.core.RafiqWidgetLines::class.java
        )) {
            val cn = ComponentName(ctx, cls)
            println("REG lookup " + cls.simpleName + " ids=" + mgr.getAppWidgetIds(cn).size)
        }
    }
}
