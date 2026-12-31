cmake_minimum_required(VERSION 3.22.1)
project(archive_jni LANGUAGES C CXX)

set(THIRD_PARTY_DIR "D:/WineAndroid/third_party")

# --- Static liblzma (xz 5.8.5, 0BSD) ---
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(XZ_NLS OFF CACHE BOOL "" FORCE)
set(XZ_DOC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_XZ OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_XZDEC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_LZMADEC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_LZMAINFO OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_SYMLINKS OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_SYMLINKS_LZMA OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_SCRIPTS OFF CACHE BOOL "" FORCE)
set(XZ_DOXYGEN OFF CACHE BOOL "" FORCE)
set(XZ_SMALL OFF CACHE BOOL "" FORCE)
set(XZ_MICROLZMA_ENCODER OFF CACHE BOOL "" FORCE)
set(XZ_LZIP_DECODER OFF CACHE BOOL "" FORCE)
set(XZ_THREADS "no" CACHE STRING "" FORCE)
add_subdirectory("${THIRD_PARTY_DIR}/xz" "${CMAKE_BINARY_DIR}/xz" EXCLUDE_FROM_ALL)

# --- Static libarchive (3.8.12, BSD-2-Clause) ---
set(ENABLE_TEST OFF CACHE BOOL "" FORCE)
set(ENABLE_TAR OFF CACHE BOOL "" FORCE)
set(ENABLE_CPIO OFF CACHE BOOL "" FORCE)
set(ENABLE_CAT OFF CACHE BOOL "" FORCE)
set(ENABLE_UNZIP OFF CACHE BOOL "" FORCE)
set(ENABLE_ACL OFF CACHE BOOL "" FORCE)
set(ENABLE_XATTR OFF CACHE BOOL "" FORCE)
set(ENABLE_ICONV OFF CACHE BOOL "" FORCE)
set(ENABLE_OPENSSL OFF CACHE BOOL "" FORCE)
set(ENABLE_LIBXML2 OFF CACHE BOOL "" FORCE)
set(ENABLE_EXPAT OFF CACHE BOOL "" FORCE)
set(ENABLE_LIBB2 OFF CACHE BOOL "" FORCE)
set(ENABLE_LZ4 OFF CACHE BOOL "" FORCE)
set(ENABLE_LZO OFF CACHE BOOL "" FORCE)
set(ENABLE_ZSTD OFF CACHE BOOL "" FORCE)
set(ENABLE_BZip2 OFF CACHE BOOL "" FORCE)
set(ENABLE_PCREPOSIX OFF CACHE BOOL "" FORCE)
set(ENABLE_PCRE2POSIX OFF CACHE BOOL "" FORCE)
set(ENABLE_LIBGCC OFF CACHE BOOL "" FORCE)
set(ENABLE_ZLIB ON CACHE BOOL "" FORCE)
# Disable auto FindLibLZMA on cross-compile; wire our in-tree static liblzma directly below.
set(ENABLE_LZMA OFF CACHE BOOL "" FORCE)
add_subdirectory("${THIRD_PARTY_DIR}/libarchive" "${CMAKE_BINARY_DIR}/libarchive" EXCLUDE_FROM_ALL)

# Wire static liblzma headers/defines/link directly onto archive_static for .7z/.xz/.lzma support.
target_include_directories(archive_static PRIVATE "${THIRD_PARTY_DIR}/xz/src/liblzma/api")
target_compile_definitions(archive_static PRIVATE HAVE_LIBLZMA=1 HAVE_LZMA_H=1 LZMA_API_STATIC=1)
target_link_libraries(archive_static liblzma)

# --- Build-time App Lock & Anti-Tamper config (defaults safe when keys/applock.properties absent) ---
set(APP_LOCK_ENABLED "0" CACHE STRING "Enable build-time PBKDF2 App Lock")
set(APP_LOCK_HASH_HEX "" CACHE STRING "PBKDF2-HMAC-SHA256 derived hash hex")
set(APP_LOCK_SALT_HEX "" CACHE STRING "Random salt hex")
set(APP_LOCK_ITERS "210000" CACHE STRING "PBKDF2 iterations")
set(APP_EXPECTED_CERT_HEX "" CACHE STRING "Expected APK signing cert SHA-256 hex")

# --- JNI Bridge shared library (16KB page-aligned) ---
add_library(archive_jni SHARED archive_jni.cpp security_jni.cpp)
target_include_directories(archive_jni PRIVATE "${THIRD_PARTY_DIR}/libarchive/libarchive")
target_compile_options(archive_jni PRIVATE "-fvisibility=hidden")
target_compile_definitions(archive_jni PRIVATE
    APP_LOCK_ENABLED=${APP_LOCK_ENABLED}
    APP_LOCK_HASH_HEX="${APP_LOCK_HASH_HEX}"
    APP_LOCK_SALT_HEX="${APP_LOCK_SALT_HEX}"
    APP_LOCK_ITERS=${APP_LOCK_ITERS}
    APP_EXPECTED_CERT_HEX="${APP_EXPECTED_CERT_HEX}"
)
target_link_options(archive_jni PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(archive_jni PRIVATE archive_static liblzma z log)
