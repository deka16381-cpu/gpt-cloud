# Native methods are registered through JNI_OnLoad; keep their Kotlin declarations.
-keepclasseswithmembernames class com.example.testrunner.nativebridge.NativeBridge {
    native <methods>;
}
