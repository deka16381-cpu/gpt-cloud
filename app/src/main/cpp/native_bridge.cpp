#include <jni.h>
#include <android/log.h>
#include <sys/types.h>

#include <cstdint>
#include <limits>
#include <string>
#include <vector>

namespace diagnostic {
bool readRemoteMemory(pid_t pid, uintptr_t address, size_t size,
                      std::vector<uint8_t>& output);
bool writeRemoteMemory(pid_t pid, uintptr_t address, const uint8_t* data, size_t size);
pid_t findPidByPackage(const std::string& packageName);
}  // namespace diagnostic

namespace {

constexpr jint kMaximumTransferSize = 16 * 1024 * 1024;

bool toAddress(jlong value, uintptr_t& address) {
    if (value < 0) return false;
    const uint64_t wide = static_cast<uint64_t>(value);
    if (wide > std::numeric_limits<uintptr_t>::max()) return false;
    address = static_cast<uintptr_t>(wide);
    return true;
}

}  // namespace

static jbyteArray readRemoteMemory(JNIEnv* env, jobject, jint pid, jlong addressValue,
                                   jint size) {
    uintptr_t address = 0;
    if (size <= 0 || size > kMaximumTransferSize || !toAddress(addressValue, address)) {
        return nullptr;
    }
    std::vector<uint8_t> output;
    if (!diagnostic::readRemoteMemory(static_cast<pid_t>(pid), address,
                                      static_cast<size_t>(size), output)) {
        return nullptr;
    }
    jbyteArray result = env->NewByteArray(static_cast<jsize>(output.size()));
    if (result == nullptr) return nullptr;
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(output.size()),
                            reinterpret_cast<const jbyte*>(output.data()));
    return result;
}

static jboolean writeRemoteMemory(JNIEnv* env, jobject, jint pid, jlong addressValue,
                                  jbyteArray data) {
    uintptr_t address = 0;
    if (data == nullptr || !toAddress(addressValue, address)) return JNI_FALSE;
    const jsize length = env->GetArrayLength(data);
    if (length < 0 || length > kMaximumTransferSize) return JNI_FALSE;
    std::vector<uint8_t> output(static_cast<size_t>(length));
    if (length > 0) {
        env->GetByteArrayRegion(data, 0, length, reinterpret_cast<jbyte*>(output.data()));
        if (env->ExceptionCheck()) return JNI_FALSE;
    }
    return diagnostic::writeRemoteMemory(static_cast<pid_t>(pid), address, output.data(),
                                         output.size()) ? JNI_TRUE : JNI_FALSE;
}

static jint getPidByPackage(JNIEnv* env, jobject, jstring packageName) {
    if (packageName == nullptr) return -1;
    const char* characters = env->GetStringUTFChars(packageName, nullptr);
    if (characters == nullptr) return -1;
    const pid_t pid = diagnostic::findPidByPackage(std::string(characters));
    env->ReleaseStringUTFChars(packageName, characters);
    return static_cast<jint>(pid);
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    jclass bridgeClass = env->FindClass("com/example/testrunner/nativebridge/NativeBridge");
    if (bridgeClass == nullptr) return JNI_ERR;

    JNINativeMethod methods[] = {
        {const_cast<char*>("readRemoteMemory"), const_cast<char*>("(IJI)[B"),
         reinterpret_cast<void*>(&readRemoteMemory)},
        {const_cast<char*>("writeRemoteMemory"), const_cast<char*>("(IJ[B)Z"),
         reinterpret_cast<void*>(&writeRemoteMemory)},
        {const_cast<char*>("getPidByPackage"), const_cast<char*>("(Ljava/lang/String;)I"),
         reinterpret_cast<void*>(&getPidByPackage)}
    };
    const jint result = env->RegisterNatives(
        bridgeClass, methods, static_cast<jint>(sizeof(methods) / sizeof(methods[0])));
    env->DeleteLocalRef(bridgeClass);
    if (result != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, "TestRunnerNative",
                            "RegisterNatives failed: %d", result);
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
