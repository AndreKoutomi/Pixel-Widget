# Keep kotlinx.serialization models & serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pixelclock.studio.model.**$$serializer { *; }
-keepclassmembers class com.pixelclock.studio.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.pixelclock.studio.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep AppWidgetProvider & BroadcastReceiver
-keep class com.pixelclock.studio.widget.PixelClockWidgetReceiver { *; }
-keep class com.pixelclock.studio.widget.WidgetConfigActivity { *; }
