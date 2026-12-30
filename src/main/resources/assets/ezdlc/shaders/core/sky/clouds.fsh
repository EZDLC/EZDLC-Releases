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
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 19.19);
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
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = rot * p * 2.03;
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
    vec3 zenith = mix(vec3(0.16, 0.34, 0.68), uColor * 0.75, 0.5);
    vec3 horizon = mix(vec3(0.62, 0.78, 0.94), mix(uColor, vec3(1.0), 0.45), 0.45);
    vec3 sky = mix(horizon, zenith, smoothstep(0.0, 0.8, max(up, 0.0)));
    sky = mix(sky, horizon * 0.45, smoothstep(0.0, -0.35, up));

    if (rayW.y > 0.0) {
        vec2 cloudUv = rayW.xz / (rayW.y + 0.16) * (uScale * 0.24);
        vec2 drift = vec2(uTime * uSpeed * 0.04, uTime * uSpeed * 0.02);
        float n1 = fbm(cloudUv + drift);
        float n2 = fbm(cloudUv * 1.9 - drift * 0.6);
        float density = smoothstep(0.42, 0.78, n1 * 0.7 + n2 * 0.35);
        float edgeMask = smoothstep(0.0, 0.14, rayW.y);
        float glowBoost = clamp(uIntensity * 85.0, 0.5, 2.0);

        vec3 cloudShadow = mix(zenith * 0.65, vec3(0.55, 0.62, 0.72), 0.5);
        vec3 cloudBright = mix(vec3(0.98, 0.98, 1.0), mix(uColor, vec3(1.0), 0.7), 0.35) * (0.85 + 0.15 * glowBoost);
        vec3 cloudCol = mix(cloudShadow, cloudBright, smoothstep(0.35, 0.85, n1));

        sky = mix(sky, cloudCol, density * edgeMask * 0.92);
    }

    fragColor = vec4(clamp(sky, 0.0, 1.0), uAlpha);
}
