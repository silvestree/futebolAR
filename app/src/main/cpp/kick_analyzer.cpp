#include "kick_analyzer.h"
#include <cmath>
#include <android/log.h>

#define LOG_TAG "KickAnalyzer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

KickAnalyzer::KickAnalyzer(const GoalCalibrator& calibrator)
    : calibrator_(calibrator) {}

float KickAnalyzer::pxPerFrameToKmh(float pxPerFrame, float fps, float pxPerMeter) const {
    if (fps < 1.f || pxPerMeter < 1.f) return 0.f;
    float metersPerFrame  = pxPerFrame / pxPerMeter;
    float metersPerSecond = metersPerFrame * fps;
    return metersPerSecond * 3.6f;
}

ShotEvent KickAnalyzer::update(cv::Point2f velocity, cv::Point2f ballPos, float fps) {
    float speed = std::sqrt(velocity.x * velocity.x + velocity.y * velocity.y);
    float pxPerMeter = calibrator_.isCalibrated() ? calibrator_.pixelsPerMeter() : 100.f;
    float speedKmh   = pxPerFrameToKmh(speed, fps, pxPerMeter);

    ShotEvent ev;

    switch (state_) {
        case ShotState::IDLE:
            if (speed > KICK_THRESHOLD_PX_FRAME) {
                state_         = ShotState::TRACKING;
                peakSpeedKmh_  = speedKmh;
                sumSpeedKmh_   = speedKmh;
                speedSamples_  = 1;
                idleFrames_    = 0;
                LOGI("IDLE → TRACKING  speed=%.1f km/h", speedKmh);
            }
            break;

        case ShotState::TRACKING: {
            if (speed > KICK_THRESHOLD_PX_FRAME * 0.4f) {
                if (speedKmh > peakSpeedKmh_) peakSpeedKmh_ = speedKmh;
                sumSpeedKmh_  += speedKmh;
                speedSamples_ += 1;
                idleFrames_    = 0;
            } else {
                ++idleFrames_;
            }

            // Check if ball entered goal plane
            if (calibrator_.isCalibrated()) {
                auto goalPt = calibrator_.projectToGoal(ballPos);
                if (goalPt.has_value()) {
                    lastEntryX_ = goalPt->x;
                    lastEntryY_ = goalPt->y;
                    state_      = ShotState::SCORED;
                    LOGI("TRACKING → SCORED  entry=(%.1f,%.1f)", lastEntryX_, lastEntryY_);
                    break;
                }
            }

            if (idleFrames_ > MAX_IDLE_FRAMES) {
                state_ = ShotState::SHOT_DETECTED;
                LOGI("TRACKING → SHOT_DETECTED (missed)  peak=%.1f km/h", peakSpeedKmh_);
            }
            break;
        }

        case ShotState::SHOT_DETECTED:
        case ShotState::SCORED:
            // Caller should call reset() after reading the event
            break;
    }

    ev.state        = state_;
    ev.peakSpeedKmh = peakSpeedKmh_;
    ev.avgSpeedKmh  = speedSamples_ > 0 ? sumSpeedKmh_ / speedSamples_ : 0.f;
    ev.entryX       = lastEntryX_;
    ev.entryY       = lastEntryY_;
    ev.scored       = (state_ == ShotState::SCORED);
    return ev;
}

void KickAnalyzer::reset() {
    state_        = ShotState::IDLE;
    peakSpeedKmh_ = 0.f;
    sumSpeedKmh_  = 0.f;
    speedSamples_ = 0;
    idleFrames_   = 0;
    lastEntryX_   = -1.f;
    lastEntryY_   = -1.f;
}
