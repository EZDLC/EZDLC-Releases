#version 150

layout(std140) uniform SkyData {
    vec4 uResolutionTime;
    vec4 uColorAlpha;
    vec4 uParams;
    vec4 uCameraDirData;
};

out vec4 fragColor;

mat3 rotX(float a) {
    float c = cos(a), s = sin(a);
    return mat3(1.0, 0.0, 0.0,
                0.0,   c,   s,
                0.0,  -s,   c);
}

mat3 rotY(float a) {
    float c = cos(a), s = sin(a);
    return mat3(  c, 0.0,   s,
                0.0, 1.0, 0.0,
                 -s, 0.0,   c);
}

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, -0.6, 0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = rot * p * 2.1;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 uResolution = uResolutionTime.xy;
    float uTime = uResolutionTime.z;
    float uFov = uResolutionTime.w;
    vec3 uColor = uColorAlpha.rgb;
    float uAlpha = uColorAlpha.a;
    float uSpeed = uParams.x;
    float uScale = uParams.y;
    float uIntensity = uParams.z;
    vec2 uCameraDir = uCameraDirData.xy;

    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;

    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float up = clamp(rayW.y, -1.0, 1.0);
    vec3 bgTop = vec3(0.02, 0.03, 0.08);
    vec3 bgHor = mix(vec3(0.04, 0.09, 0.14), uColor * 0.22, 0.35);
    vec3 sky = mix(bgHor, bgTop, smoothstep(0.0, 0.75, max(up, 0.0)));
    sky = mix(sky, vec3(0.015, 0.02, 0.045), smoothstep(0.0, -0.35, up));

    if (rayW.y > -0.05) {
        float t = uTime * uSpeed * 0.25;
        vec2 p = rayW.xz / (max(rayW.y, 0.0) + 0.32) * (uScale * 0.28);

        float wave1 = sin(p.x * 1.4 + t + fbm(p * 0.8 + t * 0.4) * 3.2);
        float wave2 = cos(p.y * 1.1 - t * 0.8 + fbm(p * 1.2 - t * 0.3) * 2.8);
        float ribbon = exp(-abs(wave1 + wave2 * 0.65) * 2.6);

        float detail = fbm(vec2(p.x * 2.5 + t * 0.5, p.y * 0.6 - t * 0.2));
        float verticalFade = smoothstep(-0.05, 0.18, rayW.y) * smoothstep(0.92, 0.25, rayW.y);
        float glowBoost = clamp(uIntensity * 90.0, 0.4, 2.5);

        float auroraMask = ribbon * (0.45 + 0.75 * detail) * verticalFade * glowBoost;
        vec3 colA = mix(vec3(0.15, 0.92, 0.58), uColor, 0.55);
        vec3 colB = mix(vec3(0.32, 0.48, 0.98), uColor * 1.2, 0.45);
        vec3 auroraCol = mix(colA, colB, clamp(detail * 1.3, 0.0, 1.0));

        sky += auroraCol * auroraMask * 0.85;
    }

    vec2 starGrid = floor(rayW.xz / (abs(rayW.y) + 0.5) * 140.0 + rayW.y * 60.0);
    float starVal = hash21(starGrid);
    if (starVal > 0.994 && rayW.y > 0.05) {
        float twinkle = 0.65 + 0.35 * sin(uTime * 2.5 + starVal * 100.0);
        sky += vec3(0.85, 0.92, 1.0) * twinkle * smoothstep(0.05, 0.3, rayW.y) * 0.65;
    }

    fragColor = vec4(clamp(sky, 0.0, 1.0), uAlpha);
}
