#include "ball_detector.h"
#include <opencv2/imgproc.hpp>
#include <android/log.h>
#include <cmath>

#define LOG_TAG "BallDetector"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)

HsvBallDetector::HsvBallDetector() = default;

void HsvBallDetector::setHsvRange(float lH, float lS, float lV,
                                   float uH, float uS, float uV) {
    lowerPrimary_ = cv::Scalar(lH, lS, lV);
    upperPrimary_ = cv::Scalar(uH, uS, uV);
}

std::optional<BallCandidate> HsvBallDetector::detect(const cv::Mat& bgr, float expectedRadius) {
    if (bgr.empty()) return std::nullopt;

    // Downsample for speed
    cv::Mat small;
    float scale = 1.f;
    if (bgr.cols > 640) {
        scale = 640.f / bgr.cols;
        cv::resize(bgr, small, cv::Size(), scale, scale, cv::INTER_LINEAR);
    } else {
        small = bgr;
    }

    cv::Mat hsv;
    cv::cvtColor(small, hsv, cv::COLOR_BGR2HSV);

    cv::Mat mask1, mask2, mask;
    cv::inRange(hsv, lowerPrimary_,   upperPrimary_,   mask1);
    cv::inRange(hsv, lowerSecondary_, upperSecondary_, mask2);
    cv::bitwise_or(mask1, mask2, mask);

    // Morphological clean-up
    cv::Mat kernel = cv::getStructuringElement(cv::MORPH_ELLIPSE, cv::Size(5, 5));
    cv::morphologyEx(mask, mask, cv::MORPH_CLOSE, kernel);
    cv::morphologyEx(mask, mask, cv::MORPH_OPEN,  kernel);

    std::vector<std::vector<cv::Point>> contours;
    cv::findContours(mask, contours, cv::RETR_EXTERNAL, cv::CHAIN_APPROX_SIMPLE);

    BallCandidate best;
    bool found = false;

    const float scaledMin = minRadius_ * scale;
    const float scaledMax = maxRadius_ * scale;
    const float scaledExp = expectedRadius * scale;

    for (const auto& c : contours) {
        float area = static_cast<float>(cv::contourArea(c));
        if (area < M_PI * scaledMin * scaledMin) continue;

        cv::Point2f center;
        float radius;
        cv::minEnclosingCircle(c, center, radius);
        if (radius < scaledMin || radius > scaledMax) continue;

        float perimeter = static_cast<float>(cv::arcLength(c, true));
        if (perimeter < 1.f) continue;
        float circularity = 4.f * M_PI * area / (perimeter * perimeter);
        if (circularity < 0.55f) continue;

        float radiusScore = 1.f;
        if (scaledExp > 0.f) {
            float diff = std::abs(radius - scaledExp) / scaledExp;
            radiusScore = std::max(0.f, 1.f - diff);
        }

        float posScore = 1.f;
        if (hasHint_) {
            float dx = center.x / scale - lastHint_.x;
            float dy = center.y / scale - lastHint_.y;
            float dist = std::sqrt(dx * dx + dy * dy);
            posScore = std::max(0.f, 1.f - dist / (bgr.cols * 0.3f));
        }

        float confidence = circularity * 0.5f + radiusScore * 0.3f + posScore * 0.2f;

        if (!found || confidence > best.confidence) {
            best.center     = cv::Point2f(center.x / scale, center.y / scale);
            best.radius     = radius / scale;
            best.confidence = confidence;
            found = true;
        }
    }

    if (!found) return std::nullopt;
    return best;
}
