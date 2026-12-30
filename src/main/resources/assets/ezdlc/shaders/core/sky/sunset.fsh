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
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = rot * p * 2.02;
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

    float h = clamp(rayW.y * 0.5 + 0.5, 0.0, 1.0);
    float horizon = clamp(1.0 - abs(rayW.y), 0.0, 1.0);

    vec3 zenithCol = mix(vec3(0.08, 0.10, 0.24), uColor * 0.45, 0.45);
    vec3 midCol = mix(vec3(0.55, 0.24, 0.36), uColor * 0.85, 0.4);
    vec3 horizonCol = mix(vec3(0.98, 0.52, 0.24), uColor * 1.15, 0.35);

    vec3 sky = mix(horizonCol, midCol, smoothstep(0.45, 0.68, h));
    sky = mix(sky, zenithCol, smoothstep(0.62, 0.98, h));
    sky = mix(sky, vec3(0.10, 0.07, 0.14), smoothstep(0.50, 0.20, h));

    vec3 sunDir = normalize(vec3(0.55, 0.14, 0.82));
    float sunDot = max(dot(rayW, sunDir), 0.0);
    float glowBoost = clamp(uIntensity * 80.0, 0.3, 2.5);
    float sunDisc = smoothstep(0.9965, 0.9992, sunDot);
    float sunHalo = pow(sunDot, 14.0) * 0.55 * glowBoost + pow(sunDot, 90.0) * 0.75;

    sky += vec3(1.0, 0.72, 0.42) * sunHalo;
    sky += vec3(1.0, 0.92, 0.78) * sunDisc * 1.3;

    if (rayW.y > 0.01) {
        vec2 cloudUv = rayW.xz / (rayW.y + 0.18) * (uScale * 0.22);
        cloudUv += vec2(uTime * uSpeed * 0.03, uTime * uSpeed * 0.015);
        float c = fbm(cloudUv);
        float cloudMask = smoothstep(0.46, 0.78, c) * smoothstep(0.01, 0.16, rayW.y);
        vec3 cloudBase = mix(midCol * 0.7, horizonCol * 1.05, pow(horizon, 1.5));
        vec3 cloudLit = cloudBase + vec3(1.0, 0.65, 0.35) * pow(sunDot, 6.0) * 0.45;
        sky = mix(sky, cloudLit, cloudMask * 0.72);
    }

    fragColor = vec4(clamp(sky, 0.0, 1.0), uAlpha);
}
