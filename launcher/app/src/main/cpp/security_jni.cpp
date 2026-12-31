#include <jni.h>
#include <android/log.h>
#include <cctype>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>

#if __has_include("security_config.h")
#include "security_config.h"
#endif

#ifndef APP_LOCK_ENABLED
#define APP_LOCK_ENABLED 0
#endif

#ifndef APP_LOCK_HASH_HEX
#define APP_LOCK_HASH_HEX ""
#endif

#ifndef APP_LOCK_SALT_HEX
#define APP_LOCK_SALT_HEX ""
#endif

#ifndef APP_LOCK_ITERS
#define APP_LOCK_ITERS 210000
#endif

#ifndef APP_EXPECTED_CERT_HEX
#define APP_EXPECTED_CERT_HEX ""
#endif

namespace {

constexpr uint8_t keyByte(size_t i) {
    return static_cast<uint8_t>(((i * 0x5Du) + 0xA7u) ^ 0x3Cu);
}

template <size_t N>
struct ObfStr {
    uint8_t data[N]{};
    constexpr explicit ObfStr(const char (&src)[N]) {
        for (size_t i = 0; i < N; ++i) {
            data[i] = static_cast<uint8_t>(src[i]) ^ keyByte(i);
        }
    }
    std::string decode() const {
        if (N <= 1) return {};
        std::string out(N - 1, '\0');
        for (size_t i = 0; i < N - 1; ++i) {
            out[i] = static_cast<char>(data[i] ^ keyByte(i));
        }
        return out;
    }
};

constexpr ObfStr<sizeof(APP_LOCK_HASH_HEX)> kObfLockHash(APP_LOCK_HASH_HEX);
constexpr ObfStr<sizeof(APP_LOCK_SALT_HEX)> kObfLockSalt(APP_LOCK_SALT_HEX);
constexpr ObfStr<sizeof(APP_EXPECTED_CERT_HEX)> kObfExpectedCert(APP_EXPECTED_CERT_HEX);
constexpr ObfStr<sizeof("com.personal.gamelauncher")> kObfPkg("com.personal.gamelauncher");
constexpr ObfStr<sizeof("/proc/self/status")> kObfStatus("/proc/self/status");
constexpr ObfStr<sizeof("/proc/self/maps")> kObfMaps("/proc/self/maps");
constexpr ObfStr<sizeof("frida-agent")> kObfFridaAgent("frida-agent");
constexpr ObfStr<sizeof("frida-gadget")> kObfFridaGadget("frida-gadget");
constexpr ObfStr<sizeof("libxposed")> kObfXposed("libxposed");

constexpr int FLAG_TRACER_DETECTED = 1 << 0;
constexpr int FLAG_DEBUGGABLE      = 1 << 1;
constexpr int FLAG_CERT_MISMATCH   = 1 << 2;
constexpr int FLAG_PKG_MISMATCH    = 1 << 3;
constexpr int FLAG_HOOK_DETECTED   = 1 << 4;

bool constantTimeEqualsLower(const std::string& a, const std::string& b) {
    if (a.empty() || a.size() != b.size()) return false;
    uint8_t diff = 0;
    for (size_t i = 0; i < a.size(); ++i) {
        const uint8_t ca = static_cast<uint8_t>(std::tolower(static_cast<unsigned char>(a[i])));
        const uint8_t cb = static_cast<uint8_t>(std::tolower(static_cast<unsigned char>(b[i])));
        diff |= static_cast<uint8_t>(ca ^ cb);
    }
    return diff == 0;
}

void wipeString(std::string& s) {
    volatile char* p = s.empty() ? nullptr : &s[0];
    if (p) {
        for (size_t i = 0; i < s.size(); ++i) p[i] = '\0';
    }
    s.clear();
}

std::string toLowerHex(const uint8_t* bytes, size_t len) {
    static const char kHex[] = "0123456789abcdef";
    std::string out;
    out.reserve(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out.push_back(kHex[(bytes[i] >> 4) & 0x0Fu]);
        out.push_back(kHex[bytes[i] & 0x0Fu]);
    }
    return out;
}

bool hasTracerPid() {
    std::string path = kObfStatus.decode();
    FILE* f = std::fopen(path.c_str(), "r");
    wipeString(path);
    if (!f) return false;
    char line[256];
    bool traced = false;
    while (std::fgets(line, sizeof(line), f)) {
        if (std::strncmp(line, "TracerPid:", 10) == 0) {
            long pid = std::strtol(line + 10, nullptr, 10);
            if (pid > 0) traced = true;
            break;
        }
    }
    std::fclose(f);
    return traced;
}

bool hasInstrumentationMaps() {
    std::string path = kObfMaps.decode();
    FILE* f = std::fopen(path.c_str(), "r");
    wipeString(path);
    if (!f) return false;
    std::string m1 = kObfFridaAgent.decode();
    std::string m2 = kObfFridaGadget.decode();
    std::string m3 = kObfXposed.decode();
    char line[512];
    bool found = false;
    while (std::fgets(line, sizeof(line), f)) {
        if (std::strstr(line, m1.c_str()) ||
            std::strstr(line, m2.c_str()) ||
            std::strstr(line, m3.c_str())) {
            found = true;
            break;
        }
    }
    wipeString(m1);
    wipeString(m2);
    wipeString(m3);
    std::fclose(f);
    return found;
}

bool clearIfExc(JNIEnv* env) {
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return true;
    }
    return false;
}

int getAndroidSdkInt(JNIEnv* env) {
    jclass cls = env->FindClass("android/os/Build$VERSION");
    if (!cls || clearIfExc(env)) return 0;
    jfieldID fid = env->GetStaticFieldID(cls, "SDK_INT", "I");
    int sdk = (fid && !clearIfExc(env)) ? env->GetStaticIntField(cls, fid) : 0;
    env->DeleteLocalRef(cls);
    return sdk;
}

bool isDebuggableApp(JNIEnv* env, jobject context) {
    jclass ctxCls = env->GetObjectClass(context);
    if (!ctxCls || clearIfExc(env)) return false;
    jmethodID getAppInfo = env->GetMethodID(ctxCls, "getApplicationInfo", "()Landroid/content/pm/ApplicationInfo;");
    if (!getAppInfo || clearIfExc(env)) {
        env->DeleteLocalRef(ctxCls);
        return false;
    }
    jobject appInfo = env->CallObjectMethod(context, getAppInfo);
    env->DeleteLocalRef(ctxCls);
    if (!appInfo || clearIfExc(env)) return false;
    jclass aiCls = env->GetObjectClass(appInfo);
    jfieldID flagsFid = aiCls ? env->GetFieldID(aiCls, "flags", "I") : nullptr;
    int flags = (flagsFid && !clearIfExc(env)) ? env->GetIntField(appInfo, flagsFid) : 0;
    if (aiCls) env->DeleteLocalRef(aiCls);
    env->DeleteLocalRef(appInfo);
    return (flags & 2) != 0; // ApplicationInfo.FLAG_DEBUGGABLE == 2
}

std::string getPackageNameJni(JNIEnv* env, jobject context) {
    jclass ctxCls = env->GetObjectClass(context);
    if (!ctxCls || clearIfExc(env)) return {};
    jmethodID mid = env->GetMethodID(ctxCls, "getPackageName", "()Ljava/lang/String;");
    env->DeleteLocalRef(ctxCls);
    if (!mid || clearIfExc(env)) return {};
    auto jname = static_cast<jstring>(env->CallObjectMethod(context, mid));
    if (!jname || clearIfExc(env)) return {};
    const char* utf = env->GetStringUTFChars(jname, nullptr);
    std::string out = utf ? utf : "";
    if (utf) env->ReleaseStringUTFChars(jname, utf);
    env->DeleteLocalRef(jname);
    return out;
}

std::string getSigningCertSha256(JNIEnv* env, jobject context) {
    jclass ctxCls = env->GetObjectClass(context);
    if (!ctxCls || clearIfExc(env)) return {};
    jmethodID getPm = env->GetMethodID(ctxCls, "getPackageManager", "()Landroid/content/pm/PackageManager;");
    jmethodID getPkg = env->GetMethodID(ctxCls, "getPackageName", "()Ljava/lang/String;");
    env->DeleteLocalRef(ctxCls);
    if (!getPm || !getPkg || clearIfExc(env)) return {};

    jobject pm = env->CallObjectMethod(context, getPm);
    auto pkg = static_cast<jstring>(env->CallObjectMethod(context, getPkg));
    if (!pm || !pkg || clearIfExc(env)) {
        if (pm) env->DeleteLocalRef(pm);
        if (pkg) env->DeleteLocalRef(pkg);
        return {};
    }

    const int sdk = getAndroidSdkInt(env);
    jclass pmCls = env->GetObjectClass(pm);
    jmethodID getPkgInfo = env->GetMethodID(
        pmCls,
        "getPackageInfo",
        "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;"
    );
    env->DeleteLocalRef(pmCls);
    if (!getPkgInfo || clearIfExc(env)) {
        env->DeleteLocalRef(pm);
        env->DeleteLocalRef(pkg);
        return {};
    }

    const jint flags = (sdk >= 28) ? 0x08000000 : 64; // GET_SIGNING_CERTIFICATES / GET_SIGNATURES
    jobject pkgInfo = env->CallObjectMethod(pm, getPkgInfo, pkg, flags);
    env->DeleteLocalRef(pm);
    env->DeleteLocalRef(pkg);
    if (!pkgInfo || clearIfExc(env)) return {};

    jclass piCls = env->GetObjectClass(pkgInfo);
    jobjectArray sigArr = nullptr;
    if (sdk >= 28) {
        jfieldID siFid = env->GetFieldID(piCls, "signingInfo", "Landroid/content/pm/SigningInfo;");
        if (siFid && !clearIfExc(env)) {
            jobject signingInfo = env->GetObjectField(pkgInfo, siFid);
            if (signingInfo && !clearIfExc(env)) {
                jclass siCls = env->GetObjectClass(signingInfo);
                jmethodID getSigners = env->GetMethodID(siCls, "getApkContentsSigners", "()[Landroid/content/pm/Signature;");
                env->DeleteLocalRef(siCls);
                if (getSigners && !clearIfExc(env)) {
                    sigArr = static_cast<jobjectArray>(env->CallObjectMethod(signingInfo, getSigners));
                    if (clearIfExc(env)) sigArr = nullptr;
                }
                env->DeleteLocalRef(signingInfo);
            }
        }
    } else {
        jfieldID sigFid = env->GetFieldID(piCls, "signatures", "[Landroid/content/pm/Signature;");
        if (sigFid && !clearIfExc(env)) {
            sigArr = static_cast<jobjectArray>(env->GetObjectField(pkgInfo, sigFid));
            if (clearIfExc(env)) sigArr = nullptr;
        }
    }
    env->DeleteLocalRef(piCls);
    env->DeleteLocalRef(pkgInfo);

    if (!sigArr || env->GetArrayLength(sigArr) <= 0) {
        if (sigArr) env->DeleteLocalRef(sigArr);
        return {};
    }

    jobject sig0 = env->GetObjectArrayElement(sigArr, 0);
    env->DeleteLocalRef(sigArr);
    if (!sig0 || clearIfExc(env)) return {};

    jclass sigCls = env->GetObjectClass(sig0);
    jmethodID toBytes = env->GetMethodID(sigCls, "toByteArray", "()[B");
    env->DeleteLocalRef(sigCls);
    auto certBytes = (toBytes && !clearIfExc(env))
        ? static_cast<jbyteArray>(env->CallObjectMethod(sig0, toBytes))
        : nullptr;
    env->DeleteLocalRef(sig0);
    if (!certBytes || clearIfExc(env)) return {};

    jclass mdCls = env->FindClass("java/security/MessageDigest");
    if (!mdCls || clearIfExc(env)) {
        env->DeleteLocalRef(certBytes);
        return {};
    }
    jmethodID getInst = env->GetStaticMethodID(mdCls, "getInstance", "(Ljava/lang/String;)Ljava/security/MessageDigest;");
    jmethodID digestMid = env->GetMethodID(mdCls, "digest", "([B)[B");
    jstring shaName = env->NewStringUTF("SHA-256");
    jobject md = (getInst && shaName) ? env->CallStaticObjectMethod(mdCls, getInst, shaName) : nullptr;
    if (shaName) env->DeleteLocalRef(shaName);
    env->DeleteLocalRef(mdCls);
    if (!md || !digestMid || clearIfExc(env)) {
        if (md) env->DeleteLocalRef(md);
        env->DeleteLocalRef(certBytes);
        return {};
    }

    auto hashBytes = static_cast<jbyteArray>(env->CallObjectMethod(md, digestMid, certBytes));
    env->DeleteLocalRef(md);
    env->DeleteLocalRef(certBytes);
    if (!hashBytes || clearIfExc(env)) return {};

    jsize hLen = env->GetArrayLength(hashBytes);
    jbyte* hPtr = env->GetByteArrayElements(hashBytes, nullptr);
    std::string hex;
    if (hPtr && hLen > 0) {
        hex = toLowerHex(reinterpret_cast<const uint8_t*>(hPtr), static_cast<size_t>(hLen));
    }
    if (hPtr) env->ReleaseByteArrayElements(hashBytes, hPtr, JNI_ABORT);
    env->DeleteLocalRef(hashBytes);
    return hex;
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_personal_gamelauncher_security_NativeSecurityGuard_nativeIsLockEnabled(
    JNIEnv* /*env*/, jobject /*thiz*/) {
#if APP_LOCK_ENABLED
    std::string h = kObfLockHash.decode();
    std::string s = kObfLockSalt.decode();
    bool ok = (h.size() == 64 && s.size() >= 32);
    wipeString(h);
    wipeString(s);
    return ok ? JNI_TRUE : JNI_FALSE;
#else
    return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_personal_gamelauncher_security_NativeSecurityGuard_nativeGetLockSaltHex(
    JNIEnv* env, jobject /*thiz*/) {
    std::string salt = kObfLockSalt.decode();
    jstring res = env->NewStringUTF(salt.c_str());
    wipeString(salt);
    return res;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_personal_gamelauncher_security_NativeSecurityGuard_nativeGetLockIterations(
    JNIEnv* /*env*/, jobject /*thiz*/) {
    return static_cast<jint>(APP_LOCK_ITERS);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_personal_gamelauncher_security_NativeSecurityGuard_nativeCheckRuntimeIntegrity(
    JNIEnv* env, jobject /*thiz*/, jobject context) {
    int flags = 0;

    if (hasTracerPid()) {
        flags |= FLAG_TRACER_DETECTED;
    }
    if (hasInstrumentationMaps()) {
        flags |= FLAG_HOOK_DETECTED;
    }
    if (context) {
        if (isDebuggableApp(env, context)) {
            flags |= FLAG_DEBUGGABLE;
        }
        std::string actualPkg = getPackageNameJni(env, context);
        std::string expectedPkg = kObfPkg.decode();
        if (actualPkg != expectedPkg) {
            flags |= FLAG_PKG_MISMATCH;
        }
        wipeString(actualPkg);
        wipeString(expectedPkg);

        std::string expectedCert = kObfExpectedCert.decode();
        if (expectedCert.size() == 64) {
            std::string actualCert = getSigningCertSha256(env, context);
            if (!constantTimeEqualsLower(actualCert, expectedCert)) {
                flags |= FLAG_CERT_MISMATCH;
            }
            wipeString(actualCert);
        }
        wipeString(expectedCert);
    }

    return static_cast<jint>(flags);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_personal_gamelauncher_security_NativeSecurityGuard_nativeVerifyDerivedHash(
    JNIEnv* env, jobject /*thiz*/, jstring derivedHashHex) {
#if !APP_LOCK_ENABLED
    (void)env;
    (void)derivedHashHex;
    return JNI_TRUE;
#else
    if (!derivedHashHex) return JNI_FALSE;
    const char* utf = env->GetStringUTFChars(derivedHashHex, nullptr);
    if (!utf) return JNI_FALSE;
    std::string candidate(utf);
    env->ReleaseStringUTFChars(derivedHashHex, utf);

    std::string expected = kObfLockHash.decode();
    bool match = (expected.size() == 64 && constantTimeEqualsLower(candidate, expected));
    wipeString(candidate);
    wipeString(expected);
    return match ? JNI_TRUE : JNI_FALSE;
#endif
}
