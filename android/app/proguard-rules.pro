# OkHttp / Conscrypt optional providers.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**

# Keep our data classes and tool registry (driven by reflection-free JSON, but
# keep them for safe deserialisation margins).
-keep class ai.enternalrev.ultron.** { *; }

# Vosk offline wake engine + JNA bindings (used via reflection/native).
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn com.sun.jna.**
-dontwarn org.vosk.**
