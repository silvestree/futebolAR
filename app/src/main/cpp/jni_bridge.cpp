#include <jni.h>
#include <string>
#include <memory>
#include <algorithm>
#include <vector>
#include <cmath>
#include <android/log.h>
#include <opencv2/core.hpp>
#include <opencv2/imgproc.hpp>

#include "ball_detector.h"
#include "kalman_tracker.h"
#include "goal_calibrator.h"
#include "kick_analyzer.h"

#define LOG_TAG "JniBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Global native state (single background thread — no mutex needed)
static std::unique_ptr<HsvBallDetector> g_detector;
static std::unique_ptr<KalmanTracker>   g_tracker;
static std::unique_ptr<GoalCalibrator>  g_calibrator;
static std::unique_ptr<KickAnalyzer>    g_analyzer;
static float                            g_expectedBallRadius = 0.f;

// ─── Shared helper: YUV_420_888 (NV12) → BGR ────────────────────────────────

static cv::Mat yuvToBgr(const jbyte* yData, jsize yLen,
                         const jbyte* uvData, jsize uvLen,
                         int width, int height)
{
    int yuvH  = height + height / 2;
    cv::Mat yuv(yuvH, width, CV_8UC1);
    std::memcpy(yuv.data, yData,
                static_cast<size_t>(std::min((int)yLen, width * height)));
    int uvExpected = (width * height) / 2;
    std::memcpy(yuv.data + width * height, uvData,
                static_cast<size_t>(std::min((int)uvLen, uvExpected)));
    cv::Mat bgr;
    cv::cvtColor(yuv, bgr, cv::COLOR_YUV2BGR_NV12);
    return bgr;
}

// ─── nativeInit ─────────────────────────────────────────────────────────────

extern "C" JNIEXPORT void JNICALL
Java_com_futar_processing_NativeProcessor_nativeInit(JNIEnv*, jobject) {
    g_calibrator = std::make_unique<GoalCalibrator>();
    g_detector   = std::make_unique<HsvBallDetector>();
    g_tracker    = std::make_unique<KalmanTracker>();
    g_analyzer   = std::make_unique<KickAnalyzer>(*g_calibrator);
    LOGI("Native pipeline initialized");
}

// ─── nativeProcessFrame ─────────────────────────────────────────────────────

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_futar_processing_NativeProcessor_nativeProcessFrame(
        JNIEnv* env, jobject,
        jbyteArray jYPlane, jbyteArray jUVPlane,
        jint width, jint height, jfloat fps)
{
    if (!g_detector || !g_tracker || !g_calibrator || !g_analyzer) {
        return env->NewFloatArray(12);
    }

    jbyte* yData  = env->GetByteArrayElements(jYPlane,  nullptr);
    jbyte* uvData = env->GetByteArrayElements(jUVPlane, nullptr);
    jsize  yLen   = env->GetArrayLength(jYPlane);
    jsize  uvLen  = env->GetArrayLength(jUVPlane);

    cv::Mat bgr = yuvToBgr(yData, yLen, uvData, uvLen, width, height);

    env->ReleaseByteArrayElements(jYPlane,  yData,  JNI_ABORT);
    env->ReleaseByteArrayElements(jUVPlane, uvData, JNI_ABORT);

    // Detection (pass calibrated expected radius)
    auto candidate = g_detector->detect(bgr, g_expectedBallRadius);

    cv::Point2f ballPos(0.f, 0.f);
    cv::Point2f velocity(0.f, 0.f);
    bool  ballDetected    = false;
    float ballRadius      = 0.f;
    float ballConfidence  = 0.f;

    if (candidate.has_value()) {
        ballPos        = g_tracker->update(candidate->center);
        velocity       = g_tracker->velocity();
        ballDetected   = true;
        ballRadius     = candidate->radius;
        ballConfidence = candidate->confidence;
        g_detector->hint(ballPos);
    } else {
        g_tracker->predict();
        if (g_tracker->isActive()) {
            velocity = g_tracker->velocity();
        }
    }

    ShotEvent ev = g_analyzer->update(velocity, ballPos, fps);

    // Float array layout (12 header fields + trajectory):
    //  [0]  ballDetected   [1]  ballX        [2]  ballY
    //  [3]  velX           [4]  velY
    //  [5]  entryX         [6]  entryY       [7]  speedKmh
    //  [8]  shotState      [9]  ballRadius   [10] ballConfidence
    //  [11] trajLen        [12+] pairs (x,y)
    const auto& traj   = g_tracker->trajectory();
    int trajLen        = static_cast<int>(std::min(traj.size(), size_t(40)));
    int resultSize     = 12 + trajLen * 2;
    jfloatArray result = env->NewFloatArray(resultSize);
    std::vector<float> buf(resultSize, 0.f);

    buf[0]  = ballDetected ? 1.f : 0.f;
    buf[1]  = ballPos.x;
    buf[2]  = ballPos.y;
    buf[3]  = velocity.x;
    buf[4]  = velocity.y;
    buf[5]  = ev.entryX;
    buf[6]  = ev.entryY;
    buf[7]  = ev.peakSpeedKmh;
    buf[8]  = static_cast<float>(ev.state);
    buf[9]  = ballRadius;
    buf[10] = ballConfidence;
    buf[11] = static_cast<float>(trajLen);

    for (int i = 0; i < trajLen; ++i) {
        int offset = static_cast<int>(traj.size()) - trajLen + i;
        buf[12 + i * 2]     = traj[offset].x;
        buf[12 + i * 2 + 1] = traj[offset].y;
    }

    env->SetFloatArrayRegion(result, 0, resultSize, buf.data());
    return result;
}

// ─── nativeSetGoalCorners ───────────────────────────────────────────────────

extern "C" JNIEXPORT void JNICALL
Java_com_futar_processing_NativeProcessor_nativeSetGoalCorners(
        JNIEnv* env, jobject, jfloatArray jCorners)
{
    if (!g_calibrator) return;
    jsize len = env->GetArrayLength(jCorners);
    if (len < 8) return;
    jfloat* data = env->GetFloatArrayElements(jCorners, nullptr);
    std::array<cv::Point2f, 4> corners = {{
        {data[0], data[1]},
        {data[2], data[3]},
        {data[4], data[5]},
        {data[6], data[7]}
    }};
    env->ReleaseFloatArrayElements(jCorners, data, JNI_ABORT);
    g_calibrator->setCorners(corners);
}

// ─── nativeGetHomography ────────────────────────────────────────────────────

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_futar_processing_NativeProcessor_nativeGetHomography(JNIEnv* env, jobject)
{
    jdoubleArray result = env->NewDoubleArray(9);
    if (!g_calibrator || !g_calibrator->isCalibrated()) return result;
    const cv::Mat& H = g_calibrator->homography();
    std::vector<double> flat(9);
    for (int i = 0; i < 3; ++i)
        for (int j = 0; j < 3; ++j)
            flat[i * 3 + j] = H.at<double>(i, j);
    env->SetDoubleArrayRegion(result, 0, 9, flat.data());
    return result;
}

// ─── nativeResetShot ────────────────────────────────────────────────────────

extern "C" JNIEXPORT void JNICALL
Java_com_futar_processing_NativeProcessor_nativeResetShot(JNIEnv*, jobject)
{
    if (g_analyzer) g_analyzer->reset();
    if (g_tracker)  g_tracker->reset();
}

// ─── nativeSetBallHsvRange ──────────────────────────────────────────────────

extern "C" JNIEXPORT void JNICALL
Java_com_futar_processing_NativeProcessor_nativeSetBallHsvRange(
        JNIEnv* env, jobject, jfloatArray jRange)
{
    if (!g_detector) return;
    jsize len = env->GetArrayLength(jRange);
    if (len < 6) return;
    jfloat* data = env->GetFloatArrayElements(jRange, nullptr);
    g_detector->setHsvRange(data[0], data[1], data[2], data[3], data[4], data[5]);
    env->ReleaseFloatArrayElements(jRange, data, JNI_ABORT);
}

// ─── nativeSampleBallAtPoint ────────────────────────────────────────────────
//
// Converts the given YUV frame to HSV, samples all pixels inside a circle of
// radius [sampleRadius] centred at [cx,cy], computes per-channel percentile
// bounds, adds tolerance, applies the result to g_detector, and returns the
// 6-element HSV range as a FloatArray.

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_futar_processing_NativeProcessor_nativeSampleBallAtPoint(
        JNIEnv* env, jobject,
        jbyteArray jYPlane, jbyteArray jUVPlane,
        jint width, jint height,
        jfloat cx, jfloat cy, jfloat sampleRadius)
{
    jfloatArray result = env->NewFloatArray(6);
    float defaultRange[6] = {0, 0, 160, 179, 80, 255};  // fallback: white ball
    env->SetFloatArrayRegion(result, 0, 6, defaultRange);

    jbyte* yData  = env->GetByteArrayElements(jYPlane,  nullptr);
    jbyte* uvData = env->GetByteArrayElements(jUVPlane, nullptr);
    jsize  yLen   = env->GetArrayLength(jYPlane);
    jsize  uvLen  = env->GetArrayLength(jUVPlane);

    cv::Mat bgr = yuvToBgr(yData, yLen, uvData, uvLen, width, height);

    env->ReleaseByteArrayElements(jYPlane,  yData,  JNI_ABORT);
    env->ReleaseByteArrayElements(jUVPlane, uvData, JNI_ABORT);

    if (bgr.empty()) return result;

    cv::Mat hsv;
    cv::cvtColor(bgr, hsv, cv::COLOR_BGR2HSV);

    // Collect H, S, V values from pixels inside the circle
    std::vector<float> hVals, sVals, vVals;
    int x0 = std::max(0, (int)(cx - sampleRadius));
    int x1 = std::min(width  - 1, (int)(cx + sampleRadius));
    int y0 = std::max(0, (int)(cy - sampleRadius));
    int y1 = std::min(height - 1, (int)(cy + sampleRadius));

    float r2 = sampleRadius * sampleRadius;
    for (int row = y0; row <= y1; ++row) {
        for (int col = x0; col <= x1; ++col) {
            float dx = col - cx, dy = row - cy;
            if (dx * dx + dy * dy > r2) continue;
            const cv::Vec3b& p = hsv.at<cv::Vec3b>(row, col);
            hVals.push_back(p[0]);
            sVals.push_back(p[1]);
            vVals.push_back(p[2]);
        }
    }

    if (hVals.empty()) return result;

    // Sort each channel for percentile extraction
    std::sort(hVals.begin(), hVals.end());
    std::sort(sVals.begin(), sVals.end());
    std::sort(vVals.begin(), vVals.end());

    auto pct = [](const std::vector<float>& v, float p) -> float {
        int idx = static_cast<int>(p * (v.size() - 1));
        return v[std::max(0, std::min(idx, (int)v.size() - 1))];
    };

    // Use 10th–90th percentile + tolerance margins
    constexpr float HTOL = 10.f, STOL = 30.f, VTOL = 30.f;
    float lH = std::max(0.f,   pct(hVals, 0.10f) - HTOL);
    float uH = std::min(179.f, pct(hVals, 0.90f) + HTOL);
    float lS = std::max(0.f,   pct(sVals, 0.10f) - STOL);
    float uS = std::min(255.f, pct(sVals, 0.90f) + STOL);
    float lV = std::max(0.f,   pct(vVals, 0.10f) - VTOL);
    float uV = std::min(255.f, pct(vVals, 0.90f) + VTOL);

    LOGI("Ball sample: H[%.0f-%.0f] S[%.0f-%.0f] V[%.0f-%.0f]  n=%zu",
         lH, uH, lS, uS, lV, uV, hVals.size());

    // Apply to detector and store expected radius
    if (g_detector) {
        g_detector->setHsvRange(lH, lS, lV, uH, uS, uV);
    }
    g_expectedBallRadius = sampleRadius;

    float range[6] = {lH, lS, lV, uH, uS, uV};
    env->SetFloatArrayRegion(result, 0, 6, range);
    return result;
}
