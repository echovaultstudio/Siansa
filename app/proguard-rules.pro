# Library code (Compose, Media3, Coil, OkHttp, ...) is renamed to short names, which Google Play's code
# optimisation check asks for (issue #1750). Siansa's own classes and methods keep their names, so crash reports and
# Siansa logs still say where in Siansa something happened, and group by it. Their code is shrunk and optimised like
# the rest (-keepnames would switch the optimising off): small methods are folded into the ones calling them, so a
# stack trace can skip a step or give another line number. The build's mapping.txt turns a trace back into the full
# one, library names too. It is kept with each build in CI (ci.yml, dev-app.yml, tv-dev.yml) and inside the app
# bundle for Google Play.
-keep,allowshrinking,allowoptimization class app.siansa.** { *; }
# What a callback does (a method Kotlin names x$lambda$0) stays a method of its own: folded into the callback's own
# class, which has a short name that changes with every build, a crash in it would no longer say it was in Siansa.
-keepclassmembers,allowshrinking class app.siansa.** { *** *$lambda$*(...); }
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
