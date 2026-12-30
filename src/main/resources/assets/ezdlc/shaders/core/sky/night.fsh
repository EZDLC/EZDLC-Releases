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

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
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
    vec3 zenith = mix(vec3(0.015, 0.02, 0.055), uColor * 0.12, 0.35);
    vec3 horizon = mix(vec3(0.05, 0.075, 0.16), uColor * 0.28, 0.45);
    vec3 sky = mix(horizon, zenith, smoothstep(0.0, 0.7, max(up, 0.0)));
    sky = mix(sky, vec3(0.01, 0.012, 0.03), smoothstep(0.0, -0.35, up));

    vec3 moonDir = normalize(vec3(-0.45, 0.36, 0.82));
    float moonDot = max(dot(rayW, moonDir), 0.0);
    float glowBoost = clamp(uIntensity * 85.0, 0.3, 2.2);
    float moonDisc = smoothstep(0.9982, 0.9994, moonDot);
    float moonHalo = pow(moonDot, 18.0) * 0.25 * glowBoost + pow(moonDot, 120.0) * 0.45;
    sky += mix(vec3(0.75, 0.85, 1.0), uColor, 0.25) * moonHalo;
    sky += vec3(0.92, 0.95, 1.0) * moonDisc;

    if (rayW.y > 0.02) {
        vec3 starCell = floor(rayW * (120.0 + uScale * 14.0));
        float rnd = hash31(starCell);
        if (rnd > 0.992) {
            float twinkle = 0.55 + 0.45 * sin(uTime * uSpeed * 2.2 + rnd * 120.0);
            float fade = smoothstep(0.02, 0.22, rayW.y);
            sky += mix(vec3(0.85, 0.90, 1.0), uColor, 0.2) * twinkle * fade * (0.45 + 0.55 * (rnd - 0.992) * 125.0);
        }
    }

    fragColor = vec4(clamp(sky, 0.0, 1.0), uAlpha);
}
