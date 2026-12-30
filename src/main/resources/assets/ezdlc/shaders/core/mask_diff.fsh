#version 330

in vec2 texCoord;

out vec4 fragColor;

uniform sampler2D BeforeSampler;
uniform sampler2D AfterSampler;
uniform sampler2D DepthBeforeSampler;
uniform sampler2D DepthAfterSampler;

layout(std140) uniform MaskData {
    vec4 params;
};

vec3 reconstructViewPos(vec2 uv, float depth, float aspect) {
    float z = 1.0 / max(1.0 - depth, 0.0001);
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc * vec2(aspect, 1.0) * 0.7 * z, -z);
}

void main() {
    float depthBefore = texture(DepthBeforeSampler, texCoord).r;
    float depthAfter = texture(DepthAfterSampler, texCoord).r;

    float depthDiff = depthBefore - depthAfter;
    float mask = 0.0;
    bool hasDepth = depthDiff > 0.00001;

    if (hasDepth) {
        mask = 1.0;
    } else {
        vec4 before = texture(BeforeSampler, texCoord);
        vec4 after = texture(AfterSampler, texCoord);

        vec3 d = abs(after.rgb - before.rgb);
        float maxD = max(max(d.r, d.g), d.b);
        float lumaDiff = abs(dot(after.rgb, vec3(0.299, 0.587, 0.114)) - dot(before.rgb, vec3(0.299, 0.587, 0.114)));
        float diff = max(maxD, lumaDiff);
        mask = clamp(smoothstep(0.004, 0.025, diff), 0.0, 1.0);
    }

    if (mask < 0.01) {
        fragColor = vec4(0.0, 0.5, 0.5, 0.5);
        return;
    }

    vec3 N = vec3(0.0, 0.0, 1.0);
    float curvature = 0.5;

    if (hasDepth && params.z > 0.5) {
        vec2 texel = 1.0 / max(params.xy, vec2(1.0));
        float aspect = params.x / max(params.y, 1.0);

        float dL = texture(DepthAfterSampler, texCoord - vec2(texel.x, 0.0)).r;
        float dR = texture(DepthAfterSampler, texCoord + vec2(texel.x, 0.0)).r;
        float dD = texture(DepthAfterSampler, texCoord - vec2(0.0, texel.y)).r;
        float dU = texture(DepthAfterSampler, texCoord + vec2(0.0, texel.y)).r;

        vec3 pC = reconstructViewPos(texCoord, depthAfter, aspect);
        vec3 pL = reconstructViewPos(texCoord - vec2(texel.x, 0.0), dL, aspect);
        vec3 pR = reconstructViewPos(texCoord + vec2(texel.x, 0.0), dR, aspect);
        vec3 pD = reconstructViewPos(texCoord - vec2(0.0, texel.y), dD, aspect);
        vec3 pU = reconstructViewPos(texCoord + vec2(0.0, texel.y), dU, aspect);

        vec3 dPdx = (abs(dR - depthAfter) < abs(depthAfter - dL)) ? (pR - pC) : (pC - pL);
        vec3 dPdy = (abs(dU - depthAfter) < abs(depthAfter - dD)) ? (pU - pC) : (pC - pD);

        vec3 rawN = cross(dPdx, dPdy);
        float lenN = length(rawN);
        if (lenN > 1e-6) {
            N = rawN / lenN;
            if (N.z < 0.0) {
                N = -N;
            }
        }

        float scale = max(abs(pC.z) * 0.04, 1e-4);
        float cX = (abs(dR - depthAfter) < 0.015 && abs(depthAfter - dL) < 0.015)
                ? (2.0 * pC.z - pL.z - pR.z) / scale : 0.0;
        float cY = (abs(dU - depthAfter) < 0.015 && abs(depthAfter - dD) < 0.015)
                ? (2.0 * pC.z - pD.z - pU.z) / scale : 0.0;
        curvature = clamp(0.5 + (cX + cY) * 0.35, 0.0, 1.0);
    }

    fragColor = vec4(mask, N.x * 0.5 + 0.5, N.y * 0.5 + 0.5, curvature);
}