# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}

# Keep AWS Amplify plugins & reflective configuration classes
-keep class com.amplifyframework.** { *; }
-dontwarn com.amplifyframework.**
-dontwarn aws.sdk.kotlin.**
-dontwarn aws.smithy.kotlin.**
