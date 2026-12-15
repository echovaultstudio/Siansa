# Library code (Compose, Media3, Coil, OkHttp, ...) is renamed to short names, which Google Play's code
# optimisation check asks for (issue #1750). Siansa's own classes and methods keep their names, so stack traces in
# Siansa logs stay readable; their code is still shrunk and optimised. Library lines in a trace are turned back with
# the release build's mapping.txt (kept with the build in CI, and inside the app bundle for Google Play).
-keepnames class app.siansa.** { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,InnerClasses,Signature

# Settings, mixes and songs are stored as JSON with kotlinx.serialization.
-keep,includedescriptorclasses class app.siansa.**$$serializer { *; }
-keepclassmembers class app.siansa.** { *** Companion; }
-keepclasseswithmembers class app.siansa.** { kotlinx.serialization.KSerializer serializer(...); }

# The FFmpeg audio renderer is created by name and calls into native code.
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Google Cast reads its options class by name from the manifest.
-keep class app.siansa.playback.CastSetup { <init>(); }

# Background mix generation is started by class name.
-keep class app.siansa.mix.MixWorker { <init>(...); }

-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**
