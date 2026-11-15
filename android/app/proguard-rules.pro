# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Keep data models. Documents are mapped by hand (data/remote/FirestoreMappers.kt),
# but keeping them costs little and protects any future toObject() use.
-keep class com.collective.app.data.model.** { *; }
-keep class com.collective.app.data.remote.dto.** { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Firebase
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Credential Manager loads its Play Services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
