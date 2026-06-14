#include "kalman_tracker.h"

KalmanTracker::KalmanTracker() {
    initKalman();
}

void KalmanTracker::initKalman() {
    // 4-state [x, y, vx, vy], 2-measurement [x, y]
    kf_.init(4, 2, 0, CV_32F);

    // Constant velocity transition
    kf_.transitionMatrix = (cv::Mat_<float>(4, 4)
        << 1, 0, 1, 0,
           0, 1, 0, 1,
           0, 0, 1, 0,
           0, 0, 0, 1);

    kf_.measurementMatrix = (cv::Mat_<float>(2, 4)
        << 1, 0, 0, 0,
           0, 1, 0, 0);

    cv::setIdentity(kf_.processNoiseCov,     cv::Scalar(1e-2));
    cv::setIdentity(kf_.measurementNoiseCov, cv::Scalar(1e-1));
    cv::setIdentity(kf_.errorCovPost,        cv::Scalar(1.0));
}

cv::Point2f KalmanTracker::update(cv::Point2f measured) {
    if (!active_) {
        kf_.statePre.at<float>(0) = measured.x;
        kf_.statePre.at<float>(1) = measured.y;
        kf_.statePre.at<float>(2) = 0.f;
        kf_.statePre.at<float>(3) = 0.f;
        kf_.statePost = kf_.statePre.clone();
        active_ = true;
    }

    missingFrames_ = 0;

    kf_.predict();
    cv::Mat measurement = (cv::Mat_<float>(2, 1) << measured.x, measured.y);
    cv::Mat corrected   = kf_.correct(measurement);

    cv::Point2f pt(corrected.at<float>(0), corrected.at<float>(1));
    pushTraj(pt);
    return pt;
}

cv::Point2f KalmanTracker::predict() {
    if (!active_) return {};
    ++missingFrames_;
    if (missingFrames_ > MAX_MISSING) {
        reset();
        return {};
    }
    cv::Mat pred = kf_.predict();
    cv::Point2f pt(pred.at<float>(0), pred.at<float>(1));
    pushTraj(pt);
    return pt;
}

void KalmanTracker::reset() {
    initKalman();
    active_        = false;
    missingFrames_ = 0;
    trajectory_.clear();
}

cv::Point2f KalmanTracker::velocity() const {
    return cv::Point2f(
        kf_.statePost.at<float>(2),
        kf_.statePost.at<float>(3)
    );
}

void KalmanTracker::pushTraj(cv::Point2f pt) {
    trajectory_.push_back(pt);
    while (static_cast<int>(trajectory_.size()) > MAX_TRAJ_LEN)
        trajectory_.pop_front();
}
