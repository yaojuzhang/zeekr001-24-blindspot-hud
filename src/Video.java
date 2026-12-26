package com.zeekrview.parked;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.TextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Opaque TextureView + EGL14 renderer (no translucent SurfaceView layer), with optional HUD mirror output. */
final class Video extends TextureView implements TextureView.SurfaceTextureListener {
    private static final int N = 2;
    private static final long MAX_FRAME_AGE_MS = 500;
    private static final float[] FULL_CROP = {0f, 0f, 1f, 1f};
    // Mirror blind-spot video feed horizontally in UV space so overlay boxes and text labels stay un-mirrored.
    private static final String VERTEX = """
        attribute vec2 point;
        uniform vec4 crop;
        varying vec2 pos;
        void main() {
            vec2 uv = vec2(point.x * .5 + .5, .5 - point.y * .5);
            vec2 cropped = mix(crop.xy, crop.zw, uv);
            pos = vec2(1. - cropped.x, cropped.y) * 2. - 1.;
            gl_Position = vec4(point, 0., 1.);
        }
        """;
    private static final String FRAGMENT = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        uniform samplerExternalOES camera;
        uniform mat4 textureTransform;
        uniform vec3 angles;
        uniform vec2 frameSize;
        uniform float panelAspect;
        uniform float aperture;
        uniform float mirror;
        uniform int tile;
        uniform int fillMap;
        uniform int fish;
        uniform vec3 framing;
        varying vec2 pos;
        void main() {
            vec2 uv;
            vec2 point = vec2(pos.x * mirror, pos.y);
            if (fish == 0) {
                float cameraAspect = frameSize.x / max(1., frameSize.y);
                vec2 fitCrop = vec2(min(1., panelAspect / cameraAspect), min(1., cameraAspect / panelAspect));
                uv = .5 + .5 * point * fitCrop;
            } else {
                vec3 a = cos(angles), b = sin(angles);
                float span = abs(a.x*b.y*b.z + b.x*a.z) + abs(a.x*b.y*a.z - b.x*b.z) / panelAspect;
                span *= max(1.,framing.z + max(abs(framing.x),abs(framing.y)));
                float fit = .9995 * a.x * a.y / max(span,.000001);
                vec2 focus = framing.xy * vec2(mirror,1.);
                vec2 ray = (point * framing.z + focus) * vec2(1., 1. / panelAspect) * (fillMap == 1 ? min(aperture,fit) : aperture);
                vec2 rolled = vec2(a.z * ray.x - b.z * ray.y, b.z * ray.x + a.z * ray.y);
                float y = a.y * rolled.y + b.y;
                float z = -b.y * rolled.y + a.y;
                vec3 xyz = vec3(a.x * rolled.x + b.x * z, y, -b.x * rolled.x + a.x * z);
                float r = length(xyz.xy);
                float theta = atan(r, xyz.z);
                if (theta >= 1.5707963) {
                    gl_FragColor = vec4(0., 0., 0., 1.);
                    return;
                }
                vec2 radius = .49 * min(frameSize.x, frameSize.y) / frameSize;
                uv = .5 + radius * xyz.xy * (theta / (1.5707963 * max(r, .000001)));
                if (tile >= 0) {
                    uv.y = (float(tile) + clamp(uv.y, .002, .998)) * .25;
                }
            }
            vec4 source = textureTransform * vec4(uv.x, 1. - uv.y, 0., 1.);
            gl_FragColor = vec4(texture2D(camera, source.xy).rgb, 1.);
        }
        """;

    private final CameraManager manager;
    private final Consumer<String> status;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean pending = new AtomicBoolean(), rearPending = new AtomicBoolean(), stopped = new AtomicBoolean(), scheduled = new AtomicBoolean();
    private final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final SurfaceTexture[] textures = new SurfaceTexture[N];
    private final int[] names = new int[N];
    private final float[] matrix = new float[16], rearMatrix = new float[16];
    private HandlerThread glThread;
    private volatile Handler gl;
    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLConfig eglConfig;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface mainSurface = EGL14.EGL_NO_SURFACE, hudSurface = EGL14.EGL_NO_SURFACE;
    private SurfaceTexture boundHudSt;
    private volatile SurfaceTexture pendingHudSt;
    private volatile int pendingHudW, pendingHudH;
    private int program, width, height, hudW, hudH, point;
    private long timestamp = Long.MIN_VALUE, rearTimestamp = Long.MIN_VALUE;
    private volatile long lastDraw, first, lastFrame, rearLastFrame;
    private volatile int count, side;
    private volatile Capture capture, rearCapture;
    private volatile boolean teslaMode, forceRearTile8;
    private volatile String rearTag = "";
    Consumer<String> onRearSource;
    private volatile int[] profile;
    private volatile int[] centerCfgL = Policy.BASE_VIEW_DEFAULT.clone(),
        centerCfgR = Policy.BASE_VIEW_DEFAULT.clone(),
        hudCfgL = Policy.BASE_VIEW_DEFAULT.clone(),
        hudCfgR = Policy.BASE_VIEW_DEFAULT.clone();
    private volatile int hudFitMode;
    private volatile float[] crop = {0f, 0f, 1f, 1f};
    private volatile boolean reportedAspect;
    Consumer<Float> onAspect;
    private final long startTime = SystemClock.elapsedRealtime();
    private final Runnable submit = () -> {
        scheduled.set(false);
        if (!stopped.get()) drawFrame();
    };

    Video(Context context, CameraManager cm, int side, int[] profile, Consumer<String> err) {
        super(context);
        manager = cm; status = err; this.side = side; this.profile = profile.clone();
        quad.put(new float[]{-1, -1, 1, -1, -1, 1, 1, 1}).position(0);
        setOpaque(true);
        setSurfaceTextureListener(this);
    }

    void setSide(int value) { side = value; schedule(); }
    void setTeslaMode(boolean on) { teslaMode = on; schedule(); }
    boolean toggleRearChannel() { forceRearTile8 = !forceRearTile8; schedule(); return forceRearTile8; }
    void configure(int[] value) { profile = value.clone(); schedule(); }
    void configureViews(int[] cL, int[] cR, int[] hL, int[] hR, int fitMode) {
        int n = Policy.VIEW_DEFAULT.length;
        if (cL != null && cL.length == n) centerCfgL = cL.clone();
        if (cR != null && cR.length == n) centerCfgR = cR.clone();
        if (hL != null && hL.length == n) hudCfgL = hL.clone();
        if (hR != null && hR.length == n) hudCfgR = hR.clone();
        hudFitMode = fitMode == 1 ? 1 : 0;
        schedule();
    }
    void setView(float[] c, int r) { if (c != null && c.length == 4) crop = c.clone(); schedule(); }

    void setHudSurface(SurfaceTexture st, int w, int h) {
        pendingHudSt = st; pendingHudW = w; pendingHudH = h;
        Handler hdl = gl;
        if (hdl != null && !stopped.get()) hdl.post(() -> attachHud(st, w, h));
    }

    private void schedule() {
        Handler hdl = gl;
        if (hdl == null || stopped.get() || !scheduled.compareAndSet(false, true)) return;
        long delay = 33 - (SystemClock.elapsedRealtime() - lastDraw);
        hdl.postDelayed(submit, Math.min(33, Math.max(0, delay)));
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if (stopped.get()) return;
        if (glThread != null) {
            stop();
            status.accept("渲染上下文已重建，请在驻车时重新启动");
            return;
        }
        glThread = new HandlerThread("001-GL");
        glThread.start();
        gl = new Handler(glThread.getLooper());
        gl.post(() -> initGl(st, w, h));
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        Handler hdl = gl;
        if (hdl != null && !stopped.get()) hdl.post(() -> { width = w; height = h; drawFrame(); });
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        stop();
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}

    private void initGl(SurfaceTexture st, int w, int h) {
        if (stopped.get()) return;
        width = w; height = h;
        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) throw new IllegalStateException("EGL_NO_DISPLAY");
            int[] ver = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, ver, 0, ver, 1)) throw new IllegalStateException("eglInitialize 失败");
            int[] cfgAttribs = {
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            };
            EGLConfig[] cfgs = new EGLConfig[1]; int[] num = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, cfgAttribs, 0, cfgs, 0, 1, num, 0) || num[0] < 1)
                throw new IllegalStateException("eglChooseConfig 失败");
            eglConfig = cfgs[0];
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) throw new IllegalStateException("eglCreateContext 失败");
            mainSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, st, new int[]{EGL14.EGL_NONE}, 0);
            if (mainSurface == EGL14.EGL_NO_SURFACE) throw new IllegalStateException("eglCreateWindowSurface 失败");
            if (!EGL14.eglMakeCurrent(eglDisplay, mainSurface, mainSurface, eglContext))
                throw new IllegalStateException("eglMakeCurrent 失败");

            int vertex = shader(GLES20.GL_VERTEX_SHADER, VERTEX);
            int fragment = shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
            program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vertex);
            GLES20.glAttachShader(program, fragment);
            GLES20.glLinkProgram(program);
            int[] linked = new int[1];
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
            GLES20.glDeleteShader(vertex);
            GLES20.glDeleteShader(fragment);
            if (linked[0] == 0) throw new IllegalStateException(GLES20.glGetProgramInfoLog(program));
            point = GLES20.glGetAttribLocation(program, "point");

            GLES20.glGenTextures(N, names, 0);
            int type = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
            int countTex = teslaMode ? N : 1;
            for (int i = 0; i < countTex; i++) {
                GLES20.glBindTexture(type, names[i]);
                GLES20.glTexParameteri(type, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(type, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(type, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(type, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
                textures[i] = new SurfaceTexture(names[i]);
            }
            textures[0].setOnFrameAvailableListener(t -> { pending.set(true); schedule(); }, gl);
            if (teslaMode && textures[1] != null) {
                textures[1].setOnFrameAvailableListener(t -> { rearPending.set(true); schedule(); }, gl);
            }

            GLES20.glClearColor(.047f, .075f, .11f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            EGL14.eglSwapBuffers(eglDisplay, mainSurface);

            if (pendingHudSt != null) attachHud(pendingHudSt, pendingHudW, pendingHudH);
            capture = new Capture(manager, status);
            capture.start(textures[0]);
            if (teslaMode && textures[1] != null) {
                // Optional dedicated Camera 3 streaming rear view; falls back cleanly to Camera 8 tile 1 on any failure.
                try {
                    rearCapture = new Capture(manager, "3", false, reason -> dropRear());
                    rearCapture.start(textures[1]);
                } catch (RuntimeException ignored) { dropRear(); }
            }
        } catch (RuntimeException e) {
            status.accept("GL 初始化 · " + Hardware.explain(e));
        }
    }

    private void attachHud(SurfaceTexture st, int w, int h) {
        if (stopped.get() || eglDisplay == EGL14.EGL_NO_DISPLAY || eglConfig == null) return;
        try {
            if (hudSurface != EGL14.EGL_NO_SURFACE && (st == null || st != boundHudSt)) {
                EGL14.eglMakeCurrent(eglDisplay, mainSurface, mainSurface, eglContext);
                EGL14.eglDestroySurface(eglDisplay, hudSurface);
                hudSurface = EGL14.EGL_NO_SURFACE;
                boundHudSt = null;
            }
            if (st != null) {
                hudW = w; hudH = h;
                if (hudSurface == EGL14.EGL_NO_SURFACE) {
                    hudSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, st, new int[]{EGL14.EGL_NONE}, 0);
                    if (hudSurface != EGL14.EGL_NO_SURFACE) boundHudSt = st;
                }
                drawFrame();
            }
        } catch (RuntimeException ignored) {
            hudSurface = EGL14.EGL_NO_SURFACE; boundHudSt = null;
        }
    }

    private void drawFrame() {
        if (stopped.get() || program == 0 || capture == null || mainSurface == EGL14.EGL_NO_SURFACE || width < 4 || height < 4) return;
        try {
            if (!EGL14.eglMakeCurrent(eglDisplay, mainSurface, mainSurface, eglContext)) return;
            lastDraw = SystemClock.elapsedRealtime();
            boolean changed = false;
            if (pending.getAndSet(false)) {
                SurfaceTexture t = textures[0];
                t.updateTexImage();
                if (timestamp != t.getTimestamp()) { timestamp = t.getTimestamp(); changed = true; }
                t.getTransformMatrix(matrix);
            }
            if (teslaMode && textures[1] != null && rearPending.getAndSet(false)) {
                SurfaceTexture rt = textures[1];
                rt.updateTexImage();
                if (rearTimestamp != rt.getTimestamp()) { rearTimestamp = rt.getTimestamp(); rearLastFrame = lastDraw; }
                rt.getTransformMatrix(rearMatrix);
            }
            Size size = capture.size;
            if (size != null && !reportedAspect) {
                reportedAspect = true;
                float ta = size.getWidth() / Math.max(1f, size.getHeight() / 4f);
                Consumer<Float> cb = onAspect;
                if (cb != null) main.post(() -> cb.accept(ta));
            }
            if (size == null || (lastFrame == 0 && !changed) || (!changed && lastDraw - lastFrame > MAX_FRAME_AGE_MS)) {
                GLES20.glDisable(GLES20.GL_BLEND);
                GLES20.glClearColor(.047f, .075f, .11f, 1f);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                EGL14.eglSwapBuffers(eglDisplay, mainSurface);
                return;
            }
            if (teslaMode) {
                renderTesla(width, height, size);
            } else {
                int[] a = profile;
                if (a[0] == 0) {
                    renderView(width, height, crop, centerCfgL, centerCfgR, 0, size, .047f, .075f, .11f);
                } else {
                    renderToCurrent(width, height, crop, a, size, .047f, .075f, .11f);
                }
            }
            EGL14.eglSwapBuffers(eglDisplay, mainSurface);

            if (!teslaMode && hudSurface != EGL14.EGL_NO_SURFACE && hudW >= 4 && hudH >= 4) {
                if (EGL14.eglMakeCurrent(eglDisplay, hudSurface, hudSurface, eglContext)) {
                    // HUD renders from its own independent left/right effective baseline+offset config.
                    renderView(hudW, hudH, FULL_CROP, hudCfgL, hudCfgR, hudFitMode, size, 0f, 0f, 0f);
                    EGL14.eglSwapBuffers(eglDisplay, hudSurface);
                }
                EGL14.eglMakeCurrent(eglDisplay, mainSurface, mainSurface, eglContext);
            }

            int error = GLES20.glGetError();
            if (error != GLES20.GL_NO_ERROR) { status.accept("GL 绘制失败 0x" + Integer.toHexString(error)); return; }
            if (changed) {
                long now = SystemClock.elapsedRealtime();
                if (first == 0) first = now;
                lastFrame = now; count++;
            }
        } catch (RuntimeException e) {
            status.accept("GL 预览中断 · " + Hardware.explain(e));
        }
    }

    private void renderView(int vw, int vh, float[] boxCrop, int[] vcL, int[] vcR, int fitMode, Size size, float bgR, float bgG, float bgB) {
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glViewport(0, 0, vw, vh);
        GLES20.glClearColor(bgR, bgG, bgB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glEnableVertexAttribArray(point);
        GLES20.glVertexAttribPointer(point, 2, GLES20.GL_FLOAT, false, 0, quad);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0]);
        GLES20.glUniform1i(uniform("camera"), 0);
        GLES20.glUniformMatrix4fv(uniform("textureTransform"), 1, false, matrix, 0);
        GLES20.glUniform2f(uniform("frameSize"), size.getWidth(), size.getHeight() / 4f);
        GLES20.glUniform1f(uniform("mirror"), 1f);
        GLES20.glUniform1i(uniform("fillMap"), 0);
        GLES20.glUniform1i(uniform("fish"), 1);
        float bL = boxCrop[0], bT = boxCrop[1], bR = boxCrop[2], bB = boxCrop[3];
        float spanBX = Math.max(.02f, bR - bL), spanBY = Math.max(.02f, bB - bT);
        float baseAspect = fitMode == 1
            ? size.getWidth() / Math.max(1f, size.getHeight() / 4f)
            : (vw / spanBX) / Math.max(1f, vh / spanBY);
        int dir = side;
        if (dir == 1 || dir == 2) {
            int[] vc = dir == 2 ? vcR : vcL;
            // Mirror cropX on the right side so horizontal shift is opposite between left and right.
            float[] sc = Policy.stripCrop(vc, dir == 2);
            float scL = sc[0], scT = sc[1], scR = sc[2], scB = sc[3];
            float eL = bL + spanBX * scL, eR = bL + spanBX * scR;
            float eT = bT + spanBY * scT, eB = bT + spanBY * scB;
            int vx = fitMode == 1 ? 0 : Math.round(scL * vw);
            int subW = fitMode == 1 ? vw : Math.max(2, Math.round((scR - scL) * vw));
            int subH = fitMode == 1 ? vh : Math.max(2, Math.round((scB - scT) * vh));
            int vy = fitMode == 1 ? 0 : Math.max(0, vh - Math.round(scB * vh));
            drawView(dir - 1, vx, vy, subW, subH, baseAspect, eL, eT, eR, eB, vc);
        } else {
            boolean both = bL < .5f && bR > .5f;
            int halfGap = both ? Math.max(1, Math.max(1, vw / 500) / 2) : 0;
            for (int i = 0; i < 2; i++) {
                float g0 = i * .5f, g1 = g0 + .5f, u0 = Math.max(bL, g0), u1 = Math.min(bR, g1);
                if (u1 - u0 > .002f) {
                    int tx0 = Math.round(((u0 - bL) / spanBX) * vw) + (i == 1 ? halfGap : 0);
                    int tx1 = Math.round(((u1 - bL) / spanBX) * vw) - (i == 0 ? halfGap : 0);
                    int tw = tx1 - tx0;
                    if (tw > 1) {
                        int[] vc = i == 1 ? vcR : vcL;
                        float[] sc = Policy.stripCrop(vc, i == 1);
                        float scL = sc[0], scT = sc[1], scR = sc[2], scB = sc[3];
                        float tL = (u0 - g0) * 2f, tR = (u1 - g0) * 2f, tSpan = Math.max(.02f, tR - tL);
                        float eL = tL + tSpan * scL, eR = tL + tSpan * scR;
                        float eT = bT + spanBY * scT, eB = bT + spanBY * scB;
                        int px = fitMode == 1 ? tx0 : tx0 + Math.round(scL * tw);
                        int pw = fitMode == 1 ? tw : Math.max(2, Math.round((scR - scL) * tw));
                        int ph = fitMode == 1 ? vh : Math.max(2, Math.round((scB - scT) * vh));
                        int py = fitMode == 1 ? 0 : Math.max(0, vh - Math.round(scB * vh));
                        drawView(i, px, py, pw, ph, baseAspect * .5f, eL, eT, eR, eB, vc);
                    }
                }
            }
        }
        GLES20.glDisableVertexAttribArray(point);
    }

    private void drawView(int i, int x, int y, int w, int h, float aspect, float cL, float cT, float cR, float cB, int[] vc) {
        float sign = i == 0 ? -1f : 1f;
        // Calibrated symmetrically to the left camera (-15f left / +15f right) so both sides match identically.
        float baseX = sign * 15f;
        GLES20.glViewport(x, y, w, h);
        GLES20.glUniform1f(uniform("aperture"), (float) Math.tan(Math.toRadians(vc[6] * .5f)));
        GLES20.glUniform4f(uniform("crop"), cL, cT, cR, cB);
        GLES20.glUniform1i(uniform("tile"), 2 + i);
        GLES20.glUniform3f(uniform("angles"), rad(sign * vc[4]), rad(vc[5]), rad(sign * vc[3]));
        GLES20.glUniform1f(uniform("panelAspect"), aspect);
        GLES20.glUniform3f(uniform("framing"), (baseX + sign * vc[0]) * .01f, vc[1] * .01f, 100f / Math.max(40, vc[2]));
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private void dropRear() {
        Capture rc = rearCapture; rearCapture = null; rearLastFrame = 0;
        if (rc != null) rc.close(() -> {});
    }

    private void notifyRear(String label) {
        if (label.equals(rearTag)) return;
        rearTag = label;
        Consumer<String> cb = onRearSource;
        if (cb != null) main.post(() -> cb.accept(label));
    }

    // Tesla-style fullscreen layout: top ~60% streaming rearview (Camera 3 rectilinear or Camera 8 tile 1 fallback),
    // bottom ~40% side-by-side left-rear (tile 2) and right-rear (tile 3) blind-spot views.
    private void renderTesla(int vw, int vh, Size size) {
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glViewport(0, 0, vw, vh);
        GLES20.glClearColor(.03f, .047f, .075f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glEnableVertexAttribArray(point);
        GLES20.glVertexAttribPointer(point, 2, GLES20.GL_FLOAT, false, 0, quad);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glUniform1i(uniform("camera"), 0);
        GLES20.glUniform1f(uniform("mirror"), 1f);
        GLES20.glUniform1i(uniform("fillMap"), 0);

        int gap = Math.max(8, vh / 130);
        int botH = Math.max(4, Math.round((vh - gap) * .40f));
        int topH = Math.max(4, vh - botH - gap);
        int halfW = Math.max(4, (vw - gap) / 2);

        // Top pane (OpenGL origin is bottom-left, so y = botH + gap)
        Capture rc = rearCapture;
        Size rSize = rc == null ? null : rc.size;
        boolean rearFresh = !forceRearTile8 && rSize != null && rearLastFrame > 0 && lastDraw - rearLastFrame <= MAX_FRAME_AGE_MS;
        GLES20.glViewport(0, botH + gap, vw, topH);
        GLES20.glUniform4f(uniform("crop"), 0f, 0f, 1f, 1f);
        GLES20.glUniform1f(uniform("panelAspect"), vw / (float) topH);
        if (rearFresh) {
            notifyRear("流媒体后视 · 3 号");
            // Camera 3 OEM rearview stream is already hardware-mirrored; cancel VERTEX flip (-1f) so left/right match a real mirror.
            GLES20.glUniform1f(uniform("mirror"), -1f);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[1]);
            GLES20.glUniformMatrix4fv(uniform("textureTransform"), 1, false, rearMatrix, 0);
            GLES20.glUniform2f(uniform("frameSize"), rSize.getWidth(), rSize.getHeight());
            GLES20.glUniform1i(uniform("fish"), 0);
            GLES20.glUniform1i(uniform("tile"), -1);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glUniform1f(uniform("mirror"), 1f);
        } else {
            notifyRear("后视全景 · 8 号");
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0]);
            GLES20.glUniformMatrix4fv(uniform("textureTransform"), 1, false, matrix, 0);
            GLES20.glUniform2f(uniform("frameSize"), size.getWidth(), size.getHeight() / 4f);
            GLES20.glUniform1i(uniform("fish"), 1);
            GLES20.glUniform1i(uniform("tile"), 1);
            GLES20.glUniform3f(uniform("angles"), 0f, rad(-12f), 0f);
            GLES20.glUniform1f(uniform("aperture"), (float) Math.tan(Math.toRadians(58f)));
            GLES20.glUniform3f(uniform("framing"), 0f, -0.06f, 100f / 115f);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        // Bottom panes: left-rear (tile 2) & right-rear (tile 3) from Camera 8 using calibrated center settings
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0]);
        GLES20.glUniformMatrix4fv(uniform("textureTransform"), 1, false, matrix, 0);
        GLES20.glUniform2f(uniform("frameSize"), size.getWidth(), size.getHeight() / 4f);
        GLES20.glUniform1i(uniform("fish"), 1);
        drawView(0, 0, 0, halfW, botH, halfW / (float) botH, 0f, 0f, 1f, 1f, centerCfgL);
        int rightW = vw - halfW - gap;
        drawView(1, halfW + gap, 0, rightW, botH, rightW / (float) botH, 0f, 0f, 1f, 1f, centerCfgR);
        GLES20.glDisableVertexAttribArray(point);
    }

    private void renderToCurrent(int vw, int vh, float[] c, int[] a, Size size, float bgR, float bgG, float bgB) {
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glViewport(0, 0, vw, vh);
        GLES20.glClearColor(bgR, bgG, bgB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glEnableVertexAttribArray(point);
        GLES20.glVertexAttribPointer(point, 2, GLES20.GL_FLOAT, false, 0, quad);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0]);
        GLES20.glUniform1i(uniform("camera"), 0);
        GLES20.glUniformMatrix4fv(uniform("textureTransform"), 1, false, matrix, 0);
        GLES20.glUniform2f(uniform("frameSize"), size.getWidth(), size.getHeight() / 4f);
        GLES20.glUniform1f(uniform("mirror"), 1f);
        GLES20.glUniform1f(uniform("aperture"), (float) Math.tan(Math.toRadians(50)));
        GLES20.glUniform1i(uniform("fillMap"), a[0] == 0 || a[0] == 1008 && a[1] == 536 ? 1 : 0);
        GLES20.glUniform1i(uniform("fish"), 1);
        int dir = side;
        float cL = c[0], cT = c[1], cR = c[2], cB = c[3];
        float spanX = Math.max(.02f, cR - cL), spanY = Math.max(.02f, cB - cT);
        float fullW = vw / spanX, fullH = Math.max(1f, vh / spanY);
        if (dir == 1 || dir == 2) {
            draw(dir - 1, 0, vw, vh, fullW / fullH, cL, cT, cR, cB, a);
        } else {
            boolean both = cL < .5f && cR > .5f;
            int halfGap = both ? Math.max(1, (a[0] == 0 ? Math.max(1, vw / 500) : 4) / 2) : 0;
            for (int i = 0; i < 2; i++) {
                float g0 = i * .5f, g1 = g0 + .5f, u0 = Math.max(cL, g0), u1 = Math.min(cR, g1);
                if (u1 - u0 > .002f) {
                    int vx0 = Math.round(((u0 - cL) / spanX) * vw) + (i == 1 ? halfGap : 0);
                    int vx1 = Math.round(((u1 - cL) / spanX) * vw) - (i == 0 ? halfGap : 0);
                    if (vx1 > vx0) draw(i, vx0, vx1 - vx0, vh, (fullW * .5f) / fullH, (u0 - g0) * 2f, cT, (u1 - g0) * 2f, cB, a);
                }
            }
        }
        GLES20.glDisableVertexAttribArray(point);
    }

    private void draw(int i, int x, int w, int h, float aspect, float cL, float cT, float cR, float cB, int[] a) {
        GLES20.glViewport(x, 0, w, h);
        GLES20.glUniform4f(uniform("crop"), cL, cT, cR, cB);
        GLES20.glUniform1i(uniform("tile"), 2 + i);
        float angle = rad(i == 0 ? -30 : 30);
        GLES20.glUniform3f(uniform("angles"), angle, rad(-15), angle);
        GLES20.glUniform1f(uniform("panelAspect"), aspect);
        GLES20.glUniform3f(uniform("framing"), a[5 + 2 * i] * .01f, a[6 + 2 * i] * .01f, 100f / a[4]);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    boolean ready() { return lastFrame > 0; }
    String error(long now) {
        long last = lastFrame;
        if (last == 0 && now - startTime > 8500) return "8 号未收到首帧 · " + summary();
        if (last > 0 && now - last > MAX_FRAME_AGE_MS) return "8 号画面中断 " + (now - last) + " ms";
        return "";
    }
    String summary() {
        Capture c = capture;
        if (c == null) return "等待渲染窗口";
        return (c.size == null ? "" : c.size + "   ") + (first == 0 ? c.state : "首帧 " + (first - startTime) + " ms   " + count + " 帧");
    }

    void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        setSurfaceTextureListener(null);
        Handler hdl = gl;
        if (hdl == null) return;
        hdl.removeCallbacks(submit);
        hdl.post(() -> {
            if (textures[0] != null) textures[0].setOnFrameAvailableListener(null);
            if (textures[1] != null) textures[1].setOnFrameAvailableListener(null);
            Capture rc = rearCapture; rearCapture = null;
            Runnable closeMain = () -> {
                Runnable teardown = () -> hdl.post(this::releaseGl);
                if (capture != null) capture.close(teardown); else teardown.run();
            };
            if (rc != null) rc.close(closeMain); else closeMain.run();
        });
    }

    private void releaseGl() {
        try {
            for (int i = 0; i < N; i++) {
                if (textures[i] != null) { textures[i].release(); textures[i] = null; }
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (hudSurface != EGL14.EGL_NO_SURFACE) { EGL14.eglDestroySurface(eglDisplay, hudSurface); hudSurface = EGL14.EGL_NO_SURFACE; }
                if (mainSurface != EGL14.EGL_NO_SURFACE) { EGL14.eglDestroySurface(eglDisplay, mainSurface); mainSurface = EGL14.EGL_NO_SURFACE; }
                if (eglContext != EGL14.EGL_NO_CONTEXT) { EGL14.eglDestroyContext(eglDisplay, eglContext); eglContext = EGL14.EGL_NO_CONTEXT; }
                EGL14.eglTerminate(eglDisplay);
                eglDisplay = EGL14.EGL_NO_DISPLAY;
            }
        } catch (RuntimeException ignored) {}
        boundHudSt = null; pendingHudSt = null;
        if (glThread != null) { glThread.quitSafely(); glThread = null; }
        gl = null;
    }

    private int uniform(String key) { return GLES20.glGetUniformLocation(program, key); }
    private static float rad(float value) { return (float) Math.toRadians(value); }

    private static int shader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            String reason = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException(reason);
        }
        return shader;
    }
}
