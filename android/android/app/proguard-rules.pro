-keep class io.onegitvault.app.rust.** { *; }
-keepclassmembers class io.onegitvault.app.rust.RustCore {
    native <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class io.onegitvault.app.data.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-keep class coil.decode.** { *; }
-dontwarn com.caverock.androidsvg.**
-dontwarn kotlinx.serialization.**
