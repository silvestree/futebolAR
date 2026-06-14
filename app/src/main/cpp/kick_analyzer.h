#pragma once
#include <optional>
#include <opencv2/core.hpp>
#include "goal_calibrator.h"

enum class ShotState : int {
    IDLE           = 0,
    TRACKING       = 1,
    SHOT_DETECTED  = 2,
    SCORED         = 3
};

struct ShotEvent {
    float peakSpeedKmh = 0.f;
    float avgSpeedKmh  = 0.f;
    float entryX       = -1.f;   // goal-plane %, -1 if no entry
    float entryY       = -1.f;
    bool  scored       = false;
    ShotState state    = ShotState::IDLE;
};

class KickAnalyzer {
public:
    explicit KickAnalyzer(const GoalCalibrator& calibrator);

    // Call each frame with the ball's velocity (px/frame) and position
    ShotEvent update(cv::Point2f velocity, cv::Point2f ballPos, float fps);

    void reset();

    ShotState state()     const { return state_; }
    float     peakSpeed() const { return peakSpeedKmh_; }

    static constexpr float KICK_THRESHOLD_PX_FRAME = 8.f;   // px/frame
    static constexpr int   MAX_IDLE_FRAMES         = 45;

private:
    const GoalCalibrator& calibrator_;
    ShotState state_        = ShotState::IDLE;
    float peakSpeedKmh_     = 0.f;
    float sumSpeedKmh_      = 0.f;
    int   speedSamples_     = 0;
    int   idleFrames_       = 0;
    float lastEntryX_       = -1.f;
    float lastEntryY_       = -1.f;

    float pxPerFrameToKmh(float pxPerFrame, float fps, float pxPerMeter) const;
};
