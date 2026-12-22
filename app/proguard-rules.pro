-dontwarn org.ietf.jgss.**
-dontwarn javax.el.**

-keep class alphaTab.alphaSkia.** { *; }

# MediaPipe Tasks Vision and Firebase datatransport use protobuf with
# reflection/JNI by exact field name. R8 renaming proto classes/fields breaks
# native GetFieldID lookups (e.g. PacketCreator.nativeCreateProto) and proto
# class initialisers (e.g. datatransport's ClientInfoEncoder.<clinit> as nx).
# Keep classes and fields by original name in all proto-using packages.
-keep class com.google.protobuf.** { *; }
-keep class com.google.mediapipe.** { *; }
-keep class com.google.android.datatransport.** { *; }
-keep class com.google.android.datatransport.cct.internal.* { *; }
-keepclassmembers class com.google.protobuf.** { <fields>; }
-keepclassmembers class com.google.mediapipe.** { <fields>; }
-keepclassmembers class com.google.android.datatransport.** { <fields>; }
-keepclassmembers class com.google.android.datatransport.cct.internal.* { <fields>; }

# Flogger — MediaPipe Graph.<clinit> stack-walks to find FluentLogger by name;
# R8 renaming it to uu1 broke "no caller found on the stack for: uu1" and
# threw ExceptionInInitializerError, killing gesture startup.
-keep class com.google.common.flogger.** { *; }

# Optional MediaPipe dependencies referenced but not shipped in this build;
# suppressing the warning keeps R8 from failing on classes that are never
# loaded at runtime.
-dontwarn com.google.ai.edge.litertlm.**
-dontwarn com.google.mediapipe.proto.CalculatorProfileProto$CalculatorProfile
-dontwarn com.google.mediapipe.proto.GraphTemplateProto$CalculatorGraphTemplate

-keep class net.engio.mbassy.** { *; }
-keepclassmembers class * {
    @net.engio.mbassy.listener.Handler <methods>;
}

-keep class * extends androidx.room.RoomDatabase { void <init>(); }

-assumenosideeffects class android.util.Log {
    public static int d(...) return 0;
    public static int v(...) return 0;
}

-assumenosideeffects class app.excoda.ui.gestures.GestureLog {
    public *** d(...);
}

-assumenosideeffects class app.excoda.ui.voice.VoiceLog {
    public *** d(...);
}
