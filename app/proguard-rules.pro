# The app has no reflection of its own. These keeps cover the pieces Android instantiates by name.
-keep class com.abobakerahmed.rafiq.core.RafiqWidget { *; }
-keep class com.abobakerahmed.rafiq.core.RafiqWidgetSmall { *; }
-keep class com.abobakerahmed.rafiq.core.RafiqWidgetLarge { *; }
-keep class com.abobakerahmed.rafiq.core.PrayerAlarmReceiver { *; }
-keep class com.abobakerahmed.rafiq.core.BootReceiver { *; }
-keep class com.abobakerahmed.rafiq.core.ReminderReceiver { *; }
-keep class com.abobakerahmed.rafiq.core.SalawatReceiver { *; }
-keep class com.abobakerahmed.rafiq.audio.AdhanService { *; }
-keep class com.abobakerahmed.rafiq.ui.MainActivity { *; }
-keep class com.abobakerahmed.rafiq.ui.adhan.AdhanActivity { *; }
-keep class com.abobakerahmed.rafiq.ui.alarm.AlarmActivity { *; }
-keep class com.abobakerahmed.rafiq.ui.location.LocationActivity { *; }
-keep class com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity { *; }
-keep class com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity { *; }
# Views built in XML and widgets inflated by the system.
-keep public class * extends android.appwidget.AppWidgetProvider
-keep public class * extends android.view.View { public <init>(...); }
-dontwarn org.jetbrains.annotations.**

# The release optimization pass cannot finish on this builder inside the per-command limit.
# Shrinking and obfuscation stay on.
-dontoptimize
