# ProGuard / R8 rules for Suyog AI Studio release builds (isMinifyEnabled = true)

# Preserve readable crash stack traces in production diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses

# Keep data models & update manifests used with Firestore/JSON reflection
-keep class com.example.data.model.** { *; }
-keep class com.example.data.repository.** { *; }
-keep class com.example.update.** { *; }

# Keep Google Play Billing & Credential Manager classes
-keep class com.android.billingclient.api.** { *; }
-dontwarn com.android.billingclient.api.**
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Keep Firebase SDK annotations & model converters
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-dontwarn com.google.firebase.**
-dontwarn org.robolectric.**
