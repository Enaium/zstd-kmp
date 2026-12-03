cmake_minimum_required(VERSION 3.16)

# Builds libzstd_jni (JNI bridge + statically linked libzstd) for one target.
project(zstd-kmp-jni C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

if(NOT DEFINED ZSTD_SOURCE_DIR)
    set(ZSTD_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../zstd")
endif()

set(ZSTD_BUILD_STATIC ON CACHE BOOL "" FORCE)
set(ZSTD_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_CONTRIB OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_DICTBUILDER OFF CACHE BOOL "" FORCE)
set(ZSTD_MULTITHREAD_SUPPORT ON CACHE BOOL "" FORCE)
set(ZSTD_IS_SUBPROJECT ON CACHE BOOL "" FORCE)

add_subdirectory(${ZSTD_SOURCE_DIR}/build/cmake zstd)
set_target_properties(libzstd_static PROPERTIES POSITION_INDEPENDENT_CODE ON)

add_library(zstd_jni SHARED zstd_jni.c)
set_target_properties(zstd_jni PROPERTIES OUTPUT_NAME zstd_jni)
target_include_directories(zstd_jni PRIVATE
    ${ZSTD_SOURCE_DIR}/lib
    ${CMAKE_CURRENT_SOURCE_DIR}
)
set_target_properties(libzstd_static PROPERTIES C_VISIBILITY_PRESET default)

if(ANDROID_JNI)
    # The NDK sysroot ships a self-contained jni.h on the compiler's default
    # include path; the host JDK's headers are wrong for cross-compilation.
elseif(JNI_INCLUDE_DIR)
    target_include_directories(zstd_jni PRIVATE ${JNI_INCLUDE_DIR})
else()
    find_package(JNI REQUIRED)
    target_include_directories(zstd_jni PRIVATE ${JNI_INCLUDE_DIRS})
endif()
if(JNI_INCLUDE_DIR_PLATFORM)
    target_include_directories(zstd_jni PRIVATE ${JNI_INCLUDE_DIR_PLATFORM})
endif()

target_link_libraries(zstd_jni PRIVATE libzstd_static)

if(WIN32)
    set_target_properties(zstd_jni PROPERTIES PREFIX "")
endif()
