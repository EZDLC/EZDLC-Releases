#include <windows.h>
#include <GL/gl.h>
#include <jni.h>
#include <cstdint>
#include <cstring>
#include <atomic>

#ifndef GL_DRAW_FRAMEBUFFER
#define GL_DRAW_FRAMEBUFFER 0x8CA9
#endif
#ifndef GL_DRAW_FRAMEBUFFER_BINDING
#define GL_DRAW_FRAMEBUFFER_BINDING 0x8CA6
#endif
#ifndef GL_CURRENT_PROGRAM
#define GL_CURRENT_PROGRAM 0x8B8D
#endif
#ifndef GL_VERTEX_ARRAY_BINDING
#define GL_VERTEX_ARRAY_BINDING 0x85B5
#endif
#ifndef GL_ACTIVE_TEXTURE
#define GL_ACTIVE_TEXTURE 0x84E0
#endif
#ifndef GL_BLEND_DST_RGB
#define GL_BLEND_DST_RGB 0x80C8
#endif
#ifndef GL_BLEND_SRC_RGB
#define GL_BLEND_SRC_RGB 0x80C9
#endif
#ifndef GL_BLEND_DST_ALPHA
#define GL_BLEND_DST_ALPHA 0x80CA
#endif
#ifndef GL_BLEND_SRC_ALPHA
#define GL_BLEND_SRC_ALPHA 0x80CB
#endif
#ifndef GL_SAMPLER_BINDING
#define GL_SAMPLER_BINDING 0x8919
#endif
#ifndef GL_TEXTURE0
#define GL_TEXTURE0 0x84C0
#endif
#ifndef GL_FRAGMENT_SHADER
#define GL_FRAGMENT_SHADER 0x8B30
#endif
#ifndef GL_VERTEX_SHADER
#define GL_VERTEX_SHADER 0x8B31
#endif

typedef BOOL(WINAPI* PFN_WGLSWAPBUFFERS)(HDC);
typedef void(APIENTRY* PFN_GLACTIVETEXTURE)(GLenum);
typedef GLuint(APIENTRY* PFN_GLCREATESHADER)(GLenum);
typedef void(APIENTRY* PFN_GLSHADERSOURCE)(GLuint, GLsizei, const char* const*, const GLint*);
typedef void(APIENTRY* PFN_GLCOMPILESHADER)(GLuint);
typedef GLuint(APIENTRY* PFN_GLCREATEPROGRAM)(void);
typedef void(APIENTRY* PFN_GLATTACHSHADER)(GLuint, GLuint);
typedef void(APIENTRY* PFN_GLLINKPROGRAM)(GLuint);
typedef void(APIENTRY* PFN_GLDELETESHADER)(GLuint);
typedef void(APIENTRY* PFN_GLDELETEPROGRAM)(GLuint);
typedef void(APIENTRY* PFN_GLUSEPROGRAM)(GLuint);
typedef GLint(APIENTRY* PFN_GLGETUNIFORMLOCATION)(GLuint, const char*);
typedef void(APIENTRY* PFN_GLUNIFORM1I)(GLint, GLint);
typedef void(APIENTRY* PFN_GLGENVERTEXARRAYS)(GLsizei, GLuint*);
typedef void(APIENTRY* PFN_GLBINDVERTEXARRAY)(GLuint);
typedef void(APIENTRY* PFN_GLBINDFRAMEBUFFER)(GLenum, GLuint);
typedef void(APIENTRY* PFN_GLBLENDFUNCSEPARATE)(GLenum, GLenum, GLenum, GLenum);
typedef void(APIENTRY* PFN_GLBINDSAMPLER)(GLuint, GLuint);

static PFN_GLACTIVETEXTURE pGlActiveTexture = nullptr;
static PFN_GLCREATESHADER pGlCreateShader = nullptr;
static PFN_GLSHADERSOURCE pGlShaderSource = nullptr;
static PFN_GLCOMPILESHADER pGlCompileShader = nullptr;
static PFN_GLCREATEPROGRAM pGlCreateProgram = nullptr;
static PFN_GLATTACHSHADER pGlAttachShader = nullptr;
static PFN_GLLINKPROGRAM pGlLinkProgram = nullptr;
static PFN_GLDELETESHADER pGlDeleteShader = nullptr;
static PFN_GLDELETEPROGRAM pGlDeleteProgram = nullptr;
static PFN_GLUSEPROGRAM pGlUseProgram = nullptr;
static PFN_GLGETUNIFORMLOCATION pGlGetUniformLocation = nullptr;
static PFN_GLUNIFORM1I pGlUniform1i = nullptr;
static PFN_GLGENVERTEXARRAYS pGlGenVertexArrays = nullptr;
static PFN_GLBINDVERTEXARRAY pGlBindVertexArray = nullptr;
static PFN_GLBINDFRAMEBUFFER pGlBindFramebuffer = nullptr;
static PFN_GLBLENDFUNCSEPARATE pGlBlendFuncSeparate = nullptr;
static PFN_GLBINDSAMPLER pGlBindSampler = nullptr;

static std::atomic<bool> g_enabled{false};
static std::atomic<GLuint> g_texId{0};
static std::atomic<int> g_width{0};
static std::atomic<int> g_height{0};

static bool g_glReady = false;
static GLuint g_program = 0;
static GLuint g_vao = 0;
static GLint g_texUniform = -1;

static uint8_t* g_targetAddr = nullptr;
static uint8_t* g_trampolineMem = nullptr;
static PFN_WGLSWAPBUFFERS g_origWglSwapBuffers = nullptr;
static uint8_t g_savedPrologue[16]{};
static size_t g_patchSize = 0;
static bool g_hookInstalled = false;

static const char* kVertexShader =
    "#version 330 core\n"
    "out vec2 vUv;\n"
    "void main() {\n"
    "    vec2 pos = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
    "    vUv = pos;\n"
    "    gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);\n"
    "}\n";

static const char* kFragmentShader =
    "#version 330 core\n"
    "in vec2 vUv;\n"
    "out vec4 fragColor;\n"
    "uniform sampler2D uTexture;\n"
    "void main() {\n"
    "    fragColor = texture(uTexture, vUv);\n"
    "}\n";

static bool ensureGlLoaded() {
    if (g_glReady) return true;
    pGlActiveTexture = (PFN_GLACTIVETEXTURE)wglGetProcAddress("glActiveTexture");
    pGlCreateShader = (PFN_GLCREATESHADER)wglGetProcAddress("glCreateShader");
    pGlShaderSource = (PFN_GLSHADERSOURCE)wglGetProcAddress("glShaderSource");
    pGlCompileShader = (PFN_GLCOMPILESHADER)wglGetProcAddress("glCompileShader");
    pGlCreateProgram = (PFN_GLCREATEPROGRAM)wglGetProcAddress("glCreateProgram");
    pGlAttachShader = (PFN_GLATTACHSHADER)wglGetProcAddress("glAttachShader");
    pGlLinkProgram = (PFN_GLLINKPROGRAM)wglGetProcAddress("glLinkProgram");
    pGlDeleteShader = (PFN_GLDELETESHADER)wglGetProcAddress("glDeleteShader");
    pGlDeleteProgram = (PFN_GLDELETEPROGRAM)wglGetProcAddress("glDeleteProgram");
    pGlUseProgram = (PFN_GLUSEPROGRAM)wglGetProcAddress("glUseProgram");
    pGlGetUniformLocation = (PFN_GLGETUNIFORMLOCATION)wglGetProcAddress("glGetUniformLocation");
    pGlUniform1i = (PFN_GLUNIFORM1I)wglGetProcAddress("glUniform1i");
    pGlGenVertexArrays = (PFN_GLGENVERTEXARRAYS)wglGetProcAddress("glGenVertexArrays");
    pGlBindVertexArray = (PFN_GLBINDVERTEXARRAY)wglGetProcAddress("glBindVertexArray");
    pGlBindFramebuffer = (PFN_GLBINDFRAMEBUFFER)wglGetProcAddress("glBindFramebuffer");
    pGlBlendFuncSeparate = (PFN_GLBLENDFUNCSEPARATE)wglGetProcAddress("glBlendFuncSeparate");
    pGlBindSampler = (PFN_GLBINDSAMPLER)wglGetProcAddress("glBindSampler");

    if (!pGlActiveTexture || !pGlCreateShader || !pGlShaderSource || !pGlCompileShader ||
        !pGlCreateProgram || !pGlAttachShader || !pGlLinkProgram || !pGlUseProgram ||
        !pGlGetUniformLocation || !pGlUniform1i || !pGlGenVertexArrays || !pGlBindVertexArray ||
        !pGlBindFramebuffer || !pGlBlendFuncSeparate) {
        return false;
    }

    GLuint vs = pGlCreateShader(GL_VERTEX_SHADER);
    pGlShaderSource(vs, 1, &kVertexShader, nullptr);
    pGlCompileShader(vs);

    GLuint fs = pGlCreateShader(GL_FRAGMENT_SHADER);
    pGlShaderSource(fs, 1, &kFragmentShader, nullptr);
    pGlCompileShader(fs);

    g_program = pGlCreateProgram();
    pGlAttachShader(g_program, vs);
    pGlAttachShader(g_program, fs);
    pGlLinkProgram(g_program);
    if (pGlDeleteShader) {
        pGlDeleteShader(vs);
        pGlDeleteShader(fs);
    }

    g_texUniform = pGlGetUniformLocation(g_program, "uTexture");
    pGlGenVertexArrays(1, &g_vao);
    g_glReady = (g_program != 0 && g_vao != 0);
    return g_glReady;
}

static void drawOverlayTexture() {
    if (!g_enabled.load(std::memory_order_relaxed)) return;
    GLuint texId = g_texId.load(std::memory_order_relaxed);
    int width = g_width.load(std::memory_order_relaxed);
    int height = g_height.load(std::memory_order_relaxed);
    if (texId == 0 || width <= 0 || height <= 0) return;
    if (!ensureGlLoaded()) return;

    GLint prevDrawFbo = 0;
    GLint prevProgram = 0;
    GLint prevVao = 0;
    GLint prevActiveTex = GL_TEXTURE0;
    GLint prevTex2d = 0;
    GLint prevSampler = 0;
    GLint prevBlendSrcRgb = GL_SRC_ALPHA;
    GLint prevBlendDstRgb = GL_ONE_MINUS_SRC_ALPHA;
    GLint prevBlendSrcAlpha = GL_ONE;
    GLint prevBlendDstAlpha = GL_ONE_MINUS_SRC_ALPHA;
    GLint prevViewport[4]{};

    glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &prevDrawFbo);
    glGetIntegerv(GL_CURRENT_PROGRAM, &prevProgram);
    glGetIntegerv(GL_VERTEX_ARRAY_BINDING, &prevVao);
    glGetIntegerv(GL_ACTIVE_TEXTURE, &prevActiveTex);
    glGetIntegerv(GL_BLEND_SRC_RGB, &prevBlendSrcRgb);
    glGetIntegerv(GL_BLEND_DST_RGB, &prevBlendDstRgb);
    glGetIntegerv(GL_BLEND_SRC_ALPHA, &prevBlendSrcAlpha);
    glGetIntegerv(GL_BLEND_DST_ALPHA, &prevBlendDstAlpha);
    glGetIntegerv(GL_VIEWPORT, prevViewport);

    pGlActiveTexture(GL_TEXTURE0);
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &prevTex2d);
    if (pGlBindSampler) {
        glGetIntegerv(GL_SAMPLER_BINDING, &prevSampler);
    }

    GLboolean prevDepth = glIsEnabled(GL_DEPTH_TEST);
    GLboolean prevBlend = glIsEnabled(GL_BLEND);
    GLboolean prevCull = glIsEnabled(GL_CULL_FACE);
    GLboolean prevScissor = glIsEnabled(GL_SCISSOR_TEST);

    pGlBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0);
    glViewport(0, 0, width, height);
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glDisable(GL_SCISSOR_TEST);
    glEnable(GL_BLEND);
    pGlBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);

    pGlUseProgram(g_program);
    if (pGlBindSampler) pGlBindSampler(0, 0);
    glBindTexture(GL_TEXTURE_2D, texId);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    pGlUniform1i(g_texUniform, 0);
    pGlBindVertexArray(g_vao);
    glDrawArrays(GL_TRIANGLES, 0, 3);

    pGlBindVertexArray(prevVao);
    glBindTexture(GL_TEXTURE_2D, prevTex2d);
    if (pGlBindSampler) pGlBindSampler(0, prevSampler);
    pGlActiveTexture(prevActiveTex);
    pGlUseProgram(prevProgram);
    pGlBindFramebuffer(GL_DRAW_FRAMEBUFFER, prevDrawFbo);
    glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
    pGlBlendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);

    if (prevDepth) glEnable(GL_DEPTH_TEST); else glDisable(GL_DEPTH_TEST);
    if (prevBlend) glEnable(GL_BLEND); else glDisable(GL_BLEND);
    if (prevCull) glEnable(GL_CULL_FACE); else glDisable(GL_CULL_FACE);
    if (prevScissor) glEnable(GL_SCISSOR_TEST); else glDisable(GL_SCISSOR_TEST);
}

static BOOL WINAPI hookedWglSwapBuffers(HDC hdc) {
    drawOverlayTexture();
    return g_origWglSwapBuffers(hdc);
}

static size_t decodeModRmLen(const uint8_t* p) {
    uint8_t modrm = *p++;
    uint8_t mod = (modrm >> 6) & 3;
    uint8_t rm = modrm & 7;
    size_t len = 1;
    if (mod != 3 && rm == 4) {
        uint8_t sib = *p++;
        len++;
        if (mod == 0 && (sib & 7) == 5) {
            len += 4;
        }
    } else if (mod == 0 && rm == 5) {
        len += 4;
    }
    if (mod == 1) len += 1;
    else if (mod == 2) len += 4;
    return len;
}

static size_t calcPrologueCopyLen(const uint8_t* code, size_t minBytes) {
    size_t total = 0;
    while (total < minBytes && total < 16) {
        const uint8_t* p = code + total;
        size_t insLen = 0;
        if (*p >= 0x40 && *p <= 0x4F) {
            insLen++;
            p++;
        }
        uint8_t op = *p;
        if (op == 0x90 || op == 0xCC || (op >= 0x50 && op <= 0x5F)) {
            insLen += 1;
        } else if (op == 0x89 || op == 0x8B || op == 0x8D || op == 0x33 || op == 0x31) {
            insLen += 1 + decodeModRmLen(p + 1);
        } else if (op == 0x83) {
            insLen += 1 + decodeModRmLen(p + 1) + 1;
        } else if (op == 0x81) {
            insLen += 1 + decodeModRmLen(p + 1) + 4;
        } else if (op >= 0xB8 && op <= 0xBF) {
            insLen += 1 + ((insLen > 0 && (code[total] & 0x08)) ? 8 : 4);
        } else {
            return 0;
        }
        total += insLen;
    }
    return total >= minBytes ? total : 0;
}

static uint8_t* allocNear(uint8_t* target, size_t size) {
    uintptr_t base = reinterpret_cast<uintptr_t>(target);
    for (uintptr_t offset = 0x10000; offset < 0x40000000ULL; offset += 0x10000) {
        if (base > offset) {
            void* mem = VirtualAlloc(reinterpret_cast<void*>(base - offset), size, MEM_COMMIT | MEM_RESERVE, PAGE_EXECUTE_READWRITE);
            if (mem) return static_cast<uint8_t*>(mem);
        }
        void* mem = VirtualAlloc(reinterpret_cast<void*>(base + offset), size, MEM_COMMIT | MEM_RESERVE, PAGE_EXECUTE_READWRITE);
        if (mem) return static_cast<uint8_t*>(mem);
    }
    return nullptr;
}

static void emitAbsJump(uint8_t* dst, uint64_t target) {
    dst[0] = 0xFF;
    dst[1] = 0x25;
    dst[2] = 0x00;
    dst[3] = 0x00;
    dst[4] = 0x00;
    dst[5] = 0x00;
    std::memcpy(dst + 6, &target, sizeof(target));
}

static bool installHook() {
    if (g_hookInstalled) return true;
    HMODULE glMod = GetModuleHandleA("opengl32.dll");
    if (!glMod) glMod = LoadLibraryA("opengl32.dll");
    if (!glMod) return false;

    uint8_t* target = reinterpret_cast<uint8_t*>(GetProcAddress(glMod, "wglSwapBuffers"));
    if (!target) return false;

    g_trampolineMem = allocNear(target, 128);
    if (!g_trampolineMem) return false;

    uint8_t* relay = g_trampolineMem;
    emitAbsJump(relay, reinterpret_cast<uint64_t>(&hookedWglSwapBuffers));

    uint8_t* trampoline = g_trampolineMem + 32;
    size_t patchLen = 5;

    if (target[0] == 0xE9) {
        int32_t rel = 0;
        std::memcpy(&rel, target + 1, sizeof(rel));
        uint64_t dest = reinterpret_cast<uint64_t>(target + 5 + rel);
        emitAbsJump(trampoline, dest);
    } else if (target[0] == 0xFF && target[1] == 0x25) {
        int32_t disp = 0;
        std::memcpy(&disp, target + 2, sizeof(disp));
        uint64_t dest = *reinterpret_cast<uint64_t*>(target + 6 + disp);
        emitAbsJump(trampoline, dest);
        patchLen = 5;
    } else {
        size_t copyLen = calcPrologueCopyLen(target, 5);
        if (copyLen == 0) {
            VirtualFree(g_trampolineMem, 0, MEM_RELEASE);
            g_trampolineMem = nullptr;
            return false;
        }
        std::memcpy(trampoline, target, copyLen);
        emitAbsJump(trampoline + copyLen, reinterpret_cast<uint64_t>(target + copyLen));
    }

    std::memcpy(g_savedPrologue, target, patchLen);
    g_targetAddr = target;
    g_patchSize = patchLen;
    g_origWglSwapBuffers = reinterpret_cast<PFN_WGLSWAPBUFFERS>(trampoline);

    DWORD oldProtect = 0;
    if (!VirtualProtect(target, patchLen, PAGE_EXECUTE_READWRITE, &oldProtect)) {
        VirtualFree(g_trampolineMem, 0, MEM_RELEASE);
        g_trampolineMem = nullptr;
        return false;
    }
    int64_t rel64 = reinterpret_cast<int64_t>(relay) - reinterpret_cast<int64_t>(target + 5);
    int32_t rel32 = static_cast<int32_t>(rel64);
    target[0] = 0xE9;
    std::memcpy(target + 1, &rel32, sizeof(rel32));
    VirtualProtect(target, patchLen, oldProtect, &oldProtect);
    FlushInstructionCache(GetCurrentProcess(), target, patchLen);

    g_hookInstalled = true;
    return true;
}

static void uninstallHook() {
    if (!g_hookInstalled || !g_targetAddr) return;
    DWORD oldProtect = 0;
    if (VirtualProtect(g_targetAddr, g_patchSize, PAGE_EXECUTE_READWRITE, &oldProtect)) {
        std::memcpy(g_targetAddr, g_savedPrologue, g_patchSize);
        VirtualProtect(g_targetAddr, g_patchSize, oldProtect, &oldProtect);
        FlushInstructionCache(GetCurrentProcess(), g_targetAddr, g_patchSize);
    }
    if (g_trampolineMem) {
        VirtualFree(g_trampolineMem, 0, MEM_RELEASE);
        g_trampolineMem = nullptr;
    }
    g_hookInstalled = false;
    g_origWglSwapBuffers = nullptr;
}

extern "C" {

JNIEXPORT jboolean JNICALL Java_ezdlc_util_window_StreamproofNative_nativeInstall(JNIEnv*, jclass) {
    return installHook() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_ezdlc_util_window_StreamproofNative_nativeUninstall(JNIEnv*, jclass) {
    g_enabled.store(false, std::memory_order_relaxed);
    uninstallHook();
}

JNIEXPORT void JNICALL Java_ezdlc_util_window_StreamproofNative_nativeUpdateFrame(JNIEnv*, jclass, jboolean enabled, jint texId, jint width, jint height) {
    g_enabled.store(enabled == JNI_TRUE, std::memory_order_relaxed);
    g_texId.store(static_cast<GLuint>(texId), std::memory_order_relaxed);
    g_width.store(static_cast<int>(width), std::memory_order_relaxed);
    g_height.store(static_cast<int>(height), std::memory_order_relaxed);
}

}
