cmake_minimum_required(VERSION 3.22.1)
project(virtualcamera LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(virtualcamera SHARED
    src/ConfigManager.cpp
    src/MediaCodecDecoder.cpp
    src/YuvFrameConverter.cpp
    src/HookEngine.cpp
    src/CameraStreamInjector.cpp
    src/LibraryEntry.cpp
)

target_include_directories(virtualcamera PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/src
)

target_compile_options(virtualcamera PRIVATE
    -Wall
    -Wextra
    -O2
    -fvisibility=hidden
    -D_FILE_OFFSET_BITS=64
)

find_library(LOG_LIB log)
find_library(MEDIANDK_LIB mediandk)
find_library(ANDROID_LIB android)

target_link_libraries(virtualcamera PRIVATE
    ${LOG_LIB}
    ${MEDIANDK_LIB}
    ${ANDROID_LIB}
    dl
)
