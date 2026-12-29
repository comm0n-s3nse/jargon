cmake_minimum_required(VERSION 3.22)
project(kirinki_jni LANGUAGES C CXX)

# Always optimized, whatever the app's build type (the other engines do the same).
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

# Feanor Labs' SDK sits at the repository root, next to whisper.cpp and the others.
set(KIRINKI_ROOT ${CMAKE_CURRENT_LIST_DIR}/../../../../kirinki-sdk)

set(KIRINKI_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(KIRINKI_BUILD_CLI OFF CACHE BOOL "" FORCE)
set(KIRINKI_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(KIRINKI_ENABLE_WERROR OFF CACHE BOOL "" FORCE)

add_subdirectory(${KIRINKI_ROOT}/cpp kirinki-build)

# The SDK compiles its Android build for plain armv8-a and relies on per-function target attributes
# for its half-precision kernels, which NDK 25's clang does not honour for the fp16 intrinsics. Every
# phone that runs our GGUF engines has fp16 and dot-product (the app checks before loading), so the
# object library is compiled for that baseline here, the way the other engines are.
get_target_property(_kirinki_opts kirinki_obj COMPILE_OPTIONS)
if(_kirinki_opts)
  list(TRANSFORM _kirinki_opts REPLACE "^-march=armv8-a$" "-march=armv8.2-a+fp16+dotprod")
  set_target_properties(kirinki_obj PROPERTIES COMPILE_OPTIONS "${_kirinki_opts}")
else()
  target_compile_options(kirinki_obj PRIVATE -march=armv8.2-a+fp16+dotprod)
endif()

add_library(kirinki_jni SHARED kirinki_jni.cpp)
target_include_directories(kirinki_jni PRIVATE ${KIRINKI_ROOT}/cpp/include)
find_library(LOG_LIB log)
target_link_libraries(kirinki_jni kirinki ${LOG_LIB})
target_link_options(kirinki_jni PRIVATE -Wl,--exclude-libs,ALL)
