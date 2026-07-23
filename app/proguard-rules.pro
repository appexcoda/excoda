# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Gson
-keepattributes Signature
-keepattributes *Annotation*

# Keep all Registra API models
-keep class app.excoda.features.registra.*Response { <fields>; }
-keep class app.excoda.features.registra.*Result { <fields>; }
-keep class app.excoda.features.registra.*Info { <fields>; }

# Generic Gson rules
-keep class * implements com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# --- Bouncy Castle Rules ---
# BC uses a lot of reflection and dynamic loading. 
# Keeping the whole package is often the only way to ensure it works reliably.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# --- jcifs-ng Rules ---
-keep class jcifs.** { *; }
-dontwarn jcifs.**

# Official MediaPipe rules
-keep public interface com.google.mediapipe.framework.* {
  public *;
}

-keep public class com.google.mediapipe.framework.Packet {
  public static *** create(***);
  public long getNativeHandle();
  public void release();
}

-keep public class com.google.mediapipe.framework.PacketCreator {
  *** releaseWithSyncToken(...);
}

-keep public class com.google.mediapipe.framework.MediaPipeException {
  <init>(int, byte[]);
}

-keep class com.google.mediapipe.framework.ProtoUtil$SerializedMessage { *; }
-keep class com.google.mediapipe.framework.Graph { *; }

# Flogger
-keep class com.google.common.flogger.** { *; }
-keepattributes SourceFile,LineNumberTable

# Protobuf
-keep class com.google.protobuf.** { *; }
-keep class com.google.mediapipe.proto.** { *; }
-keep class com.google.mediapipe.tasks.core.proto.** { *; }
-keepclassmembers class * extends com.google.protobuf.** {
    <fields>;
}

-assumenosideeffects class android.util.Log {
    public static int d(...);
}

# --- alphaTab & alphaSkia Rules ---
# These classes are accessed via JNI and reflection
-keep class alphaTab.alphaSkia.** { *; }
-dontwarn alphaTab.alphaSkia.**
-keep class alphaTab.** { *; }
-dontwarn alphaTab.**

# Suppress various warnings related to missing dependencies not needed at runtime
-dontwarn javax.security.auth.callback.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn javax.security.auth.login.**
-dontwarn javax.servlet.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn com.google.protobuf.**
-dontwarn com.google.mediapipe.**
-dontwarn com.google.common.flogger.**
