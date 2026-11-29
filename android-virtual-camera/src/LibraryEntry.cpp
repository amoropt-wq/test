#include "CameraStreamInjector.h"
#include "Common.h"

#include <thread>

namespace {

__attribute__((constructor))
void onLibraryLoad() {
    LOGI("libvirtualcamera.so dimuat ke proses.");
    // Hindari pekerjaan berat di dalam loader lock dlopen; jalankan di thread terpisah.
    std::thread([]() {
        vcam::CameraStreamInjector::instance().initialize();
    }).detach();
}

__attribute__((destructor))
void onLibraryUnload() {
    LOGI("libvirtualcamera.so dilepas dari proses.");
    vcam::CameraStreamInjector::instance().shutdown();
}

}  // namespace
