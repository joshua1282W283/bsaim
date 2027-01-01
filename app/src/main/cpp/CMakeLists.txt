cmake_minimum_required(VERSION 3.22.1)
project(bsaim)
set(CMAKE_CXX_STANDARD 17)

find_package(opencv REQUIRED CONFIG)

add_library(detector SHARED detector.cpp)
target_link_libraries(detector opencv::opencv log)
