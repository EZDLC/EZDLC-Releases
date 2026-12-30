#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 viewPos;

out vec4 fragColor;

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

float triNoise(vec3 p, vec3 w) {
    float r = 0.0;
    if (w.x > 0.01) r += noise(p.yz) * w.x;
    if (w.y > 0.01) r += noise(p.xz) * w.y;
    if (w.z > 0.01) r += noise(p.xy) * w.z;
    return r;
}

float triFbm(vec3 p, vec3 w) {
    float r = 0.0;
    if (w.x > 0.01) r += fbm(p.yz) * w.x;
    if (w.y > 0.01) r += fbm(p.xz) * w.y;
    if (w.z > 0.01) r += fbm(p.xy) * w.z;
    return r;
}

float triRidge(vec3 p, vec3 w) {
    float r = 0.0;
    if (w.x > 0.01) r += ridgeNoise(p.yz) * w.x;
    if (w.y > 0.01) r += ridgeNoise(p.xz) * w.y;
    if (w.z > 0.01) r += ridgeNoise(p.xy) * w.z;
    return r;
}

vec2 triPlanarUV(vec3 p, vec3 w) {
    return p.yz * w.x + p.xz * w.y + p.xy * w.z;
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    vec4 p0 = texelFetch(Sampler1, ivec2(0, 0), 0);
    int mode = int(round(p0.a * 255.0));
    float time = (round(p0.r * 255.0) * 65536.0 + round(p0.g * 255.0) * 256.0 + round(p0.b * 255.0)) * 0.001;

    vec4 color1 = texelFetch(Sampler1, ivec2(1, 0), 0);
    vec4 color2 = texelFetch(Sampler1, ivec2(2, 0), 0);
    vec4 color3 = texelFetch(Sampler1, ivec2(3, 0), 0);
    vec4 p1Raw = texelFetch(Sampler1, ivec2(4, 0), 0);
    float p1xScale = (mode == 3) ? 100.0 : 6.0;
    vec4 params1 = vec4(p1Raw.r * p1xScale, p1Raw.g * 6.0, p1Raw.b * 6.0, p1Raw.a * 6.0);
    vec4 params2 = texelFetch(Sampler1, ivec2(5, 0), 0);

    vec3 V = normalize(-viewPos);
    vec3 N = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    if (dot(N, V) < 0.0) {
        N = -N;
    }

    float NdotV = max(dot(N, V), 0.0);
    float fresnel3D = pow(1.0 - NdotV, 3.0);

    vec3 triW = abs(N);
    triW = pow(triW, vec3(4.0));
    triW /= (triW.x + triW.y + triW.z + 1e-5);

    vec3 finalColor = vec3(1.0);
    float finalAlpha = 1.0;

    if (mode == 1) {
        float speed = params1.x;
        float scale = params1.y;
        float crackWidth = params1.z;
        float heatGlow = params1.w;

        vec3 p3 = viewPos * scale * 1.6;
        vec2 uv = triPlanarUV(p3, triW);

        vec2 warp = vec2(
            fbm(uv * 1.1 + vec2(0.0, time * speed * 0.22)),
            fbm(uv * 1.1 + vec2(time * speed * 0.18, 4.3))
        ) - 0.5;

        vec2 minOff;
        float f1, f2;
        voronoi(uv + warp * 0.65, minOff, f1, f2);

        float crackDist = f2 - f1;
        float fw = max(fwidth(crackDist), 0.015);
        float crackW = max(0.035, crackWidth * 0.11);
        float crackCore = 1.0 - smoothstep(0.0, crackW * 0.38 + fw, crackDist);
        float crackMid = 1.0 - smoothstep(0.0, crackW + fw, crackDist);
        float crackBleed = 1.0 - smoothstep(0.0, crackW * 2.6 + fw, crackDist);

        float flow1 = triFbm(p3 * 1.4 - vec3(time * speed * 0.5, time * speed * 0.22, 0.0), triW);
        float flow2 = triFbm(p3 * 2.0 + vec3(0.0, -time * speed * 0.35, time * speed * 0.3), triW);
        float turbulence = flow1 * 0.55 + flow2 * 0.45;
        float pulse = sin(time * 2.8 + f1 * 4.0 + flow1 * 2.5) * 0.14 + 0.86;

        vec3 magma = mix(color1.rgb, color2.rgb, smoothstep(0.25, 0.85, turbulence));
        magma = mix(magma, vec3(1.0, 0.97, 0.84), crackCore * 0.88 * pulse);

        float rockH = triFbm(p3 * 2.2, triW);
        vec3 L1 = normalize(vec3(0.57735, 0.57735, 0.57735));
        float rockDiff = max(dot(N, L1), 0.0) * 0.65 + 0.35;
        float rockSpec = pow(max(dot(N, normalize(L1 + V)), 0.0), 16.0) * 0.22;

        vec3 rock = color3.rgb * (0.6 + 0.45 * rockH) * rockDiff + vec3(rockSpec) * color3.rgb;
        rock += color1.rgb * pow(crackBleed, 1.8) * 0.75 * pulse * (0.55 + 0.45 * NdotV);

        vec3 col = mix(rock, magma * (1.15 + 0.35 * pulse), crackMid);
        col += mix(color1.rgb, color2.rgb, 0.4) * fresnel3D * heatGlow * 0.9 * pulse;
        finalColor = clamp(col, 0.0, 1.0);
    } else if (mode == 2) {
        float speed = params1.x;
        float scale = params1.y;
        float starDensity = params1.z;
        float glow = params1.w;

        vec3 p3 = (viewPos - V * 0.06) * scale * 1.5;
        float t = time * speed * 0.22;

        vec2 p = triPlanarUV(p3, triW);
        vec2 q = vec2(fbm(p + vec2(0.0, t)), fbm(p + vec2(5.2, 1.3) - t * 0.7));
        vec2 r = vec2(fbm(p + 2.4 * q + vec2(1.7, 9.2) + t * 0.4), fbm(p + 2.4 * q + vec2(8.3, 2.8) - t * 0.3));
        float f = fbm(p + 2.0 * r);
        float filament = pow(clamp(1.0 - abs(f - 0.5) * 2.2, 0.0, 1.0), 2.2);

        vec3 col = mix(color1.rgb * 0.08, color1.rgb * 0.7, smoothstep(0.2, 0.85, f));
        col += color2.rgb * smoothstep(0.25, 0.95, length(q)) * 0.75;
        col += mix(color1.rgb, color2.rgb, 0.65) * filament * 0.85;

        vec2 sUv1 = triPlanarUV((viewPos - V * 0.04) * 9.0 * starDensity, triW);
        vec2 id1 = floor(sUv1);
        vec2 gv1 = fract(sUv1) - 0.5;
        vec2 d1 = gv1 - (hash22(id1) - 0.5) * 0.65;
        float r1 = length(d1);
        float fw1 = max(fwidth(r1), 0.03);
        float rnd1 = hash21(id1 + 3.1);
        float tw1 = sin(time * (2.5 + rnd1 * 6.0) + rnd1 * 6.28) * 0.4 + 0.6;
        float star1 = smoothstep(0.14 + fw1, 0.01, r1) * tw1;

        vec2 sUv2 = triPlanarUV((viewPos - V * 0.08) * 15.0 * starDensity, triW);
        vec2 id2 = floor(sUv2);
        vec2 gv2 = fract(sUv2) - 0.5;
        float r2 = length(gv2 - (hash22(id2) - 0.5) * 0.65);
        float fw2 = max(fwidth(r2), 0.04);
        float tw2 = sin(time * (3.5 + hash21(id2) * 5.0)) * 0.35 + 0.65;
        float star2 = smoothstep(0.11 + fw2, 0.01, r2) * tw2 * 0.6;

        col += color3.rgb * (star1 * 1.2 + star2);

        vec3 L1 = normalize(vec3(0.57735, 0.57735, 0.57735));
        float spec = pow(max(dot(N, normalize(L1 + V)), 0.0), 36.0) * 0.45;
        col += mix(color1.rgb, color2.rgb, 0.5) * fresnel3D * 1.2 * glow;
        col += vec3(spec);

        finalColor = clamp(col, 0.0, 1.0);
    } else if (mode == 3) {
        float density = params1.x;
        float speed = params1.y;
        float glitch = params1.z;
        float rimGlow = params1.w;
        float opacity = params2.x;

        float slice = floor(viewPos.y * 20.0);
        float gVal = hash21(vec2(slice, floor(time * 9.0)));
        float glitchShift = (gVal > 0.90) ? (hash21(vec2(slice, gVal)) - 0.5) * 0.03 * glitch : 0.0;

        float scanline = sin((viewPos.y + glitchShift) * density * 1.2 - time * speed * 12.0) * 0.5 + 0.5;
        scanline = pow(scanline, 1.6);

        float sweepPos = fract(time * speed * 0.35) * 1.2 - 0.8;
        float sweep = exp(-abs(viewPos.y - sweepPos) * 10.0) * 0.9;

        vec2 gUv = triPlanarUV(viewPos * 14.0, triW);
        vec2 grid = abs(fract(gUv) - 0.5);
        float gMax = max(grid.x, grid.y);
        float gFw = max(fwidth(gMax), 0.02);
        float gridLine = smoothstep(0.44 - gFw, 0.48 + gFw, gMax);

        vec3 col = mix(color1.rgb * 0.45, color2.rgb, scanline * 0.5 + gridLine * 0.35 + sweep * 0.65);
        col += color2.rgb * fresnel3D * 1.35 * rimGlow;
        col += color1.rgb * sweep * 0.5;

        finalColor = clamp(col, 0.0, 1.0);
        finalAlpha = clamp(opacity * (0.28 + fresnel3D * 0.85 + sweep * 0.4 + scanline * 0.15), 0.1, 1.0);
    } else if (mode == 5) {
        float speed = params1.x;
        float scale = params1.y;
        float intensity = params1.z;
        float branching = params1.w;

        vec3 p3 = viewPos * scale * 1.8;
        float r1 = triRidge(p3 + vec3(time * speed * 0.75, -time * speed * 0.45, 0.0), triW);
        float r2 = triRidge(p3 * 1.5 - vec3(time * speed * 0.9, 0.0, time * speed * 0.6) + vec3(4.1, 2.7, 1.3), triW);

        float bolt1 = pow(clamp(r1, 0.0, 1.0), 4.0);
        float bolt2 = pow(clamp(r2, 0.0, 1.0), 5.5) * branching * 0.75;
        float arcs = (bolt1 + bolt2) * intensity;

        float plasma = triFbm(p3 * 1.2 - vec3(0.0, time * speed * 0.4, 0.0), triW);
        float flicker = sin(time * 20.0 + plasma * 4.0) * 0.08 + 0.92;

        vec3 baseDark = color1.rgb * (0.14 + 0.35 * plasma);
        vec3 L1 = normalize(vec3(0.57735, 0.57735, 0.57735));
        baseDark += color1.rgb * pow(max(dot(N, normalize(L1 + V)), 0.0), 20.0) * 0.3;

        vec3 arcCol = mix(color1.rgb, color2.rgb, clamp(arcs * 0.85, 0.0, 1.0));
        arcCol = mix(arcCol, vec3(1.0), smoothstep(0.75, 1.4, arcs));

        vec3 col = (baseDark + arcCol * arcs * 1.15) * flicker;
        col += mix(color1.rgb, color2.rgb, 0.65) * fresnel3D * 1.25 * intensity;

        finalColor = clamp(col, 0.0, 1.0);
    } else if (mode == 6) {
        float scale = params1.x;
        float refrIdx = params1.y;
        float dispersion = params1.z;
        float sparkle = params1.w;

        vec2 p = triPlanarUV(viewPos * scale * 3.0, triW);
        vec2 minOff;
        float f1, f2;
        voronoi(p, minOff, f1, f2);

        vec3 facetN = normalize(N * 0.78 + vec3(minOff * 0.75 * refrIdx, 0.35));
        float edgeDist = f2 - f1;
        float fw = max(fwidth(edgeDist), 0.02);
        float facetEdge = pow(1.0 - smoothstep(0.0, 0.085 + fw, edgeDist), 2.2);

        vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
        vec3 L2 = vec3(-0.66667, 0.33333, 0.66667);
        float spec1 = pow(max(dot(facetN, normalize(L1 + V)), 0.0), 40.0);
        float spec2 = pow(max(dot(facetN, normalize(L2 + V)), 0.0), 24.0);

        float dispPhase = dot(facetN, V) * 4.0 + f1 * 3.0;
        vec3 prism = 0.5 + 0.5 * cos(vec3(0.0, 0.33, 0.67) * 6.28318 + dispPhase * dispersion);

        vec2 cellId = floor(p + minOff * 0.2);
        float sparkRnd = hash21(cellId);
        float spark = pow(max(0.0, sin(time * 3.5 + sparkRnd * 6.28)), 14.0) * step(0.55, sparkRnd) * sparkle;

        vec3 R = reflect(-V, facetN);
        vec3 env = mix(vec3(0.15, 0.12, 0.22), vec3(0.95, 0.95, 1.0), smoothstep(0.3, 0.7, R.y * 0.5 + 0.5));

        vec3 gemBody = color1.rgb * (0.35 + 0.65 * max(dot(facetN, V), 0.0)) + color1.rgb * env * 0.75;
        gemBody = mix(gemBody, gemBody * prism * 1.4, clamp(dispersion * 0.35, 0.0, 0.7));
        gemBody += color2.rgb * (facetEdge * 0.75 + spark * 1.15);
        gemBody += mix(vec3(1.0), color2.rgb, 0.4) * (spec1 * 1.55 + spec2 * 0.75);
        gemBody += mix(color1.rgb, color2.rgb, 0.5) * fresnel3D * 1.1;

        finalColor = clamp(gemBody, 0.0, 1.0);
    } else if (mode == 7) {
        float reflectStr = params1.x;
        float gloss = params1.y;
        float fresnelStr = params1.z;
        float brushStr = params1.w;

        vec2 bUv = triPlanarUV(viewPos * 5.0, triW);
        float brush = (noise(vec2(bUv.x * 5.5, bUv.y * 1.5)) - 0.5) * 0.1 * brushStr;
        vec3 Nm = normalize(N + vec3(brush, brush * 0.4, 0.0));

        vec3 R = reflect(-V, Nm);

        vec3 sky = vec3(0.95, 0.95, 1.0);
        vec3 ground = vec3(0.12, 0.12, 0.16);
        vec3 env = mix(ground, sky, smoothstep(0.35, 0.65, R.y * 0.5 + 0.5));
        env = mix(vec3(0.5), env, clamp(0.35 + reflectStr * 0.85, 0.0, 1.25));

        vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
        float spec1 = pow(max(dot(Nm, normalize(L1 + V)), 0.0), 24.0 * gloss);

        vec3 L2 = vec3(-0.66667, 0.33333, 0.66667);
        float spec2 = pow(max(dot(Nm, normalize(L2 + V)), 0.0), 12.0 * gloss);

        float NdotV_m = max(dot(Nm, V), 0.0);
        float fresnel = pow(1.0 - NdotV_m, 3.0);

        vec3 base = color1.rgb;
        vec3 reflection = base * env * 1.5;
        vec3 highlights = mix(vec3(1.0), color2.rgb, 0.35) * (spec1 * 1.8 + spec2 * 0.8);
        vec3 rim = mix(base, color2.rgb, 0.7) * fresnel * fresnelStr * 1.2;

        finalColor = clamp(base * 0.2 + reflection + highlights + rim, 0.0, 1.0);
    } else if (mode == 8) {
        float specStr = params1.x;
        float rimStr = params1.y;
        float aoStr = params1.z;

        vec3 key = vec3(0.426, 0.710, 0.554);
        vec3 fill = vec3(-0.569, -0.228, 0.790);

        float diffKey = pow(max(dot(N, key), 0.0) * 0.6 + 0.4, 1.3);
        float diffFill = max(dot(N, fill), 0.0) * 0.25;

        float ao = mix(1.0, clamp(N.y * 0.3 + 0.7, 0.35, 1.0), clamp(aoStr, 0.0, 1.5));

        vec3 H = normalize(key + V);
        float spec = pow(max(dot(N, H), 0.0), 16.0) * specStr;

        float rim = pow(1.0 - NdotV, 3.0) * rimStr;

        vec3 base = color1.rgb;
        vec3 diffuse = (diffKey * 0.75 + diffFill + 0.15) * ao * base;
        vec3 rimCol = mix(base, color2.rgb, 0.5) * rim * 1.5;
        finalColor = clamp(diffuse + mix(vec3(1.0), color2.rgb, 0.35) * spec + rimCol, 0.0, 1.0);
    }

    fragColor = vec4(finalColor, finalAlpha) * ColorModulator;
}
