# JNI bridges (must retain exact class/method signatures for C++ lookup)
-keep class com.personal.gamelauncher.importer.LibArchiveBridge { *; }
-keep class com.personal.gamelauncher.importer.LibArchiveCallback { *; }

# Android entrypoints referenced from AndroidManifest.xml
-keep class com.personal.gamelauncher.GameLauncherApp
-keep class com.personal.gamelauncher.MainActivity
-keep class com.personal.gamelauncher.importer.ImportForegroundService
-keep class com.personal.gamelauncher.bridge.GameBridgeProvider
-keep class com.personal.gamelauncher.updater.InstallResultReceiver

# Room database & entities
-keep class com.personal.gamelauncher.data.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Strip debug/verbose/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Keep copyright notice retained in release bytecode
-keep class com.personal.gamelauncher.CopyrightNotice { *; }

# Strengthen R8 obfuscation on non-kept application classes
-repackageclasses 'o'
-allowaccessmodification

# Keep line numbers stripped/minimal for hardening while preserving local mapping.txt
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable
