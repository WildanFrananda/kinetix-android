-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,JavascriptInterface
-renamesourcefileattribute SourceFile

-keepclassmembers class com.kinetix.shop.ui.components.TurnstileJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

-keep class com.kinetix.shop.core.serialization.BigDecimalSerializer { *; }

-keep,includedescriptorclasses class com.kinetix.shop.routes.**$$serializer { *; }
-keepclassmembers class com.kinetix.shop.routes.** {
    *** Companion;
}
-keepclasseswithmembers class com.kinetix.shop.routes.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.kinetix.shop.dto.**$$serializer { *; }
-keepclassmembers class com.kinetix.shop.dto.** {
    *** Companion;
}
-keepclasseswithmembers class com.kinetix.shop.dto.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.kinetix.shop.core.network.**$$serializer { *; }
-keepclassmembers class com.kinetix.shop.core.network.** {
    *** Companion;
}
-keepclasseswithmembers class com.kinetix.shop.core.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.kinetix.shop.models.ids.**$$serializer { *; }
-keepclassmembers class com.kinetix.shop.models.ids.** {
    *** Companion;
}
-keepclasseswithmembers class com.kinetix.shop.models.ids.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep interface com.kinetix.shop.services.remote.** { *; }

-keep class com.kinetix.shop.services.outbox.OutboxFlushWorker { *; }
-keep class com.kinetix.shop.services.notification.DeviceVerificationWorker { *; }
-keep class com.kinetix.shop.services.notification.KinetixFirebaseMessagingService { *; }
-keep class com.kinetix.shop.KinetixApplication { *; }

-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
