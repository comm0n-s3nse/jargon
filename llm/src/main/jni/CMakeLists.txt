cmake_minimum_required(VERSION 3.22)
project(llm_jni LANGUAGES C CXX)

# Always optimized, whatever the app's build type: ggml at -O0 is unusable.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

# llama.cpp (with its own ggml) sits at the repository root, next to the speech engines.
set(LLAMA_ROOT ${CMAKE_CURRENT_LIST_DIR}/../../../../llama.cpp)

# Static everything, so this ggml lives inside libllm_jni.so and cannot be confused with the
# ggml versions inside the speech engines' libraries.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
# ggml's repacking rewrites the 4-bit weights into a faster layout at load: 1.7x quicker translations
# on a OnePlus 15. The copy it makes is why the model is read, not mapped (see llm_jni.cpp). Set
# explicitly: a value once forced into CMake's cache would otherwise stay.
set(GGML_CPU_REPACK ON CACHE BOOL "" FORCE)
# The same instruction set as the speech engines: on essentially every 64-bit phone since 2019.
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)

add_subdirectory(${LLAMA_ROOT} llama-build)

add_library(llm_jni SHARED llm_jni.cpp)
target_include_directories(llm_jni PRIVATE ${LLAMA_ROOT}/include ${LLAMA_ROOT}/ggml/include)
find_library(LOG_LIB log)
target_link_libraries(llm_jni llama ${LOG_LIB})
# keep ggml's symbols private to this library
target_link_options(llm_jni PRIVATE -Wl,--exclude-libs,ALL)
