# Add project specific ProGuard rules here.
# Keep line numbers for crash stack traces while obfuscating source names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# tesseract4android: native methods are bound by JNI name and the native side calls back
# into these classes, so they must survive shrinking/obfuscation untouched.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
-keep class cz.adaptech.tesseract4android.** { *; }

# Cloud Firestore DTOs deserialized via reflection (toObject / toObjects).
-keep class com.example.domain.model.UserProfileDto { *; }
-keep class com.example.domain.model.InvitationDto { *; }
-keep class com.example.domain.model.RegistrationRequestDto { *; }
-keep class com.example.domain.model.AuditLogDto { *; }
-keep class com.example.domain.model.UserRole { *; }
-keep class com.example.domain.model.AccountStatus { *; }
-keep class com.example.domain.model.InvitationStatus { *; }
-keep class com.example.domain.model.RequestStatus { *; }

# Room entities (preserve constructors/fields if inspected by migrations or reflection).
-keep class com.example.core.database.** { *; }

# Credential Manager & Google Identity Services.
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Firebase App Check reCAPTCHA provider.
-dontwarn com.google.android.recaptcha.**
