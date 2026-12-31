#include <jni.h>
#include <android/log.h>

#include <archive.h>
#include <archive_entry.h>

#include <cerrno>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <string>
#include <sys/stat.h>

#define LOG_TAG "ArchiveJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace {

bool isSafeRelativePath(const std::string& raw, std::string& normalized) {
    if (raw.empty()) return false;
    std::string p = raw;
    for (char& ch : p) {
        if (ch == '\\') ch = '/';
    }
    if (p.empty() || p[0] == '/') return false;
    // Reject Windows drive prefixes like C:
    if (p.size() >= 2 && std::isalpha(static_cast<unsigned char>(p[0])) && p[1] == ':') {
        return false;
    }

    // Split on '/' and reject any ".." segment
    std::string out;
    size_t pos = 0;
    while (pos <= p.size()) {
        size_t slash = p.find('/', pos);
        std::string seg = (slash == std::string::npos) ? p.substr(pos) : p.substr(pos, slash - pos);
        if (seg == "..") return false;
        if (!seg.empty() && seg != ".") {
            if (!out.empty()) out.push_back('/');
            out += seg;
        }
        if (slash == std::string::npos) break;
        pos = slash + 1;
    }
    if (out.empty()) return false;
    normalized = out;
    return true;
}

bool makeDirsRecursive(const std::string& path) {
    std::error_code ec;
    std::filesystem::create_directories(path, ec);
    return !ec;
}

int copyArchiveDataToFile(struct archive* ar, FILE* out, int64_t& bytesDelta) {
    const void* buff = nullptr;
    size_t size = 0;
    la_int64_t offset = 0;
    bytesDelta = 0;

    for (;;) {
        int r = archive_read_data_block(ar, &buff, &size, &offset);
        if (r == ARCHIVE_EOF) return ARCHIVE_OK;
        if (r < ARCHIVE_OK) return r;
        if (size > 0 && buff != nullptr) {
            if (fseeko(out, static_cast<off_t>(offset), SEEK_SET) != 0) {
                return ARCHIVE_FATAL;
            }
            size_t written = fwrite(buff, 1, size, out);
            if (written != size) {
                return ARCHIVE_FATAL;
            }
            bytesDelta += static_cast<int64_t>(written);
        }
    }
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_personal_gamelauncher_importer_LibArchiveBridge_nativeExtractArchive(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jArchivePath,
        jstring jDestDir,
        jobject jCallback) {

    const char* archivePathChars = env->GetStringUTFChars(jArchivePath, nullptr);
    const char* destDirChars = env->GetStringUTFChars(jDestDir, nullptr);
    if (!archivePathChars || !destDirChars) {
        if (archivePathChars) env->ReleaseStringUTFChars(jArchivePath, archivePathChars);
        if (destDirChars) env->ReleaseStringUTFChars(jDestDir, destDirChars);
        return -1;
    }

    std::string archivePath(archivePathChars);
    std::string destDir(destDirChars);
    env->ReleaseStringUTFChars(jArchivePath, archivePathChars);
    env->ReleaseStringUTFChars(jDestDir, destDirChars);

    while (destDir.size() > 1 && destDir.back() == '/') {
        destDir.pop_back();
    }
    if (!makeDirsRecursive(destDir)) {
        LOGE("Cannot create destination dir: %s", destDir.c_str());
        return -3;
    }

    jmethodID onProgressMethod = nullptr;
    if (jCallback != nullptr) {
        jclass cbClass = env->GetObjectClass(jCallback);
        if (cbClass != nullptr) {
            onProgressMethod = env->GetMethodID(cbClass, "onProgress", "(JILjava/lang/String;)Z");
        }
    }

    struct archive* ar = archive_read_new();
    if (!ar) return -4;

    archive_read_support_format_zip(ar);
    archive_read_support_format_7zip(ar);
    archive_read_support_format_rar(ar);
    archive_read_support_format_rar5(ar);
    archive_read_support_format_tar(ar);
    archive_read_support_filter_all(ar);

    // 64 KB streaming read buffer
    int openRes = archive_read_open_filename(ar, archivePath.c_str(), 65536);
    if (openRes != ARCHIVE_OK) {
        LOGE("Failed to open archive %s: %s", archivePath.c_str(), archive_error_string(ar));
        archive_read_free(ar);
        return -5;
    }

    struct archive_entry* entry = nullptr;
    int64_t totalBytes = 0;
    int totalEntries = 0;
    int64_t lastReportedBytes = 0;
    int retCode = 0;

    for (;;) {
        int r = archive_read_next_header(ar, &entry);
        if (r == ARCHIVE_EOF) {
            retCode = 0;
            break;
        }
        if (r < ARCHIVE_WARN) {
            LOGE("Header read error: %s", archive_error_string(ar));
            retCode = -6;
            break;
        }

        const char* rawPath = archive_entry_pathname(entry);
        if (!rawPath) {
            archive_read_data_skip(ar);
            continue;
        }

        std::string safeRel;
        if (!isSafeRelativePath(rawPath, safeRel)) {
            LOGW("Skipping unsafe archive entry (Zip Slip guard): %s", rawPath);
            archive_read_data_skip(ar);
            continue;
        }

        std::string targetPath = destDir + "/" + safeRel;
        mode_t fileType = archive_entry_filetype(entry);

        if (fileType == AE_IFDIR) {
            makeDirsRecursive(targetPath);
        } else if (fileType == AE_IFREG) {
            size_t lastSlash = targetPath.rfind('/');
            if (lastSlash != std::string::npos) {
                makeDirsRecursive(targetPath.substr(0, lastSlash));
            }
            FILE* out = fopen(targetPath.c_str(), "wb");
            if (!out) {
                LOGE("Failed opening output file %s (errno=%d)", targetPath.c_str(), errno);
                retCode = -7;
                break;
            }
            int64_t delta = 0;
            int copyRes = copyArchiveDataToFile(ar, out, delta);
            fclose(out);
            totalBytes += delta;
            if (copyRes < ARCHIVE_WARN) {
                LOGE("Data read error on %s: %s", safeRel.c_str(), archive_error_string(ar));
                retCode = -8;
                break;
            }
        } else {
            // Skip symlinks/devices/FIFOs from untrusted archives for safety.
            archive_read_data_skip(ar);
        }

        totalEntries++;

        if (jCallback != nullptr && onProgressMethod != nullptr &&
                (totalEntries % 16 == 0 || (totalBytes - lastReportedBytes) >= (256 * 1024))) {
            lastReportedBytes = totalBytes;
            jstring jEntry = env->NewStringUTF(safeRel.c_str());
            jboolean keepGoing = env->CallBooleanMethod(jCallback, onProgressMethod,
                    static_cast<jlong>(totalBytes), static_cast<jint>(totalEntries), jEntry);
            if (jEntry) env->DeleteLocalRef(jEntry);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                retCode = -9;
                break;
            }
            if (!keepGoing) {
                retCode = -2; // Cancelled by user
                break;
            }
        }
    }

    if (retCode == 0 && jCallback != nullptr && onProgressMethod != nullptr) {
        jstring jDone = env->NewStringUTF("");
        env->CallBooleanMethod(jCallback, onProgressMethod,
                static_cast<jlong>(totalBytes), static_cast<jint>(totalEntries), jDone);
        if (jDone) env->DeleteLocalRef(jDone);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }

    archive_read_close(ar);
    archive_read_free(ar);
    return retCode;
}
