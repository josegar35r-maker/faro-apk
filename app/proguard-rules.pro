# Keep EdDSA crypto library
-keep class net.i2p.crypto.eddsa.** { *; }

# Suppress missing class warnings (javax.annotation from Tink; sun.security from eddsa)
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy
-dontwarn sun.security.x509.X509Key

# Keep Room entities and DAOs
-keep class com.faroapp.db.** { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
    @androidx.room.* <fields>;
}

# Keep Faro protocol classes (binary serialization depends on field order)
-keep class com.faroapp.protocol.FaroPacket { *; }
-keepclassmembers enum com.faroapp.protocol.PacketType { *; }

# Keep service and receiver classes
-keep class com.faroapp.service.** { *; }
-keep class com.faroapp.battery.** { *; }

# Standard Android rules
-dontwarn kotlin.**
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
