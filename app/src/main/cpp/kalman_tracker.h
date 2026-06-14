#pragma once
#include <deque>
#include <optional>
#include <opencv2/video/tracking.hpp>
#include <opencv2/core.hpp>

class KalmanTracker {
public:
    KalmanTracker();

    // Feed a detected position; returns filtered position
    cv::Point2f update(cv::Point2f measured);

    // Predict when no detection is available
    cv::Point2f predict();

    void reset();

    bool isActive()       const { return active_; }
    int  missingFrames()  const { return missingFrames_; }
    cv::Point2f velocity() const;

    const std::deque<cv::Point2f>& trajectory() const { return trajectory_; }

    static constexpr int MAX_MISSING  = 8;
    static constexpr int MAX_TRAJ_LEN = 120;

private:
    cv::KalmanFilter kf_;
    bool active_        = false;
    int  missingFrames_ = 0;
    std::deque<cv::Point2f> trajectory_;

    void initKalman();
    void pushTraj(cv::Point2f pt);
};
