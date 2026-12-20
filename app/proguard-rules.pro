# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# jcifs-ng uses reflection for providers.
-keep class jcifs.** { *; }
-dontwarn jcifs.**

# jcifs-ng logs through slf4j; Android builds have no slf4j binding.
-dontwarn org.slf4j.impl.StaticLoggerBinder
