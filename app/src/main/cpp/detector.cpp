#include <jni.h>
#include <opencv2/opencv.hpp>
#include <vector>
#include <algorithm>

using namespace cv;

static Mat hud;
static std::vector<Rect> uiRects;

struct Track { Rect r; int misses = 0, hits = 1; };
static std::vector<Track> tracks;

static void buildHud(int w, int h) {
    hud = Mat::zeros(h, w, CV_8U);
    hud.setTo(255);
    hud(Rect(0, 0, w, (int)(h * 0.07))).setTo(0);
    hud(Rect(0, (int)(h * 0.78), w, h - (int)(h * 0.78))).setTo(0);
    hud(Rect(0, 0, (int)(w * 0.26), (int)(h * 0.42))).setTo(0);
    hud(Rect((int)(w * 0.74), (int)(h * 0.55), w - (int)(w * 0.74), h)).setTo(0);
}

extern "C" JNIEXPORT void JNICALL
Java_ai_venice_bsaim_NativeDetector_init(JNIEnv *, jclass, jint w, jint h) { buildHud(w, h); }

extern "C" JNIEXPORT void JNICALL
Java_ai_venice_bsaim_NativeDetector_setUiRect(JNIEnv *, jclass, jint x, jint y, jint w, jint h) {
    uiRects.clear();
    if (w > 0 && h > 0) uiRects.emplace_back(x, y, w, h);
}

extern "C" JNIEXPORT void JNICALL
Java_ai_venice_bsaim_NativeDetector_clearUiRect(JNIEnv *, jclass) { uiRects.clear(); }

static float iou(const Rect &a, const Rect &b) {
    Rect i = a & b;
    if (i.area() <= 0) return 0.f;
    return i.area() / (float)(a.area() + b.area() - i.area());
}

extern "C" JNIEXPORT jint JNICALL
Java_ai_venice_bsaim_NativeDetector_detect(JNIEnv *env, jclass, jlong addr, jfloatArray out) {
    Mat &rgba = *(Mat *)addr;
    int w = rgba.cols, h = rgba.rows;
    if (hud.empty()) buildHud(w, h);

    Mat rgb, hsv, red, m1, m2;
    cvtColor(rgba, rgb, COLOR_RGBA2RGB);
    cvtColor(rgb, hsv, COLOR_RGB2HSV);

    inRange(hsv, Scalar(0, 95, 80), Scalar(12, 255, 255), m1);
    inRange(hsv, Scalar(168, 95, 80), Scalar(180, 255, 255), m2);
    bitwise_or(m1, m2, red);
    bitwise_and(red, hud, red);

    std::vector<Mat> ch;
    split(rgb, ch);
    Mat g1 = ch[1] > 150, g2 = ch[0] < 110, g3 = ch[2] < 110, gm, ng;
    bitwise_and(g1, g2, gm);
    bitwise_and(gm, g3, gm);
    bitwise_not(gm, ng);
    bitwise_and(red, ng, red);

    for (auto &r : uiRects) {
        Rect c = r & Rect(0, 0, w, h);
        if (c.area() > 0) red(c).setTo(0);
    }

    morphologyEx(red, red, MORPH_CLOSE, getStructuringElement(MORPH_RECT, {5, 9}));

    std::vector<std::vector<Point>> cnts;
    findContours(red, cnts, RETR_EXTERNAL, CHAIN_APPROX_SIMPLE);

    std::vector<Rect> raw;
    for (auto &c : cnts) {
        Rect r = boundingRect(c);
        double area = contourArea(c);
        if (r.y < h * 0.07 || r.y + r.height > h * 0.80) continue;
        if (r.height < 26 || r.height > 320) continue;
        if (r.width < 8 || r.width > 240) continue;
        float asp = r.width / (float)r.height;
        if (asp < 0.20f || asp > 0.95f) continue;
        if (area < 220) continue;
        float fill = (float)area / (float)(r.width * r.height);
        if (fill < 0.08f || fill > 0.92f) continue;
        int cx = r.x + r.width / 2;
        if (cx < 30 || cx > w - 30) continue;
        raw.push_back(r);
    }

    for (auto &t : tracks) t.misses++;
    for (auto &b : raw) {
        int bi = -1;
        float best = 0.25f;
        for (size_t i = 0; i < tracks.size(); i++) {
            float v = iou(b, tracks[i].r);
            if (v > best) { best = v; bi = (int)i; }
        }
        if (bi >= 0) { tracks[bi].r = b; tracks[bi].misses = 0; tracks[bi].hits++; }
        else tracks.push_back({b, 0, 1});
    }
    tracks.erase(std::remove_if(tracks.begin(), tracks.end(),
        [](const Track &t) { return t.misses > 5; }), tracks.end());

    std::vector<Rect> confirmed;
    for (auto &t : tracks) if (t.hits >= 2) confirmed.push_back(t.r);

    int n = (int)std::min((size_t)confirmed.size(), (size_t)24);
    std::vector<float> buf(n * 5);
    for (int i = 0; i < n; i++) {
        buf[i * 5 + 0] = confirmed[i].x + confirmed[i].width / 2.f;
        buf[i * 5 + 1] = confirmed[i].y + confirmed[i].height * 0.18f;
        buf[i * 5 + 2] = (float)confirmed[i].width;
        buf[i * 5 + 3] = (float)confirmed[i].height;
        buf[i * 5 + 4] = (float)confirmed[i].y;
    }
    if (n > 0) env->SetFloatArrayRegion(out, 0, n * 5, buf.data());
    return n;
}
