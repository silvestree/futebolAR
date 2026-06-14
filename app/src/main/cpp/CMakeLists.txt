cmake_minimum_required(VERSION 3.22.1)
project(futar_native CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Source files
add_library(futar_native SHARED
    jni_bridge.cpp
    ball_detector.cpp
    kalman_tracker.cpp
    goal_calibrator.cpp
    kick_analyzer.cpp
)

# System libs
find_library(log-lib     log)
find_library(android-lib android)

# OpenCV via Prefab (buildFeatures.prefab = true in build.gradle.kts)
# org.opencv:opencv:4.10.0 exposes OpenCV::opencv_java4
find_package(OpenCV REQUIRED)

target_include_directories(futar_native PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(futar_native PRIVATE
    -Wall
    -Wno-unused-parameter
    -O2
)

target_link_libraries(futar_native
    ${log-lib}
    ${android-lib}
    OpenCV::opencv_java4
)
