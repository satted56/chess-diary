cmake_minimum_required(VERSION 3.22.1)
project(stockfish_jni CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Official Stockfish sources, pinned to sf_17.1 (see download_stockfish.sh).
# We do not modify search/evaluation code; main.cpp only has main() renamed to stockfish_main().
set(SF_DIR ${CMAKE_CURRENT_SOURCE_DIR}/stockfish)

set(SF_SRCS
    ${SF_DIR}/benchmark.cpp
    ${SF_DIR}/bitboard.cpp
    ${SF_DIR}/engine.cpp
    ${SF_DIR}/evaluate.cpp
    ${SF_DIR}/main.cpp
    ${SF_DIR}/memory.cpp
    ${SF_DIR}/misc.cpp
    ${SF_DIR}/movegen.cpp
    ${SF_DIR}/movepick.cpp
    ${SF_DIR}/position.cpp
    ${SF_DIR}/score.cpp
    ${SF_DIR}/search.cpp
    ${SF_DIR}/thread.cpp
    ${SF_DIR}/timeman.cpp
    ${SF_DIR}/tt.cpp
    ${SF_DIR}/tune.cpp
    ${SF_DIR}/uci.cpp
    ${SF_DIR}/ucioption.cpp
    ${SF_DIR}/syzygy/tbprobe.cpp
    ${SF_DIR}/nnue/nnue_accumulator.cpp
    ${SF_DIR}/nnue/nnue_misc.cpp
    ${SF_DIR}/nnue/network.cpp
    ${SF_DIR}/nnue/features/half_ka_v2_hm.cpp
)

add_library(stockfish_jni SHARED
    stockfish_jni.cpp
    ${SF_SRCS}
)

target_include_directories(stockfish_jni PRIVATE ${SF_DIR})

# Mirrors Stockfish's Makefile (CXXFLAGS base + optimize=yes + debug=no + bits=64).
target_compile_definitions(stockfish_jni PRIVATE
    NDEBUG
    NNUE_EMBEDDING_OFF
    IS_64BIT
    USE_PTHREADS
)

target_compile_options(stockfish_jni PRIVATE
    -O3
    -funroll-loops
    -std=c++17
    -fno-exceptions
    -Wall
    -Wcast-qual
    -Wextra
    -Wno-unused-parameter
    -Wno-unused-function
)

# Architecture flags mirroring ARCH=armv8 and ARCH=x86-64-sse41-popcnt.
if(ANDROID_ABI STREQUAL "arm64-v8a")
    # armv8: prefetch=yes, popcnt=yes, neon=yes, arm_version=8
    target_compile_definitions(stockfish_jni PRIVATE
        USE_POPCNT
        USE_NEON=8
    )
    target_compile_options(stockfish_jni PRIVATE
        -march=armv8-a
        -m64
    )
elseif(ANDROID_ABI STREQUAL "x86_64")
    # x86-64-sse41-popcnt: sse, sse2, ssse3, sse41, popcnt
    target_compile_definitions(stockfish_jni PRIVATE
        USE_SSE2
        USE_SSSE3
        USE_SSE41
        USE_POPCNT
    )
    target_compile_options(stockfish_jni PRIVATE
        -msse2
        -mssse3
        -msse4.1
        -mpopcnt
        -m64
    )
endif()

# 16 KB page-size alignment (Android 15+ / Play requirement).
target_link_options(stockfish_jni PRIVATE
    -Wl,-z,max-page-size=16384
)

find_library(log-lib log)
target_link_libraries(stockfish_jni ${log-lib})
