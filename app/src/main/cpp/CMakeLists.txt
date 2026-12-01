cmake_minimum_required(VERSION 3.22.1)
project(statuslab_jpeg444 LANGUAGES C)
include(ExternalProject)

# Official source archive, SHA-256 from the upstream 3.2.1 release.
# No prebuilt third-party .so or unpinned dependency.
set(JPEG_SOURCE "${CMAKE_CURRENT_BINARY_DIR}/jpeg-source")
set(JPEG_BUILD "${CMAKE_CURRENT_BINARY_DIR}/jpeg-build")
ExternalProject_Add(jpeg_vendor
    URL "https://github.com/libjpeg-turbo/libjpeg-turbo/releases/download/3.2.1/libjpeg-turbo-3.2.1.tar.gz"
    URL_HASH SHA256=c27ad72a68da151177929aa969ae773a2da5ac2af9ce946079314fdac8cece7f
    SOURCE_DIR "${JPEG_SOURCE}"
    BINARY_DIR "${JPEG_BUILD}"
    CMAKE_GENERATOR "${CMAKE_GENERATOR}"
    CMAKE_ARGS
        "-DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}"
        "-DANDROID_ABI=${ANDROID_ABI}"
        "-DANDROID_PLATFORM=${ANDROID_PLATFORM}"
        "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
        "-DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM}"
        "-DCMAKE_BUILD_TYPE=Release"
        "-DCMAKE_POSITION_INDEPENDENT_CODE=ON"
        "-DENABLE_SHARED=OFF"
        "-DENABLE_STATIC=ON"
        "-DWITH_TURBOJPEG=OFF"
        "-DWITH_TOOLS=OFF"
        "-DWITH_TESTS=OFF"
        "-DWITH_SIMD=OFF"
    BUILD_COMMAND "${CMAKE_COMMAND}" --build <BINARY_DIR> --target jpeg-static --parallel 2
    BUILD_BYPRODUCTS "${JPEG_BUILD}/libjpeg.a"
    INSTALL_COMMAND ""
)
add_library(statuslab_jpeg444 SHARED jpeg444.c)
add_dependencies(statuslab_jpeg444 jpeg_vendor)
target_include_directories(statuslab_jpeg444 PRIVATE "${JPEG_SOURCE}/src" "${JPEG_BUILD}")
target_link_libraries(statuslab_jpeg444 PRIVATE "${JPEG_BUILD}/libjpeg.a" jnigraphics log)
target_compile_options(statuslab_jpeg444 PRIVATE -Wall -Wextra -Werror -fvisibility=hidden)
target_link_options(statuslab_jpeg444 PRIVATE "-Wl,--exclude-libs,ALL" "-Wl,-z,max-page-size=16384")
