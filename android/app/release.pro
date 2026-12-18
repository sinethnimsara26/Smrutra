# Stable storage, JNI and Compose state keys. Optimize code, preserve class and enum names.
-dontobfuscate
-keepclasseswithmembernames class * { native <methods>; }
-keep enum com.smrutra.app.** { *; }
