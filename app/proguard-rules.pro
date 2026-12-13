# Theme and transition preferences use enum names. Keep the wire names stable.
-keepclassmembers enum com.camstage.core.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static final ** *;
}
# Generated serializers and companions are looked up by kotlinx.serialization.
# Media3 and CameraX supply their own consumer rules.
-keepattributes InnerClasses,EnclosingMethod,Signature,RuntimeVisibleAnnotations,AnnotationDefault
-keep,allowoptimization class com.camstage.core.model.**$$serializer { *; }
-keepclassmembers class com.camstage.core.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
