# OkHttp / Conscrypt optional providers.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**

# Keep our data classes and tool registry (driven by reflection-free JSON, but
# keep them for safe deserialisation margins).
-keep class ai.enternalrev.ultron.** { *; }
