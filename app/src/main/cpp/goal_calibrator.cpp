#include "goal_calibrator.h"
#include <opencv2/calib3d.hpp>
#include <android/log.h>
#include <cmath>

#define LOG_TAG "GoalCalibrator"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

void GoalCalibrator::setCorners(const std::array<cv::Point2f, 4>& corners) {
    imageCorners_ = corners;

    // Goal plane unit square: TL=(0,1), TR=(1,1), BR=(1,0), BL=(0,0)
    // y=1 is crossbar, y=0 is ground
    std::vector<cv::Point2f> dst = {
        {0.f, 1.f},
        {1.f, 1.f},
        {1.f, 0.f},
        {0.f, 0.f}
    };
    std::vector<cv::Point2f> src(corners.begin(), corners.end());

    H_    = cv::findHomography(src, dst);
    Hinv_ = cv::findHomography(dst, src);

    if (!H_.empty()) {
        calibrated_ = true;
        // Rough px/m: average horizontal distance between TL-TR and BL-BR
        float widthPx1 = cv::norm(corners[1] - corners[0]);
        float widthPx2 = cv::norm(corners[2] - corners[3]);
        pxPerMeter_    = (widthPx1 + widthPx2) * 0.5f / 7.32f;
        LOGI("Goal calibrated. px/m=%.1f", pxPerMeter_);
    }
}

std::optional<cv::Point2f> GoalCalibrator::projectToGoal(cv::Point2f imagePt) const {
    if (!calibrated_) return std::nullopt;

    std::vector<cv::Point2f> src = {imagePt};
    std::vector<cv::Point2f> dst;
    cv::perspectiveTransform(src, dst, H_);

    const auto& p = dst[0];
    // Reject if outside goal plane with some tolerance
    if (p.x < -0.05f || p.x > 1.05f || p.y < -0.05f || p.y > 1.05f)
        return std::nullopt;

    // Return as percentage [0,100]
    return cv::Point2f(p.x * 100.f, p.y * 100.f);
}
