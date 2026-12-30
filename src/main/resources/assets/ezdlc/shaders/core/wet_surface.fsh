#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D SkyHeightSampler;

layout(std140) uniform WetData {
    mat4 uViewMatrix;
    mat4 uProjectionMatrix;
    mat4 uInverseProjectionMatrix;
    mat4 uInverseViewMatrix;
    vec4 uParams;
    vec4 uSettings;
    vec4 uExtra;
    vec4 uSkyColor;
    vec4 uFogColor;
    vec4 uSkyGrid;
    vec4 uRippleParams;
};

#define u_Resolution (uParams.xy)
#define u_Time (uParams.z)
#define u_Wetness (uParams.w)
#define u_PuddleCoverage (uSettings.x)
#define u_ReflectionStrength (uSettings.y)
#define u_MaxDistance (uSettings.z)
#define u_RippleStrength (uSettings.w)
#define u_RainAmount (uExtra.x)
#define u_ReflectionSteps (int(uExtra.y))
#define u_Ripples (int(uExtra.z))
#define u_Ambient (uExtra.w)
#define u_SkyRgb (uSkyColor.rgb)
#define u_LightningFlash (uSkyColor.w)
#define u_FogRgb (uFogColor.rgb)
#define u_WindSpeed (uFogColor.w)
#define u_GridOriginX (uSkyGrid.x)
#define u_GridOriginZ (uSkyGrid.y)
#define u_GridSize (uSkyGrid.z)
#define u_SkyCheck (uSkyGrid.w)
#define u_RippleSize (uRippleParams.x)
#define u_RippleSpeed (uRippleParams.y)
#define u_RippleDensity (uRippleParams.z)
#define u_RippleWidth (uRippleParams.w)
#define u_SceneTexture SceneSampler
#define u_DepthTexture DepthSampler
#define vUv texCoord

const int MAX_REFLECTION_STEPS = 64;
const int MAX_BISECT_STEPS = 6;

float saturate(float value) {
    return clamp(value, 0.0, 1.0);
}

vec2 safeUv(vec2 uv) {
    return clamp(uv, vec2(0.001), vec2(0.999));
}

float luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

float interleavedGradientNoise(vec2 pixel) {
    vec3 magic = vec3(0.06711056, 0.00583715, 52.9829189);
    return fract(magic.z * fract(dot(pixel, magic.xy)));
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float puddleNoise(vec2 p) {
    vec2 wrapP = mod(p, 2048.0);
    float value = valueNoise(wrapP) * 0.54;
    value += valueNoise(wrapP * 2.07 + vec2(17.7, 4.3)) * 0.28;
    value += valueNoise(wrapP * 4.19 + vec2(-8.1, 13.2)) * 0.13;
    value += valueNoise(wrapP * 8.31 + vec2(5.4, -19.6)) * 0.05;
    return value;
}

vec3 reconstructViewPosition(vec2 uv, float depth) {
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = uInverseProjectionMatrix * clip;
    float invW = abs(view.w) > 0.000001 ? 1.0 / view.w : 1.0;
    return view.xyz * invW;
}

vec3 reconstructWorldPosition(vec3 viewPosition) {
    return (uInverseViewMatrix * vec4(viewPosition, 1.0)).xyz;
}

vec3 reconstructViewNormal(vec2 uv, vec3 centerPosition, float distanceToCamera, out float edgeConfidence) {
    vec2 texel = 1.0 / max(u_Resolution, vec2(1.0));

    float depthL = texture(u_DepthTexture, safeUv(uv - vec2(texel.x, 0.0))).r;
    float depthR = texture(u_DepthTexture, safeUv(uv + vec2(texel.x, 0.0))).r;
    float depthD = texture(u_DepthTexture, safeUv(uv - vec2(0.0, texel.y))).r;
    float depthU = texture(u_DepthTexture, safeUv(uv + vec2(0.0, texel.y))).r;

    vec3 posL = reconstructViewPosition(uv - vec2(texel.x, 0.0), min(depthL, 0.999999));
    vec3 posR = reconstructViewPosition(uv + vec2(texel.x, 0.0), min(depthR, 0.999999));
    vec3 posD = reconstructViewPosition(uv - vec2(0.0, texel.y), min(depthD, 0.999999));
    vec3 posU = reconstructViewPosition(uv + vec2(0.0, texel.y), min(depthU, 0.999999));

    vec3 rightA = posR - centerPosition;
    vec3 rightB = centerPosition - posL;
    vec3 upA = posU - centerPosition;
    vec3 upB = centerPosition - posD;

    float lenSqRA = dot(rightA, rightA);
    float lenSqRB = dot(rightB, rightB);
    float lenSqUA = dot(upA, upA);
    float lenSqUB = dot(upB, upB);

    vec3 tangentX = (lenSqRA > 1.0e-12 && (lenSqRA < lenSqRB || lenSqRB <= 1.0e-12)) ? rightA : rightB;
    vec3 tangentY = (lenSqUA > 1.0e-12 && (lenSqUA < lenSqUB || lenSqUB <= 1.0e-12)) ? upA : upB;

    float minJumpSq = max(min(lenSqRA, lenSqRB), min(lenSqUA, lenSqUB));
    float stepLimit = max(0.075, distanceToCamera * 0.055);
    edgeConfidence = 1.0 - smoothstep(stepLimit * stepLimit, stepLimit * stepLimit * 9.0, minJumpSq);

    vec3 normal = cross(tangentX, tangentY);
    float normalLength = length(normal);
    if (normalLength <= 1.0e-10 || isnan(normalLength)) {
        edgeConfidence = 0.0;
        return vec3(0.0);
    }
    normal /= normalLength;
    if (dot(normal, -centerPosition) < 0.0) normal = -normal;
    return normal;
}

float sampleCellExposure(ivec2 cell, float worldY) {
    int maxIdx = int(u_GridSize) - 1;
    vec4 data = texelFetch(SkyHeightSampler, clamp(cell, ivec2(0), ivec2(maxIdx)), 0);
    if (data.a < 0.5) {
        return 1.0;
    }
    float roofY = floor(data.r * 255.0 + 0.5) * 256.0 + floor(data.g * 255.0 + 0.5) - 2048.0;
    return smoothstep(roofY - 1.65, roofY - 1.00, worldY);
}

float sampleSkyExposure(vec3 worldPos) {
    if (u_SkyCheck < 0.5) {
        return 1.0;
    }
    vec2 local = worldPos.xz - vec2(u_GridOriginX, u_GridOriginZ);
    float margin = min(min(local.x, u_GridSize - 1.0 - local.x), min(local.y, u_GridSize - 1.0 - local.y));
    if (margin <= 0.0) {
        return 1.0;
    }
    vec2 centered = local - vec2(0.5);
    ivec2 p0 = ivec2(floor(centered));
    vec2 f = fract(centered);

    float e00 = sampleCellExposure(p0, worldPos.y);
    float e10 = sampleCellExposure(p0 + ivec2(1, 0), worldPos.y);
    float e01 = sampleCellExposure(p0 + ivec2(0, 1), worldPos.y);
    float e11 = sampleCellExposure(p0 + ivec2(1, 1), worldPos.y);
    float exposure = mix(mix(e00, e10, f.x), mix(e01, e11, f.x), f.y);

    float borderBlend = smoothstep(0.0, 4.0, margin);
    return mix(1.0, exposure, borderBlend);
}

float cellRipple(vec2 worldXZ, float scale, float speed, vec2 offset, mat2 rot) {
    if (u_RippleDensity <= 0.001) {
        return 0.0;
    }
    vec2 grid = (rot * worldXZ) * (scale / max(u_RippleSize, 0.25)) + offset;
    vec2 cell = floor(grid);
    vec2 local = fract(grid) - 0.5;
    float seed = hash21(cell + offset * 3.7);
    float timePhase = u_Time * speed * u_RippleSpeed + seed;
    float cycle = floor(timePhase);
    if (hash21(cell + vec2(cycle * 1.37, -cycle * 2.13) + offset) > u_RippleDensity) {
        return 0.0;
    }

    vec2 center = vec2(
        hash21(cell + vec2(3.1, 7.9) + cycle * 0.17),
        hash21(cell + vec2(11.7, -5.3) - cycle * 0.23)
    );
    center = (center - 0.5) * 0.54;

    float phase = fract(timePhase);
    float radius = phase * 0.74;
    float distanceToDrop = length(local - center);
    float ringDistance = distanceToDrop - radius;
    float invWidth = 1.0 / max(u_RippleWidth, 0.3);
    float envelope = exp(-abs(ringDistance) * (18.0 * invWidth)) * (1.0 - phase) * (1.0 - phase * 0.4);
    float wave = sin(ringDistance * (28.0 * invWidth));
    return wave * envelope * smoothstep(0.02, 0.16, phase);
}

float rippleHeight(vec2 worldXZ) {
    vec2 wrapXZ = mod(worldXZ, 2048.0);
    float windShift = u_Time * (0.45 + u_WindSpeed * 0.65);

    float waves = sin(wrapXZ.x * 2.4 + wrapXZ.y * 1.1 + windShift * 1.45) * 0.45
                + sin(wrapXZ.x * -1.7 + wrapXZ.y * 2.9 - windShift * 1.18) * 0.35
                + sin(wrapXZ.x * 4.3 + wrapXZ.y * -3.6 + windShift * 1.95) * 0.20;
    waves *= 0.004 * (0.55 + saturate(u_WindSpeed * 0.35));

    const mat2 rotA = mat2(0.8660, -0.5000, 0.5000, 0.8660);
    const mat2 rotB = mat2(0.6428,  0.7660, -0.7660, 0.6428);
    const mat2 rotC = mat2(-0.3420, 0.9397, -0.9397, -0.3420);

    float rings = cellRipple(wrapXZ, 0.42, 0.52, vec2(1.7, 8.2), rotA);
    rings += cellRipple(wrapXZ, 0.69, 0.66, vec2(-4.3, 2.6), rotB) * 0.62;
    rings += cellRipple(wrapXZ, 1.07, 0.81, vec2(9.1, -6.4), rotC) * 0.36;
    return waves + rings * 0.38;
}

vec3 rippleNormalView(vec2 worldXZ, float distanceFade, out float centerHeight, out float slopeMag) {
    float epsilon = 0.032;
    float center = rippleHeight(worldXZ);
    centerHeight = center;
    float dx = (rippleHeight(worldXZ + vec2(epsilon, 0.0)) - center) / epsilon;
    float dz = (rippleHeight(worldXZ + vec2(0.0, epsilon)) - center) / epsilon;
    float amount = u_RippleStrength * mix(0.35, 1.05, saturate(u_RainAmount)) * distanceFade;
    vec2 grad = vec2(dx, dz) * amount;
    slopeMag = length(grad);
    vec3 worldNormal = normalize(vec3(-grad.x, 1.0, -grad.y));
    return normalize(mat3(uViewMatrix) * worldNormal);
}

vec2 projectPosition(vec3 position, out float valid) {
    if (position.z >= -0.04) {
        valid = 0.0;
        return vUv;
    }
    vec4 clip = uProjectionMatrix * vec4(position, 1.0);
    if (clip.w <= 0.00001) {
        valid = 0.0;
        return vUv;
    }
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    vec2 inside = step(vec2(0.0015), uv) * step(uv, vec2(0.9985));
    valid = inside.x * inside.y;
    return safeUv(uv);
}

vec2 traceReflection(vec3 origin, vec3 rayDirection, vec3 surfaceNormal, float distanceToCamera,
                     out float hitMask, out float hitDistance, out float isSkyHit) {
    int maxSteps = clamp(u_ReflectionSteps, 4, MAX_REFLECTION_STEPS);
    int bisectCount = maxSteps >= 28 ? 6 : (maxSteps >= 18 ? 5 : 4);

    vec3 rayOrigin = origin + surfaceNormal * max(0.014, distanceToCamera * 0.0012);
    float maxTraceDistance = min(56.0, u_MaxDistance * 0.92);

    hitMask = 0.0;
    hitDistance = maxTraceDistance;
    isSkyHit = 0.0;

    if (rayOrigin.z >= -0.05) {
        return vUv;
    }

    float traceDist = maxTraceDistance;
    if (rayDirection.z > 1.0e-4) {
        traceDist = min(traceDist, (-0.10 - rayOrigin.z) / rayDirection.z);
    }
    if (traceDist <= 0.05) {
        return vUv;
    }
    vec3 endView = rayOrigin + rayDirection * traceDist;

    vec4 startClip = uProjectionMatrix * vec4(rayOrigin, 1.0);
    vec4 endClip = uProjectionMatrix * vec4(endView, 1.0);
    if (startClip.w <= 1.0e-5 || endClip.w <= 1.0e-5) {
        return vUv;
    }

    float startInvW = 1.0 / startClip.w;
    float endInvW = 1.0 / endClip.w;
    vec2 startUv = startClip.xy * startInvW * 0.5 + 0.5;
    vec2 endUv = endClip.xy * endInvW * 0.5 + 0.5;
    float startZOverW = rayOrigin.z * startInvW;
    float endZOverW = endView.z * endInvW;

    vec2 deltaUv = endUv - startUv;
    float maxT = 1.0;
    if (deltaUv.x > 1.0e-6) maxT = min(maxT, (0.9985 - startUv.x) / deltaUv.x);
    else if (deltaUv.x < -1.0e-6) maxT = min(maxT, (0.0015 - startUv.x) / deltaUv.x);
    if (deltaUv.y > 1.0e-6) maxT = min(maxT, (0.9985 - startUv.y) / deltaUv.y);
    else if (deltaUv.y < -1.0e-6) maxT = min(maxT, (0.0015 - startUv.y) / deltaUv.y);
    maxT = clamp(maxT, 0.0, 1.0);

    if (maxT <= 0.001 || length(deltaUv * maxT) < 0.001) {
        return vUv;
    }

    float tStep = maxT / float(maxSteps);
    float prevT = 0.0;
    float prevRayZ = rayOrigin.z;
    float t = tStep * 0.5;
    bool wasBehind = false;
    vec2 lastUv = startUv;

    for (int i = 0; i < MAX_REFLECTION_STEPS; i++) {
        if (i >= maxSteps || t > maxT) break;

        vec2 rayUv = safeUv(startUv + deltaUv * t);
        lastUv = rayUv;

        float invW = mix(startInvW, endInvW, t);
        float rayZ = mix(startZOverW, endZOverW, t) / invW;

        float sceneDepth = texture(u_DepthTexture, rayUv).r;
        float edge = min(min(rayUv.x, rayUv.y), min(1.0 - rayUv.x, 1.0 - rayUv.y));
        float edgeFade = smoothstep(0.0, 0.16, edge);

        if (sceneDepth >= 0.999995) {
            if (!wasBehind && (t > tStep * 0.6 || length(rayUv - vUv) > 0.004)) {
                hitMask = edgeFade;
                hitDistance = maxTraceDistance;
                isSkyHit = 1.0;
                return rayUv;
            }
        } else {
            vec3 scenePosition = reconstructViewPosition(rayUv, sceneDepth);
            float depthDelta = scenePosition.z - rayZ;
            float heightAboveSurface = dot(scenePosition - origin, surfaceNormal);
            float stepZSpan = abs(rayZ - prevRayZ);
            float thickness = max(0.22, stepZSpan * 1.65 + abs(rayZ) * 0.025);

            if (heightAboveSurface > 0.012 && depthDelta > 0.0 && depthDelta < thickness) {
                float loT = prevT;
                float hiT = t;
                vec2 bestUv = rayUv;
                vec3 bestScenePos = scenePosition;
                float bestDelta = depthDelta;

                for (int b = 0; b < MAX_BISECT_STEPS; b++) {
                    if (b >= bisectCount) break;
                    float midT = 0.5 * (loT + hiT);
                    vec2 midUv = safeUv(startUv + deltaUv * midT);
                    float midInvW = mix(startInvW, endInvW, midT);
                    float midZ = mix(startZOverW, endZOverW, midT) / midInvW;
                    float midDepth = texture(u_DepthTexture, midUv).r;

                    if (midDepth >= 0.999995) {
                        loT = midT;
                    } else {
                        vec3 midScene = reconstructViewPosition(midUv, midDepth);
                        float midDelta = midScene.z - midZ;
                        if (midDelta > 0.0) {
                            hiT = midT;
                            bestUv = midUv;
                            bestScenePos = midScene;
                            bestDelta = midDelta;
                        } else {
                            loT = midT;
                        }
                    }
                }

                if (bestDelta < thickness * 1.15) {
                    float bestEdge = min(min(bestUv.x, bestUv.y), min(1.0 - bestUv.x, 1.0 - bestUv.y));
                    float bestEdgeFade = smoothstep(0.0, 0.16, bestEdge);
                    hitMask = bestEdgeFade * (1.0 - smoothstep(0.0, thickness, bestDelta) * 0.25);
                    hitDistance = length(bestScenePos - origin);
                    return bestUv;
                }
            } else if (depthDelta >= thickness && heightAboveSurface > 0.012) {
                wasBehind = true;
            } else {
                wasBehind = false;
            }
        }

        prevT = t;
        prevRayZ = rayZ;
        t += tStep;
    }

    return lastUv;
}

vec3 sampleReflection(vec2 uv, float blurPixels, float puddleCore, float isSkyHit, int qualitySteps) {
    vec2 centerUv = safeUv(uv);
    float centerDepth = texture(u_DepthTexture, centerUv).r;
    vec3 centerColor = texture(u_SceneTexture, centerUv).rgb;

    float effectiveBlur = isSkyHit > 0.5 ? max(blurPixels, 1.45) : blurPixels;
    if (effectiveBlur <= 0.18) {
        return centerColor;
    }

    vec2 texel = 1.0 / max(u_Resolution, vec2(1.0));
    float anisoY = mix(2.55, 1.08, puddleCore);
    vec2 radius = vec2(texel.x * effectiveBlur, texel.y * effectiveBlur * anisoY);

    int taps = qualitySteps >= 28 ? 8 : (qualitySteps >= 18 ? 6 : 4);

    const vec2 disk[8] = vec2[](
        vec2(-0.7071,  0.7071),
        vec2( 0.7071,  0.7071),
        vec2(-0.7071, -0.7071),
        vec2( 0.7071, -0.7071),
        vec2( 0.0000,  1.0000),
        vec2( 0.0000, -1.0000),
        vec2( 0.9600,  0.1800),
        vec2(-0.9600, -0.1800)
    );

    vec3 accum = centerColor * 0.35;
    float totalWeight = 0.35;

    for (int i = 0; i < 8; i++) {
        if (i >= taps) break;
        vec2 p = disk[i];
        float ringScale = (i < 4) ? 0.55 : 1.0;
        vec2 sampleUv = safeUv(centerUv + p * radius * ringScale);

        float tapDepth = texture(u_DepthTexture, sampleUv).r;
        float weight = 1.0;
        if (isSkyHit > 0.5) {
            weight = tapDepth >= 0.99999 ? 1.0 : 0.12;
        } else {
            weight = exp(-abs(tapDepth - centerDepth) * 48.0);
        }

        vec3 tapColor = texture(u_SceneTexture, sampleUv).rgb;
        accum += tapColor * weight;
        totalWeight += weight;
    }

    return accum / max(totalWeight, 0.001);
}

vec3 computeSkyFallback(vec3 worldReflect) {
    float skyUp = saturate(worldReflect.y);
    float upFactor = clamp(worldReflect.y * 0.5 + 0.5, 0.0, 1.0);
    float ambientFactor = clamp(u_Ambient, 0.18, 1.0);

    vec3 worldSky = max(u_SkyRgb, vec3(0.03));
    vec3 worldFog = max(u_FogRgb, vec3(0.03));

    vec3 stormyTint = vec3(0.36, 0.42, 0.50) * ambientFactor;
    vec3 zenithColor = mix(worldSky, stormyTint * 1.18, 0.32);
    vec3 horizonColor = mix(worldFog, stormyTint * 0.92, 0.28);
    vec3 groundAmbient = horizonColor * 0.48;

    vec2 cloudCoord = worldReflect.xz / max(0.22, abs(worldReflect.y) + 0.16);
    float cloudPattern = puddleNoise(cloudCoord * 0.45 + vec2(u_Time * 0.035, -u_Time * 0.02));
    float cloudMask = smoothstep(0.42, 0.78, cloudPattern) * skyUp;
    zenithColor = mix(zenithColor, zenithColor * 0.78 + vec3(0.06, 0.07, 0.09) * ambientFactor, cloudMask * 0.65);

    vec3 skyColor = mix(horizonColor, zenithColor, pow(skyUp, 0.72));
    vec3 envFallback = mix(groundAmbient, skyColor, upFactor);

    if (u_LightningFlash > 0.001) {
        vec3 flashColor = vec3(0.76, 0.85, 1.0) * u_LightningFlash * (0.35 + 0.65 * skyUp);
        envFallback += flashColor * (0.55 + 0.45 * cloudMask);
    }

    return envFallback;
}

void main() {
    vec4 original = texture(u_SceneTexture, vUv);
    float depth = texture(u_DepthTexture, vUv).r;
    if (depth >= 0.999995) {
        fragColor = original;
        return;
    }

    vec3 viewPosition = reconstructViewPosition(vUv, depth);
    float distanceToCamera = length(viewPosition);
    if (isnan(distanceToCamera) || isinf(distanceToCamera) || distanceToCamera > u_MaxDistance || distanceToCamera < 0.25) {
        fragColor = original;
        return;
    }

    float edgeConfidence = 1.0;
    vec3 viewNormal = reconstructViewNormal(vUv, viewPosition, distanceToCamera, edgeConfidence);
    if (dot(viewNormal, viewNormal) < 0.5 || edgeConfidence <= 0.005) {
        fragColor = original;
        return;
    }

    vec3 worldNormal = normalize(mat3(uInverseViewMatrix) * viewNormal);
    float upwardMask = smoothstep(0.44, 0.79, worldNormal.y);
    if (upwardMask <= 0.002) {
        fragColor = original;
        return;
    }

    float flatSnap = smoothstep(0.945, 0.990, worldNormal.y);
    if (flatSnap > 0.001) {
        worldNormal = normalize(mix(worldNormal, vec3(0.0, 1.0, 0.0), flatSnap * 0.92));
        viewNormal = normalize(mat3(uViewMatrix) * worldNormal);
    }

    vec3 worldPosition = reconstructWorldPosition(viewPosition);
    float skyExposure = sampleSkyExposure(worldPosition);
    if (skyExposure <= 0.002) {
        fragColor = original;
        return;
    }

    vec2 texel = 1.0 / max(u_Resolution, vec2(1.0));
    float centerLuma = luminance(original.rgb);
    float avgNeighborLuma = 0.25 * (
        luminance(texture(u_SceneTexture, safeUv(vUv + vec2(texel.x, 0.0))).rgb) +
        luminance(texture(u_SceneTexture, safeUv(vUv - vec2(texel.x, 0.0))).rgb) +
        luminance(texture(u_SceneTexture, safeUv(vUv + vec2(0.0, texel.y))).rgb) +
        luminance(texture(u_SceneTexture, safeUv(vUv - vec2(0.0, texel.y))).rgb)
    );
    float crevice = clamp((avgNeighborLuma - centerLuma) * 2.2, -0.08, 0.08);

    float macroNoise = puddleNoise(worldPosition.xz * 0.058);
    float midNoise = puddleNoise(worldPosition.xz * 0.165 + vec2(31.4, -12.7));
    float microGrain = valueNoise(mod(worldPosition.xz * 1.35 + vec2(-9.2, 14.8), 2048.0));
    float puddleField = macroNoise * 0.68 + midNoise * 0.24 + microGrain * 0.08 - crevice * 0.45;

    float threshold = mix(0.78, 0.36, saturate(u_PuddleCoverage));
    float puddle = smoothstep(threshold - 0.085, threshold + 0.065, puddleField);
    float puddleCore = smoothstep(0.32, 0.82, puddle);
    float dampRim = saturate(smoothstep(threshold - 0.22, threshold + 0.02, puddleField) - puddle * 0.35);

    float rangeFade = 1.0 - smoothstep(u_MaxDistance * 0.72, u_MaxDistance, distanceToCamera);
    float nearFade = smoothstep(0.25, 0.72, distanceToCamera);
    float wetFilm = mix(0.38, 1.0, puddle) + dampRim * 0.14;
    float wetMask = saturate(upwardMask * skyExposure * edgeConfidence * rangeFade * nearFade * wetFilm * u_Wetness);
    if (wetMask <= 0.002) {
        fragColor = original;
        return;
    }

    vec3 reflectionNormal = viewNormal;
    float rippleHighlight = 0.0;
    float rippleSlope = 0.0;
    if (u_Ripples == 1) {
        float rippleDistFade = 1.0 - smoothstep(10.0, 34.0, distanceToCamera);
        if (rippleDistFade > 0.005) {
            float centerHeight = 0.0;
            float slopeMag = 0.0;
            vec3 rippled = rippleNormalView(worldPosition.xz, rippleDistFade, centerHeight, slopeMag);
            if (dot(viewNormal, rippled) < 0.0) rippled = -rippled;
            float rippleMix = saturate((0.06 + puddleCore * 0.56) * u_RippleStrength * rippleDistFade);
            reflectionNormal = normalize(mix(viewNormal, rippled, rippleMix));
            rippleHighlight = max(centerHeight, 0.0) * rippleDistFade * (0.25 + puddleCore * 0.75);
            rippleSlope = slopeMag * rippleDistFade * puddleCore;
        }
    }

    vec3 viewToCamera = normalize(-viewPosition);
    float noV = dot(reflectionNormal, viewToCamera);
    if (noV < 0.05) {
        reflectionNormal = normalize(reflectionNormal + viewToCamera * (0.05 - noV));
        noV = 0.05;
    }

    vec3 incident = normalize(viewPosition);
    vec3 reflectedDirection = normalize(reflect(incident, reflectionNormal));
    float rDotN = dot(reflectedDirection, viewNormal);
    if (rDotN < 0.05) {
        reflectedDirection = normalize(reflectedDirection - viewNormal * (rDotN - 0.05));
    }

    float rayHit = 0.0;
    float hitDistance = u_MaxDistance;
    float isSkyHit = 0.0;
    vec2 rayUv = traceReflection(viewPosition, reflectedDirection, viewNormal, distanceToCamera,
                                 rayHit, hitDistance, isSkyHit);

    float contactHardening = smoothstep(0.15, 7.5, hitDistance);
    float dampRoughness = mix(0.75, 3.35, contactHardening);
    float puddleRoughness = mix(0.15, 0.58, contactHardening) + rippleSlope * 0.55;
    float roughness = mix(dampRoughness, puddleRoughness, puddleCore);

    vec3 ssrColor = vec3(0.0);
    if (rayHit > 0.001) {
        ssrColor = sampleReflection(rayUv, roughness, puddleCore, isSkyHit, u_ReflectionSteps);
        ssrColor *= mix(1.0, 0.86, isSkyHit);
    }

    vec3 worldReflect = normalize(mat3(uInverseViewMatrix) * reflectedDirection);
    vec3 envFallback = computeSkyFallback(worldReflect);

    vec3 reflectedColor = mix(envFallback, ssrColor, rayHit);

    float reflLuma = luminance(reflectedColor);
    float emissiveBoost = smoothstep(0.82, 1.0, reflLuma) * (1.0 - isSkyHit * rayHit * 0.7);
    reflectedColor *= 1.0 + emissiveBoost * 0.14;
    reflectedColor = mix(reflectedColor, reflectedColor * vec3(0.95, 0.985, 1.05), 0.24);

    float fresnelAngle = pow(1.0 - saturate(noV), 3.2);
    float puddleFresnel = mix(0.36, 0.94, fresnelAngle);
    float dampFresnel = mix(0.08, 0.54, fresnelAngle);
    float effectiveFresnel = mix(dampFresnel, puddleFresnel, puddleCore);

    float darkening = saturate(wetMask * (0.20 + puddle * 0.15 + dampRim * 0.08));
    vec3 wetBase = original.rgb * (1.0 - darkening);
    wetBase = max(wetBase, original.rgb * 0.55);
    float wetLuma = luminance(wetBase);
    wetBase = mix(vec3(wetLuma), wetBase, 1.15);
    wetBase *= vec3(0.955, 0.985, 1.03);

    float reflectionAmount = saturate(wetMask * effectiveFresnel * u_ReflectionStrength * 0.72);
    reflectionAmount = min(reflectionAmount, 0.92);

    vec3 color = mix(original.rgb, wetBase, saturate(wetMask * 0.94));
    color = mix(color, reflectedColor, reflectionAmount);

    float specularPop = smoothstep(0.65, 1.0, reflLuma) * wetMask * (0.02 + effectiveFresnel * 0.08);
    color += reflectedColor * specularPop * saturate(u_ReflectionStrength * 0.65);

    float ambientFactor = clamp(u_Ambient, 0.2, 1.0);
    vec3 rimTint = mix(vec3(0.03, 0.045, 0.068), u_SkyRgb * 0.09, 0.45) * (ambientFactor + u_LightningFlash * 0.9);
    color += rimTint * fresnelAngle * wetMask * (0.28 + puddleCore * 0.72);
    color += (vec3(0.18, 0.22, 0.28) + u_LightningFlash * 0.35) * rippleHighlight * wetMask * 0.045 * ambientFactor;

    if (isnan(color.r) || isnan(color.g) || isnan(color.b) || isinf(color.r) || isinf(color.g) || isinf(color.b)) {
        fragColor = original;
        return;
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), max(original.a, 1.0));
}
