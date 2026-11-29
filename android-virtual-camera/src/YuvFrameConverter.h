#pragma once

#include "Common.h"
#include <cstdint>

namespace vcam {

class YuvFrameConverter {
public:
    // Mengonversi DecodedFrame (dengan crop margin codec, scaling, mirror, flip, rotasi)
    // ke buffer YUV tujuan (I420 / NV12 / NV21) sesuai stride target.
    static bool convertToYuvBuffer(
        const DecodedFrame& src,
        uint8_t* dst_y,
        uint8_t* dst_u,
        uint8_t* dst_v,
        int dst_width,
        int dst_height,
        int dst_y_stride,
        int dst_uv_stride,
        PixelFormat dst_format,
        const Config& config
    );

    // Mengonversi DecodedFrame ke buffer RGBA_8888 (misal untuk ANativeWindow_Buffer).
    static bool convertToRgbaBuffer(
        const DecodedFrame& src,
        uint8_t* dst_rgba,
        int dst_width,
        int dst_height,
        int dst_stride_pixels,
        const Config& config
    );

private:
    static void sampleSourceYuv(
        const DecodedFrame& src,
        int sx,
        int sy,
        uint8_t& out_y,
        uint8_t& out_u,
        uint8_t& out_v
    );

    static void mapDestinationToSource(
        int dx,
        int dy,
        int dst_w,
        int dst_h,
        int crop_left,
        int crop_top,
        int crop_w,
        int crop_h,
        const Config& config,
        int& out_sx,
        int& out_sy,
        bool& out_in_bounds
    );
};

}  // namespace vcam
