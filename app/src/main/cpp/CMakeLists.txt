cmake_minimum_required(VERSION 3.22.1)
project(sophiebrain LANGUAGES C CXX)
set(CMAKE_CXX_STANDARD 17)
include(FetchContent)
# Optimize inference even in installable debug APKs.
add_compile_options(-O3)
set(CMAKE_C_FLAGS_DEBUG "-O3 -g" CACHE STRING "" FORCE)
set(CMAKE_CXX_FLAGS_DEBUG "-O3 -g" CACHE STRING "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
FetchContent_Declare(llama_cpp
 GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
 GIT_TAG b5046
 GIT_SHALLOW TRUE)
FetchContent_MakeAvailable(llama_cpp)
add_library(sophiebrain SHARED sophiebrain.cpp)
target_link_libraries(sophiebrain PRIVATE llama log)
