#version 330

in vec2 texCoord;
in vec2 texelSize;

out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform ShaderHandsData {
    vec4 resolution;
    vec4 color1;
    vec4 color2;
    vec4 color3;
    vec4 params1;
    vec4 params2;
    vec4 aux;
};

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

vec2 hash22(vec2 p) {
    float n = sin(dot(p, vec2(127.1, 311.7)));
    float m = sin(dot(p, vec2(269.5, 183.3)));
    return fract(vec2(n, m) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i + vec2(0.0, 0.0)), hash21(i + vec2(1.0, 0.0)), u.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = rot * p * 2.0 + vec2(100.0);
        a *= 0.5;
    }
    return v;
}

void voronoi(vec2 p, out vec2 minOffset, out float f1, out float f2) {
    vec2 n = floor(p);
    vec2 f = fract(p);
    f1 = 8.0;
    f2 = 8.0;
    minOffset = vec2(0.0);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < f1) {
                f2 = f1;
                f1 = d;
                minOffset = r;
            } else if (d < f2) {
                f2 = d;
            }
        }
    }
    f1 = sqrt(f1);
    f2 = sqrt(f2);
}

vec3 adjustSaturation(vec3 color, float saturation) {
    float gray = dot(color, vec3(0.299, 0.587, 0.114));
    return mix(vec3(gray), color, saturation);
}

void maskGradient(vec2 uv, out float edge, out vec2 normal) {
    float l = texture(MaskSampler, uv - vec2(texelSize.x, 0.0)).r;
    float r = texture(MaskSampler, uv + vec2(texelSize.x, 0.0)).r;
    float d = texture(MaskSampler, uv - vec2(0.0, texelSize.y)).r;
    float u = texture(MaskSampler, uv + vec2(0.0, texelSize.y)).r;

    vec2 grad = vec2(l - r, d - u);
    edge = clamp((abs(grad.x) + abs(grad.y)) * 2.0, 0.0, 1.0);
    float len = length(grad);
    normal = (len < 0.001) ? vec2(0.0) : grad / len;
}

float ridgeNoise(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        float n = 1.0 - abs(noise(p) * 2.0 - 1.0);
        v += a * n * n;
        p = rot * p * 2.05 + vec2(37.2, 91.7);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec4 maskSample = texture(MaskSampler, texCoord);
    float maskValue = maskSample.r;
    if (maskValue < 0.5) {
        discard;
    }

    vec4 scene = texture(SceneSampler, texCoord);
    float edge;
    vec2 normal;
    maskGradient(texCoord, edge, normal);

    float time = resolution.z;
    int mode = int(round(resolution.w));
    float effectAlpha = aux.w;
    float aspect = resolution.x / max(resolution.y, 1.0);

    vec2 nXY = maskSample.gb * 2.0 - 1.0;
    float nLenSq = dot(nXY, nXY);
    float nZ = sqrt(max(0.0001, 1.0 - min(nLenSq, 0.9999)));
    vec3 geomN = normalize(vec3(nXY, nZ));
    float curvature = maskSample.a;
    float edgeCrease = clamp((curvature - 0.5) * 2.0, 0.0, 1.0);
    float cavityAO = clamp(1.0 - max(0.5 - curvature, 0.0) * 1.35, 0.45, 1.0);

    vec3 V = normalize(vec3((0.5 - texCoord) * vec2(aspect, 1.0) * 0.7, 1.0));
    float NdotV = max(dot(geomN, V), 0.0);
    float fresnel3D = pow(1.0 - NdotV, 2.8);

    vec3 resultColor = scene.rgb;

    if (mode == 0) {
        float edgeLens = edge;
        float t = 1.0 - edge;
        float bodyLens = clamp((t - 0.25) / 0.625, 0.0, 1.0);

        vec2 refrOffset = -normal * edgeLens * 0.008;
        refrOffset += vec2(-normal.y, normal.x) * bodyLens * 0.0012;
        refrOffset *= vec2(resolution.y / max(resolution.x, 1.0), 1.0) * max(params1.x, 0.1);

        vec2 blurUV = clamp(texCoord + refrOffset, 0.0, 1.0);
        vec3 glassColor = texture(BlurSampler, blurUV).rgb;
        glassColor = adjustSaturation(glassColor, aux.y);

        vec3 glassTint = color1.rgb;
        float glassAlpha = color1.a;
        if (color2.a > 0.01) {
            float gradPhase = clamp(texCoord.y + sin(time * 2.2 + texCoord.x * 2.5) * 0.25, 0.0, 1.0);
            glassTint = mix(color1.rgb, color2.rgb, gradPhase);
            glassAlpha = max(color1.a, color2.a);
        }

        if (glassAlpha > 0.01) {
            glassColor = mix(glassColor, glassTint, glassAlpha * 0.5);
        }

        float combinedLens = max(edgeLens, bodyLens);
        float innerOpacity = mix(0.88, 0.98, combinedLens);
        glassColor = mix(scene.rgb, glassColor, innerOpacity);
        glassColor = mix(glassColor, vec3(1.0), 0.04);

        float fresnel = edgeLens;
        float glare = fresnel * fresnel * 0.22;
        glassColor += vec3(glare * 0.55);

        vec3 outlineTint = (glassAlpha > 0.01) ? mix(vec3(1.0), glassTint, 0.25) : vec3(1.0);
        float outlineStrength = edge * aux.z;
        glassColor = mix(glassColor, outlineTint, outlineStrength * 0.72);
        glassColor += outlineTint * outlineStrength * 0.18;

        resultColor = clamp(glassColor, 0.0, 1.0);
    } else if (mode == 1) {
        float speed = params1.x;
        float scale = params1.y;
        float crackWidth = params1.z;
        float heatGlow = params1.w;

        vec2 p = geomN.xy * scale * 2.4;

        vec2 warp = vec2(
            fbm(p * 1.25 + vec2(0.0, time * speed * 0.22)),
            fbm(p * 1.25 + vec2(time * speed * 0.18, 4.3))
        ) - 0.5;
        vec2 warpedP = p + warp * 0.75;

        vec2 minOff;
        float f1, f2;
        voronoi(warpedP, minOff, f1, f2);

        float crackDist = f2 - f1;
        float crackW = max(0.025, crackWidth * 0.095);
        float crackCore = 1.0 - smoothstep(0.0, crackW * 0.32, crackDist);
        float crackMid = 1.0 - smoothstep(0.0, crackW, crackDist);
        float crackBleed = 1.0 - smoothstep(0.0, crackW * 2.5, crackDist);

        vec2 flowUv = p * 2.0 - V.xy * 0.15 + geomN.xy * 0.25;
        float flow1 = fbm(flowUv - vec2(time * speed * 0.65, time * speed * 0.3));
        float flow2 = fbm(flowUv * 1.6 + vec2(time * speed * 0.4, -time * speed * 0.5));
        float turbulence = flow1 * 0.55 + flow2 * 0.45;
        float pulse = sin(time * 2.8 + f1 * 4.5 + flow1 * 3.0) * 0.14 + 0.86;

        vec3 magma = mix(color1.rgb, color2.rgb, smoothstep(0.25, 0.85, turbulence));
        magma = mix(magma, vec3(1.0, 0.97, 0.84), crackCore * 0.88 * pulse);

        float rH = fbm(p * 4.2);
        vec3 L1 = normalize(vec3(0.57735, 0.57735, 0.57735));
        float rockDiff = max(dot(geomN, L1), 0.0) * 0.65 + 0.35;
        float rockSpec = pow(max(dot(geomN, normalize(L1 + V)), 0.0), 16.0) * 0.25;

        vec3 rock = color3.rgb * (0.55 + 0.5 * rH) * rockDiff * cavityAO + vec3(rockSpec) * color3.rgb;
        rock += color1.rgb * pow(crackBleed, 1.8) * 0.72 * pulse * (0.55 + 0.45 * NdotV);

        vec3 col = mix(rock, magma * (1.15 + 0.35 * pulse), crackMid);

        float rimMask = max(fresnel3D, pow(edge, 1.4) * 0.7) + edgeCrease * 0.3;
        col += mix(color1.rgb, color2.rgb, 0.4) * rimMask * heatGlow * 0.95 * pulse;

        resultColor = clamp(col, 0.0, 1.0);
    } else if (mode == 2) {
        float speed = params1.x;
        float scale = params1.y;
        float starDensity = params1.z;
        float glow = params1.w;

        vec2 p = (geomN.xy * 1.15 - V.xy * 0.25) * scale * 1.9;
        float t = time * speed * 0.22;

        vec2 q = vec2(
            fbm(p + vec2(0.0, t)),
            fbm(p + vec2(5.2, 1.3) - t * 0.7)
        );
        vec2 r = vec2(
            fbm(p + 2.6 * q + vec2(1.7, 9.2) + t * 0.45),
            fbm(p + 2.6 * q + vec2(8.3, 2.8) - t * 0.35)
        );
        float f = fbm(p + 2.2 * r);
        float filament = pow(clamp(1.0 - abs(f - 0.5) * 2.3, 0.0, 1.0), 2.2);

        vec3 deepSpace = mix(color1.rgb * 0.08, color1.rgb * 0.7, smoothstep(0.2, 0.85, f));
        deepSpace += color2.rgb * smoothstep(0.25, 0.95, length(q)) * 0.75;
        deepSpace += mix(color1.rgb, color2.rgb, 0.65) * filament * 0.85;
        deepSpace *= (0.75 + 0.25 * cavityAO);

        vec2 starUv1 = (geomN.xy * 0.9 - V.xy * 0.2) * (16.0 * starDensity);
        vec2 id1 = floor(starUv1);
        vec2 gv1 = fract(starUv1) - 0.5;
        vec2 d1 = gv1 - (hash22(id1) - 0.5) * 0.68;
        float r1 = length(d1);
        float rnd1 = hash21(id1 + 3.1);
        float tw1 = sin(time * (2.5 + rnd1 * 7.0) + rnd1 * 6.28) * 0.45 + 0.55;
        float star1 = smoothstep(0.09, 0.0, r1) * tw1;
        float flare = (0.0009 / (abs(d1.x) * abs(d1.y) + 0.0008)) * smoothstep(0.22, 0.0, r1) * step(0.82, rnd1) * tw1;

        vec2 starUv2 = (geomN.xy * 1.1 - V.xy * 0.3) * (28.0 * starDensity);
        vec2 id2 = floor(starUv2);
        vec2 gv2 = fract(starUv2) - 0.5;
        float r2 = length(gv2 - (hash22(id2) - 0.5) * 0.7);
        float tw2 = sin(time * (4.0 + hash21(id2) * 6.0)) * 0.4 + 0.6;
        float star2 = smoothstep(0.06, 0.0, r2) * tw2 * 0.65;

        deepSpace += color3.rgb * (star1 * 1.4 + flare * 0.9 + star2);

        vec3 L1 = normalize(vec3(0.57735, 0.57735, 0.57735));
        float spec = pow(max(dot(geomN, normalize(L1 + V)), 0.0), 36.0) * 0.5;
        deepSpace += mix(color1.rgb, color2.rgb, 0.5) * (fresnel3D * 1.2 + edgeCrease * 0.35 + pow(edge, 1.5) * 0.45) * glow;
        deepSpace += vec3(spec);

        resultColor = clamp(deepSpace, 0.0, 1.0);
    } else if (mode == 3) {
        float density = params1.x;
        float speed = params1.y;
        float glitch = params1.z;
        float rimGlow = params1.w;
        float opacity = params2.x;

        float slice = floor(texCoord.y * 28.0);
        float gVal = hash21(vec2(slice, floor(time * 9.0)));
        vec2 holoUv = texCoord;
        if (gVal > 0.90) {
            holoUv.x += (hash21(vec2(slice, gVal)) - 0.5) * 0.025 * glitch;
        }

        float scanline = sin((holoUv.y + geomN.y * 0.15) * density * 6.28318 - time * speed * 18.0) * 0.5 + 0.5;
        scanline = pow(scanline, 1.8);

        float sweepPos = fract(time * speed * 0.35);
        float sweep = exp(-abs(holoUv.y - sweepPos) * 20.0) * 0.9;

        vec2 warpedUv = geomN.xy * 0.55 + holoUv * 0.45;
        vec2 grid = abs(fract(warpedUv * vec2(aspect, 1.0) * 28.0) - 0.5);
        float gridLine = smoothstep(0.45, 0.49, max(grid.x, grid.y));

        vec2 aberr = geomN.xy * 0.006 + normal * 0.003;
        vec3 sc;
        sc.r = texture(SceneSampler, clamp(holoUv + aberr, 0.0, 1.0)).r;
        sc.g = texture(SceneSampler, clamp(holoUv, 0.0, 1.0)).g;
        sc.b = texture(SceneSampler, clamp(holoUv - aberr, 0.0, 1.0)).b;

        float holoMask = clamp(0.22 + fresnel3D * 0.85 + edgeCrease * 0.45 + sweep * 0.45, 0.0, 1.0);
        vec3 holoCol = mix(color1.rgb * 0.45, color2.rgb, scanline * 0.5 + gridLine * 0.35 + sweep * 0.65);
        holoCol += color2.rgb * (fresnel3D * 1.15 + edgeCrease * 0.5 + pow(edge, 1.3) * 0.45) * rimGlow;
        holoCol += color1.rgb * sweep * 0.5;

        vec3 col = mix(sc, holoCol, clamp(opacity * holoMask + opacity * 0.28, 0.0, 1.0));
        resultColor = clamp(col, 0.0, 1.0);
    } else if (mode == 5) {
        float speed = params1.x;
        float scale = params1.y;
        float intensity = params1.z;
        float branching = params1.w;

        vec2 p = geomN.xy * scale * 2.4;

        float r1 = ridgeNoise(p + vec2(time * speed * 0.85, -time * speed * 0.6));
        float r2 = ridgeNoise(p * 1.85 - vec2(time * speed * 1.1, time * speed * 0.75) + vec2(4.1, 2.7));

        float bolt1 = pow(clamp(r1, 0.0, 1.0), 4.5);
        float bolt2 = pow(clamp(r2, 0.0, 1.0), 6.5) * branching * 0.75;
        float arcs = (bolt1 + bolt2) * intensity;

        float plasma = fbm(p * 1.4 - vec2(0.0, time * speed * 0.5));
        float flicker = sin(time * 22.0 + plasma * 4.0) * 0.08 + 0.92;

        vec3 baseDark = color1.rgb * (0.14 + 0.35 * plasma) * cavityAO;
        vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
        baseDark += color1.rgb * pow(max(dot(geomN, normalize(L1 + V)), 0.0), 20.0) * 0.3;

        vec3 arcCol = mix(color1.rgb, color2.rgb, clamp(arcs * 0.85, 0.0, 1.0));
        arcCol = mix(arcCol, vec3(1.0), smoothstep(0.75, 1.4, arcs));

        vec3 col = (baseDark + arcCol * arcs * 1.15) * flicker;
        col += mix(color1.rgb, color2.rgb, 0.65) * (fresnel3D * 1.2 + edgeCrease * 0.45 + pow(edge, 1.3) * 0.45) * intensity;

        resultColor = clamp(col, 0.0, 1.0);
    } else if (mode == 6) {
        float scale = params1.x;
        float refrIdx = params1.y;
        float dispersion = params1.z;
        float sparkle = params1.w;

        vec2 p = geomN.xy * scale * 4.0;

        vec2 minOff;
        float f1, f2;
        voronoi(p, minOff, f1, f2);
        vec3 facetN = normalize(geomN * 0.75 + vec3(minOff * 1.25, 0.4));

        vec2 disp = facetN.xy * 0.02 * refrIdx;
        float dispAmt = 0.01 * dispersion;

        vec3 refracted;
        refracted.r = texture(SceneSampler, clamp(texCoord + disp + facetN.xy * dispAmt, 0.0, 1.0)).r;
        refracted.g = texture(SceneSampler, clamp(texCoord + disp, 0.0, 1.0)).g;
        refracted.b = texture(SceneSampler, clamp(texCoord + disp - facetN.xy * dispAmt, 0.0, 1.0)).b;

        float facetEdge = pow(1.0 - smoothstep(0.0, 0.075, f2 - f1), 2.5);

        vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
        vec3 L2 = vec3(-0.66667, 0.33333, 0.66667);
        float spec1 = pow(max(dot(facetN, normalize(L1 + V)), 0.0), 48.0);
        float spec2 = pow(max(dot(facetN, normalize(L2 + V)), 0.0), 28.0);

        vec2 cellId = floor(p + minOff * 0.2);
        float sparkRnd = hash21(cellId);
        float spark = pow(max(0.0, sin(time * 3.8 + sparkRnd * 6.28)), 18.0) * step(0.55, sparkRnd) * sparkle;

        vec3 gemBody = mix(refracted * color1.rgb * 1.35, color1.rgb * (0.4 + 0.6 * NdotV), 0.58);
        gemBody += color2.rgb * (facetEdge * 0.75 + spark * 1.3);
        gemBody += mix(vec3(1.0), color2.rgb, 0.4) * (spec1 * 1.65 + spec2 * 0.8);
        gemBody += mix(color1.rgb, color2.rgb, 0.5) * (fresnel3D * 1.05 + edgeCrease * 0.35);
        gemBody *= cavityAO;

        resultColor = clamp(gemBody, 0.0, 1.0);
    } else if (mode == 7) {
        float reflectStr = params1.x;
        float gloss = params1.y;
        float fresnelStr = params1.z;
        float brushStr = params1.w;

        float brush = (noise(vec2(geomN.x * 26.0 + geomN.y * 8.0, geomN.y * 6.0)) - 0.5) * 0.18 * brushStr;
        vec3 N = normalize(geomN + vec3(brush, brush * 0.5, 0.0));

        vec3 R = reflect(-V, N);

        vec3 sky = vec3(0.95, 0.95, 1.0);
        vec3 ground = vec3(0.12, 0.12, 0.16);
        vec3 studioEnv = mix(ground, sky, smoothstep(0.35, 0.65, R.y * 0.5 + 0.5));

        vec2 reflUV = clamp(texCoord + R.xy * 0.15 * reflectStr, 0.0, 1.0);
        vec3 sceneRefl = texture(BlurSampler, reflUV).rgb;
        vec3 envRefl = mix(studioEnv, sceneRefl, clamp(reflectStr * 0.28, 0.0, 0.35));

        vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
        float spec1 = pow(max(dot(N, normalize(L1 + V)), 0.0), 24.0 * gloss);

        vec3 L2 = vec3(-0.66667, 0.33333, 0.66667);
        float spec2 = pow(max(dot(N, normalize(L2 + V)), 0.0), 12.0 * gloss);

        float NdotV_m = max(dot(N, V), 0.0);
        float fresnel = pow(1.0 - NdotV_m, 3.0);

        vec3 metalBase = color1.rgb;
        vec3 reflection = metalBase * envRefl * 1.5;
        vec3 highlights = mix(vec3(1.0), color2.rgb, 0.3) * (spec1 * 1.8 + spec2 * 0.8);
        vec3 rim = mix(metalBase, color2.rgb, 0.7) * (fresnel * fresnelStr * 1.2 + edgeCrease * 0.35);

        vec3 col = (metalBase * 0.2 + reflection + highlights + rim) * cavityAO;
        resultColor = clamp(col, 0.0, 1.0);
    } else if (mode == 8) {
        float specStr = params1.x;
        float rimStr = params1.y;
        float aoStr = params1.z;

        vec3 key = vec3(0.426, 0.710, 0.554);
        vec3 fill = vec3(-0.569, -0.228, 0.790);

        float diffKey = pow(max(dot(geomN, key), 0.0) * 0.6 + 0.4, 1.3);
        float diffFill = max(dot(geomN, fill), 0.0) * 0.25;

        float ao = mix(1.0, clamp(geomN.y * 0.3 + 0.7, 0.35, 1.0), clamp(aoStr, 0.0, 1.5)) * cavityAO;

        vec3 H = normalize(key + V);
        float spec = pow(max(dot(geomN, H), 0.0), 16.0) * specStr;

        float rim = pow(1.0 - NdotV, 3.0) * rimStr;

        vec3 base = color1.rgb;
        vec3 diffuse = (diffKey * 0.75 + diffFill + 0.15) * ao * base;
        vec3 rimCol = mix(base, color2.rgb, 0.5) * rim * 1.5;
        resultColor = clamp(diffuse + mix(vec3(1.0), color2.rgb, 0.35) * spec + rimCol, 0.0, 1.0);
    }

    fragColor = vec4(mix(scene.rgb, resultColor, clamp(effectAlpha, 0.0, 1.0)), 1.0);
}
