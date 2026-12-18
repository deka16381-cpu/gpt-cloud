cmake_minimum_required(VERSION 3.10.2)
project(tr_native LANGUAGES CXX)

add_library(tr-native SHARED
        native_bridge.cpp
        diagnostic_memory.cpp)

target_compile_features(tr-native PRIVATE cxx_std_17)
target_compile_options(tr-native PRIVATE -Wall -Wextra)

find_library(log-lib log)
target_link_libraries(tr-native ${log-lib})
