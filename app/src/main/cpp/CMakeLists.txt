cmake_minimum_required(VERSION 3.22.1)

project("amla-engine")

find_package(oboe REQUIRED CONFIG)

add_library(
        amla-engine
        SHARED
        amla_engine.cpp
        amla_dsp.cpp
        amla_convolver.cpp
        amla_system_dsp.cpp
        amla_jni.cpp
)

find_library(log-lib log)

target_link_libraries(amla-engine ${log-lib} oboe::oboe)
