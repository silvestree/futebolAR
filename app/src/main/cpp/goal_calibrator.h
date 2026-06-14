#pragma once
#include <array>
#include <optional>
#include <opencv2/core.hpp>

class GoalCalibrator {
public:
    // corners: [TL, TR, BR, BL] in image pixel coordinates
    void setCorners(const std::array<cv::Point2f, 4>& corners);

    bool isCalibrated() const { return calibrated_; }

    // Project an image point into normalized goal plane [0,1]×[0,1]
    std::optional<cv::Point2f> projectToGoal(cv::Point2f imagePt) const;

    const cv::Mat& homography()  const { return H_; }
    const cv::Mat& homographyInv() const { return Hinv_; }

    // Pixels per meter estimate (rough, based on known goal width 7.32m)
    float pixelsPerMeter() const { return pxPerMeter_; }

private:
    cv::Mat H_;      // image → goal plane
    cv::Mat Hinv_;   // goal plane → image
    bool calibrated_ = false;
    float pxPerMeter_ = 0.f;

    std::array<cv::Point2f, 4> imageCorners_{};
};
