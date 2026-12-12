
cmake_minimum_required(VERSION 3.22.1)
project(daze_analysis LANGUAGES C CXX)

get_filename_component(DAZE_NATIVE_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../../core/native"
    ABSOLUTE)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(daze_analysis SHARED
    ${DAZE_NATIVE_DIR}/analyzer/audio_analysis.cpp
    ${DAZE_NATIVE_DIR}/analyzer/tempo_analysis.cpp
    ${DAZE_NATIVE_DIR}/analyzer/resampler.cpp
    ${DAZE_NATIVE_DIR}/analyzer/mel_spectrogram.cpp
    ${DAZE_NATIVE_DIR}/analyzer/vocal_spectrogram.cpp
    jni/analysis_jni.cpp
    jni/mel_jni.cpp
    jni/vocal_jni.cpp
)

target_include_directories(daze_analysis PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${DAZE_NATIVE_DIR}
)

target_compile_options(daze_analysis PRIVATE -O3 -fvisibility=hidden)

find_library(log-lib log)
target_link_libraries(daze_analysis ${log-lib})

target_link_options(daze_analysis PRIVATE "-Wl,-z,max-page-size=16384")

add_library(daze_loopmix SHARED
    ${DAZE_NATIVE_DIR}/loopmix/loop_mix_renderer.cpp
    jni/loopmix_jni.cpp
)
target_include_directories(daze_loopmix PRIVATE
    ${DAZE_NATIVE_DIR}
    ${DAZE_NATIVE_DIR}/third_party
)
target_compile_options(daze_loopmix PRIVATE -O3 -ffast-math -fvisibility=hidden -Wno-unused-parameter)
target_link_options(daze_loopmix PRIVATE "-Wl,-z,max-page-size=16384")

add_library(daze_dsd SHARED dsd/dsd_decimator.cpp)
target_compile_options(daze_dsd PRIVATE -O3 -fno-fast-math -ffp-contract=off -fvisibility=hidden)
target_link_options(daze_dsd PRIVATE "-Wl,-z,max-page-size=16384")

add_library(daze_dst SHARED dsd/dst/decoder.c dsd/dst/jni.cpp)
target_compile_options(daze_dst PRIVATE -O3 -fno-strict-aliasing -fvisibility=hidden)
target_link_options(daze_dst PRIVATE "-Wl,-z,max-page-size=16384")

include(FetchContent)
set(OBOE_DISABLE_CONVERSION ON CACHE BOOL "" FORCE)
FetchContent_Declare(oboe
    URL https://github.com/google/oboe/archive/refs/tags/1.11.0.tar.gz
    URL_HASH SHA256=0ccf2110640a2b4489f1c93a404f2978656b434d8c5dc9cb6258f9cc95c79b15)
FetchContent_MakeAvailable(oboe)

add_library(daze_exclusive SHARED bitperfect/exclusive_output.cpp)
target_compile_options(daze_exclusive PRIVATE -O2 -Wall -Wextra -fvisibility=hidden)
target_link_libraries(daze_exclusive PRIVATE oboe ${log-lib})
target_link_options(daze_exclusive PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,--gc-sections"
    "-Wl,--version-script,${CMAKE_CURRENT_SOURCE_DIR}/bitperfect/exports.map")
set_property(TARGET daze_exclusive APPEND PROPERTY LINK_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/bitperfect/exports.map")

FetchContent_Declare(libusb
    URL https://github.com/libusb/libusb/releases/download/v1.0.27/libusb-1.0.27.tar.bz2
    URL_HASH SHA256=ffaa41d741a8a3bee244ac8e54a72ea05bf2879663c098c82fc5757853441575)
FetchContent_MakeAvailable(libusb)
add_library(daze_libusb STATIC
    ${libusb_SOURCE_DIR}/libusb/core.c
    ${libusb_SOURCE_DIR}/libusb/descriptor.c
    ${libusb_SOURCE_DIR}/libusb/hotplug.c
    ${libusb_SOURCE_DIR}/libusb/io.c
    ${libusb_SOURCE_DIR}/libusb/sync.c
    ${libusb_SOURCE_DIR}/libusb/strerror.c
    ${libusb_SOURCE_DIR}/libusb/os/linux_usbfs.c
    ${libusb_SOURCE_DIR}/libusb/os/events_posix.c
    ${libusb_SOURCE_DIR}/libusb/os/threads_posix.c
    ${libusb_SOURCE_DIR}/libusb/os/linux_netlink.c)
target_include_directories(daze_libusb
    PRIVATE ${libusb_SOURCE_DIR}/android ${libusb_SOURCE_DIR}/libusb/os
    PUBLIC ${libusb_SOURCE_DIR}/libusb)
target_compile_options(daze_libusb PRIVATE -O2 -fvisibility=hidden -pthread -w)
set_target_properties(daze_libusb PROPERTIES POSITION_INDEPENDENT_CODE ON)

add_library(daze_usb SHARED bitperfect/usb_transport.cpp)
target_compile_options(daze_usb PRIVATE -O2 -Wall -Wextra -fvisibility=hidden)
target_link_libraries(daze_usb PRIVATE daze_libusb ${log-lib})
target_link_options(daze_usb PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,--gc-sections"
    "-Wl,--version-script,${CMAKE_CURRENT_SOURCE_DIR}/bitperfect/exports.map")
set_property(TARGET daze_usb APPEND PROPERTY LINK_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/bitperfect/exports.map")

option(BCHORD_BUILD_NATIVE_TESTS "Build Daze native regression tests" OFF)
if(BCHORD_BUILD_NATIVE_TESTS)
    enable_testing()
    add_executable(iso_packet_policy_test tests/iso_packet_policy_test.cpp)
    target_include_directories(iso_packet_policy_test PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_compile_options(iso_packet_policy_test PRIVATE -std=c++17 -Wall -Wextra)
    add_test(NAME iso_packet_policy_test COMMAND iso_packet_policy_test)

    add_executable(usb_stream_test bitperfect/tests/usb_stream_test.cpp)
    target_include_directories(usb_stream_test PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/bitperfect)
    target_compile_options(usb_stream_test PRIVATE -std=c++17 -Wall -Wextra)
    add_test(NAME usb_stream_test COMMAND usb_stream_test)
endif()
