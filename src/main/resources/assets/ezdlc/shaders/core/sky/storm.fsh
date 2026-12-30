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
        p = rot * p * 2.05;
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
    vec3 zenith = mix(vec3(0.05, 0.06, 0.09), uColor * 0.18, 0.35);
    vec3 horizon = mix(vec3(0.14, 0.17, 0.22), uColor * 0.32, 0.35);
    vec3 sky = mix(horizon, zenith, smoothstep(0.0, 0.75, max(up, 0.0)));
    sky = mix(sky, vec3(0.04, 0.045, 0.06), smoothstep(0.0, -0.35, up));

    if (rayW.y > -0.02) {
        vec2 cloudUv = rayW.xz / (max(rayW.y, 0.0) + 0.18) * (uScale * 0.26);
        vec2 drift = vec2(uTime * uSpeed * 0.06, uTime * uSpeed * 0.025);
        float c1 = fbm(cloudUv + drift);
        float c2 = fbm(cloudUv * 2.1 - drift * 0.7);
        float cloud = smoothstep(0.32, 0.82, c1 * 0.65 + c2 * 0.35);

        float flashCycle = floor(uTime * uSpeed * 0.45);
        float flashRand = hash21(vec2(flashCycle, 7.13));
        float flashLocal = fract(uTime * uSpeed * 0.45);
        float flash = step(0.65, flashRand) * exp(-flashLocal * 9.0) * (0.6 + 0.4 * sin(flashLocal * 45.0));

        vec2 flashCenter = vec2(hash21(vec2(flashCycle, 1.0)) - 0.5, hash21(vec2(flashCycle, 2.0)) - 0.5) * 1.4;
        float distFlash = length(rayW.xz - flashCenter);
        float lightning = flash * exp(-distFlash * 2.4) * clamp(uIntensity * 90.0, 0.4, 2.5);

        vec3 darkCloud = mix(vec3(0.07, 0.08, 0.11), vec3(0.18, 0.21, 0.27), c2);
        vec3 litCloud = mix(vec3(0.68, 0.78, 1.0), uColor, 0.35);
        vec3 stormCol = darkCloud + litCloud * lightning * (0.4 + 0.8 * c1);

        sky = mix(sky, stormCol, cloud * smoothstep(-0.02, 0.14, rayW.y) * 0.95);
    }

    fragColor = vec4(clamp(sky, 0.0, 1.0), uAlpha);
}
