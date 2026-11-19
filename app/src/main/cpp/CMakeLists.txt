cmake_minimum_required(VERSION 3.22.1)
project("viperlocal" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(VERSION_CODE "00000000" CACHE STRING "Build version code")
set(VERSION_NAME "0.0.0" CACHE STRING "Build version name")
add_compile_definitions(VERSION_CODE=${VERSION_CODE})
add_compile_definitions(VERSION_NAME="${VERSION_NAME}")

add_compile_options(-O3 -DNDEBUG -ffunction-sections -fdata-sections -fno-exceptions -fno-rtti)

add_subdirectory(ViPERDSP)

# Upstream relies on libc++ pulling <cstdint>/<cstring>/<cmath> in transitively. That is
# true for the NDK, not for a host libstdc++, so force them in for host test builds only.
if (NOT ANDROID)
    set(_host_includes
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstdint>"
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstddef>"
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstring>"
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cmath>")
    target_compile_options(ViPERDSP PRIVATE ${_host_includes})
    target_compile_options(ViPERDSP INTERFACE
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstdint>"
        "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstddef>")
endif()

# ---- libjamesdsp (C) -------------------------------------------------------------------
file(GLOB_RECURSE JDSP_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/jamesdsp/jdsp/*.c)
add_library(jamesdsp_lib STATIC ${JDSP_SOURCES} jamesdsp/EELStdOutExtension.c)
set_target_properties(jamesdsp_lib PROPERTIES C_STANDARD 11 C_EXTENSIONS ON POSITION_INDEPENDENT_CODE ON)
target_compile_options(jamesdsp_lib PRIVATE -std=gnu11 -O2 -w)
# libjamesdsp is old C: newer clang turns a few legacy constructs into hard errors by default
if (CMAKE_C_COMPILER_ID MATCHES "Clang")
    target_compile_options(jamesdsp_lib PRIVATE
        -Wno-error=incompatible-function-pointer-types
        -Wno-error=implicit-function-declaration
        -Wno-error=int-conversion
        -Wno-error=implicit-int)
endif()
target_include_directories(jamesdsp_lib PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/jamesdsp/jdsp ${CMAKE_CURRENT_SOURCE_DIR})
if (NOT ANDROID)
    target_link_libraries(jamesdsp_lib PUBLIC m pthread)
endif()

add_library(jamesdsp_core STATIC JamesLocalCore.cpp)
target_include_directories(jamesdsp_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(jamesdsp_core PUBLIC jamesdsp_lib)

add_library(viperlocal_core STATIC ViperLocalCore.cpp)
target_include_directories(viperlocal_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(viperlocal_core PUBLIC ViPERDSP)

if (ANDROID)
    add_library(viperlocal SHARED viper_jni.cpp james_jni.cpp)
    target_link_libraries(viperlocal viperlocal_core jamesdsp_core log)
    target_link_options(viperlocal PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384)
endif()

# Host-only smoke test (cmake -S . -B /tmp/vt -DVIPER_HOST_TEST=ON)
if (VIPER_HOST_TEST)
    add_executable(viper_host_test host_test.cpp)
    target_link_libraries(viper_host_test viperlocal_core jamesdsp_core)
endif()
