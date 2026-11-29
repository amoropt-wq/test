#include "YuvFrameConverter.h"

#include <algorithm>

namespace vcam {
namespace {

inline uint8_t clampByte(int value) {
    if (value < 0) return 0;
    if (value > 255) return 255;
    return static_cast<uint8_t>(value);
}

void resolveCropRegion(const DecodedFrame& src, int& left, int& top, int& crop_w, int& crop_h) {
    left = std::max(0, std::min(src.width - 1, src.crop_left));
    top = std::max(0, std::min(src.height - 1, src.crop_top));
    const int right = (src.crop_right >= left && src.crop_right < src.width)
                          ? src.crop_right
                          : (src.width - 1);
    const int bottom = (src.crop_bottom >= top && src.crop_bottom < src.height)
                           ? src.crop_bottom
                           : (src.height - 1);
    crop_w = std::max(1, right - left + 1);
    crop_h = std::max(1, bottom - top + 1);
}

}  // namespace

void YuvFrameConverter::sampleSourceYuv(
    const DecodedFrame& src,
    int sx,
    int sy,
    uint8_t& out_y,
    uint8_t& out_u,
    uint8_t& out_v
) {
    sx = std::max(0, std::min(src.width - 1, sx));
    sy = std::max(0, std::min(src.height - 1, sy));

    const int eff_stride = std::max(src.width, src.stride);
    const int eff_slice = std::max(src.height, src.slice_height);
    const size_t y_plane_size = static_cast<size_t>(eff_stride) * static_cast<size_t>(eff_slice);

    const size_t y_idx = static_cast<size_t>(sy) * static_cast<size_t>(eff_stride) +
                         static_cast<size_t>(sx);
    out_y = (y_idx < src.data.size()) ? src.data[y_idx] : 16;

    const int uv_x = sx >> 1;
    const int uv_y = sy >> 1;

    if (src.pixel_format == PixelFormat::I420) {
        const int uv_stride = std::max(1, eff_stride / 2);
        const size_t u_plane_size = static_cast<size_t>(uv_stride) * static_cast<size_t>(eff_slice / 2);
        const size_t u_offset = y_plane_size +
                                static_cast<size_t>(uv_y) * static_cast<size_t>(uv_stride) +
                                static_cast<size_t>(uv_x);
        const size_t v_offset = u_offset + u_plane_size;
        out_u = (u_offset < src.data.size()) ? src.data[u_offset] : 128;
        out_v = (v_offset < src.data.size()) ? src.data[v_offset] : 128;
    } else if (src.pixel_format == PixelFormat::NV12) {
        const size_t uv_offset = y_plane_size +
                                 static_cast<size_t>(uv_y) * static_cast<size_t>(eff_stride) +
                                 static_cast<size_t>(uv_x) * 2;
        if (uv_offset + 1 < src.data.size()) {
            out_u = src.data[uv_offset];
            out_v = src.data[uv_offset + 1];
        } else {
            out_u = 128;
            out_v = 128;
        }
    } else {
        const size_t uv_offset = y_plane_size +
                                 static_cast<size_t>(uv_y) * static_cast<size_t>(eff_stride) +
                                 static_cast<size_t>(uv_x) * 2;
        if (uv_offset + 1 < src.data.size()) {
            out_v = src.data[uv_offset];
            out_u = src.data[uv_offset + 1];
        } else {
            out_u = 128;
            out_v = 128;
        }
    }
}

void YuvFrameConverter::mapDestinationToSource(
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
) {
    out_in_bounds = true;
    float nx = (dst_w > 1) ? (static_cast<float>(dx) / static_cast<float>(dst_w)) : 0.0f;
    float ny = (dst_h > 1) ? (static_cast<float>(dy) / static_cast<float>(dst_h)) : 0.0f;

    if (config.mirror) {
        nx = 1.0f - nx;
    }
    if (config.flip_vertical) {
        ny = 1.0f - ny;
    }

    float rnx = nx;
    float rny = ny;
    int eff_src_w = crop_w;
    int eff_src_h = crop_h;

    switch (config.rotation_deg) {
        case 90:
            rnx = ny;
            rny = 1.0f - nx;
            eff_src_w = crop_h;
            eff_src_h = crop_w;
            break;
        case 180:
            rnx = 1.0f - nx;
            rny = 1.0f - ny;
            break;
        case 270:
            rnx = 1.0f - ny;
            rny = nx;
            eff_src_w = crop_h;
            eff_src_h = crop_w;
            break;
        default:
            break;
    }

    const float src_aspect = static_cast<float>(eff_src_w) / static_cast<float>(std::max(1, eff_src_h));
    const float dst_aspect = static_cast<float>(dst_w) / static_cast<float>(std::max(1, dst_h));

    float mapped_x = rnx;
    float mapped_y = rny;

    if (config.scale_mode == ScaleMode::CROP) {
        if (src_aspect > dst_aspect) {
            const float scale = dst_aspect / src_aspect;
            mapped_x = 0.5f + (rnx - 0.5f) * scale;
        } else {
            const float scale = src_aspect / dst_aspect;
            mapped_y = 0.5f + (rny - 0.5f) * scale;
        }
    } else if (config.scale_mode == ScaleMode::FIT) {
        if (src_aspect > dst_aspect) {
            const float scale = src_aspect / dst_aspect;
            mapped_y = 0.5f + (rny - 0.5f) * scale;
        } else {
            const float scale = dst_aspect / src_aspect;
            mapped_x = 0.5f + (rnx - 0.5f) * scale;
        }
        if (mapped_x < 0.0f || mapped_x >= 1.0f || mapped_y < 0.0f || mapped_y >= 1.0f) {
            out_in_bounds = false;
            out_sx = crop_left;
            out_sy = crop_top;
            return;
        }
    }

    out_sx = crop_left + static_cast<int>(mapped_x * static_cast<float>(crop_w));
    out_sy = crop_top + static_cast<int>(mapped_y * static_cast<float>(crop_h));
    out_sx = std::max(crop_left, std::min(crop_left + crop_w - 1, out_sx));
    out_sy = std::max(crop_top, std::min(crop_top + crop_h - 1, out_sy));
}

bool YuvFrameConverter::convertToYuvBuffer(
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
) {
    if (!dst_y || src.width <= 0 || src.height <= 0 || dst_width <= 0 || dst_height <= 0) {
        return false;
    }

    int crop_left = 0, crop_top = 0, crop_w = src.width, crop_h = src.height;
    resolveCropRegion(src, crop_left, crop_top, crop_w, crop_h);

    for (int dy = 0; dy < dst_height; ++dy) {
        uint8_t* y_row = dst_y + static_cast<size_t>(dy) * static_cast<size_t>(dst_y_stride);
        const bool is_uv_row = (dy & 1) == 0;
        const int uv_dy = dy >> 1;

        for (int dx = 0; dx < dst_width; ++dx) {
            int sx = 0;
            int sy = 0;
            bool in_bounds = true;
            mapDestinationToSource(
                dx, dy, dst_width, dst_height, crop_left, crop_top, crop_w, crop_h, config, sx, sy, in_bounds);

            uint8_t y = 16;
            uint8_t u = 128;
            uint8_t v = 128;
            if (in_bounds) {
                sampleSourceYuv(src, sx, sy, y, u, v);
            }

            y_row[dx] = y;

            if (is_uv_row && (dx & 1) == 0) {
                const int uv_dx = dx >> 1;
                if (dst_format == PixelFormat::I420) {
                    if (dst_u && dst_v) {
                        const size_t idx = static_cast<size_t>(uv_dy) * static_cast<size_t>(dst_uv_stride) +
                                           static_cast<size_t>(uv_dx);
                        dst_u[idx] = u;
                        dst_v[idx] = v;
                    }
                } else if (dst_format == PixelFormat::NV12) {
                    if (dst_u) {
                        const size_t idx = static_cast<size_t>(uv_dy) * static_cast<size_t>(dst_uv_stride) +
                                           static_cast<size_t>(uv_dx) * 2;
                        dst_u[idx] = u;
                        dst_u[idx + 1] = v;
                    }
                } else if (dst_format == PixelFormat::NV21) {
                    if (dst_u) {
                        const size_t idx = static_cast<size_t>(uv_dy) * static_cast<size_t>(dst_uv_stride) +
                                           static_cast<size_t>(uv_dx) * 2;
                        dst_u[idx] = v;
                        dst_u[idx + 1] = u;
                    }
                }
            }
        }
    }

    return true;
}

bool YuvFrameConverter::convertToRgbaBuffer(
    const DecodedFrame& src,
    uint8_t* dst_rgba,
    int dst_width,
    int dst_height,
    int dst_stride_pixels,
    const Config& config
) {
    if (!dst_rgba || src.width <= 0 || src.height <= 0 || dst_width <= 0 || dst_height <= 0) {
        return false;
    }

    int crop_left = 0, crop_top = 0, crop_w = src.width, crop_h = src.height;
    resolveCropRegion(src, crop_left, crop_top, crop_w, crop_h);

    for (int dy = 0; dy < dst_height; ++dy) {
        uint8_t* row = dst_rgba + static_cast<size_t>(dy) * static_cast<size_t>(dst_stride_pixels) * 4;
        for (int dx = 0; dx < dst_width; ++dx) {
            int sx = 0;
            int sy = 0;
            bool in_bounds = true;
            mapDestinationToSource(
                dx, dy, dst_width, dst_height, crop_left, crop_top, crop_w, crop_h, config, sx, sy, in_bounds);

            if (!in_bounds) {
                row[dx * 4 + 0] = 0;
                row[dx * 4 + 1] = 0;
                row[dx * 4 + 2] = 0;
                row[dx * 4 + 3] = 255;
                continue;
            }

            uint8_t y = 16;
            uint8_t u = 128;
            uint8_t v = 128;
            sampleSourceYuv(src, sx, sy, y, u, v);

            const int c = static_cast<int>(y) - 16;
            const int d = static_cast<int>(u) - 128;
            const int e = static_cast<int>(v) - 128;

            const int r = (298 * c + 409 * e + 128) >> 8;
            const int g = (298 * c - 100 * d - 208 * e + 128) >> 8;
            const int b = (298 * c + 516 * d + 128) >> 8;

            row[dx * 4 + 0] = clampByte(r);
            row[dx * 4 + 1] = clampByte(g);
            row[dx * 4 + 2] = clampByte(b);
            row[dx * 4 + 3] = 255;
        }
    }

    return true;
}

}  // namespace vcam
