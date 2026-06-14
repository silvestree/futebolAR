#pragma once
#include <optional>
#include <opencv2/core.hpp>

struct BallCandidate {
    cv::Point2f center;
    float radius     = 0.f;
    float confidence = 0.f;
};

class BallDetector {
public:
    virtual std::optional<BallCandidate> detect(const cv::Mat& bgr, float expectedRadius = 0.f) = 0;
    virtual void hint(cv::Point2f /*lastPos*/) {}
    virtual ~BallDetector() = default;
};

class HsvBallDetector : public BallDetector {
public:
    HsvBallDetector();

    std::optional<BallCandidate> detect(const cv::Mat& bgr, float expectedRadius = 0.f) override;
    void hint(cv::Point2f lastPos) override { lastHint_ = lastPos; hasHint_ = true; }

    void setHsvRange(float lH, float lS, float lV, float uH, float uS, float uV);

private:
    // Primary range: white/light ball (H=0-179, S=0-50, V=180-255)
    cv::Scalar lowerPrimary_  {0,   0,   180};
    cv::Scalar upperPrimary_  {179, 50,  255};
    // Secondary range: yellow ball (H=20-35, S=100-255, V=100-255)
    cv::Scalar lowerSecondary_{20,  100, 100};
    cv::Scalar upperSecondary_{35,  255, 255};

    float minRadius_ = 8.f;
    float maxRadius_ = 80.f;

    cv::Point2f lastHint_;
    bool hasHint_ = false;
};
