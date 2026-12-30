#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D Sampler0;

layout(std140) uniform GaussianBlurData {
    vec2 BlurDir;
    float Radius;
    float Unused;
    vec2 TexelSize;
    vec2 Unused2;
};

void main() {
    vec2 sampleStep = TexelSize * BlurDir;

    float radius = clamp(Radius, 1.0, 32.0);
    float sigma = max(radius * 0.45, 0.5);
    float invTwoSigmaSq = 0.5 / (sigma * sigma);

    float center = texture(Sampler0, texCoord).r;
    float coverage = center;
    float total = 1.0;

    for (float i = 1.0; i <= radius; i += 2.0) {
        float iNext = i + 1.0;
        if (iNext <= radius) {
            float wA = exp(-i * i * invTwoSigmaSq);
            float wB = exp(-iNext * iNext * invTwoSigmaSq);
            float wSum = wA + wB;
            float offset = i + wB / wSum;

            float sP = texture(Sampler0, clamp(texCoord + sampleStep * offset, vec2(0.0), vec2(1.0))).r;
            float sM = texture(Sampler0, clamp(texCoord - sampleStep * offset, vec2(0.0), vec2(1.0))).r;

            coverage += (sP + sM) * wSum;
            total += 2.0 * wSum;
        } else {
            float w = exp(-i * i * invTwoSigmaSq);
            float sP = texture(Sampler0, clamp(texCoord + sampleStep * i, vec2(0.0), vec2(1.0))).r;
            float sM = texture(Sampler0, clamp(texCoord - sampleStep * i, vec2(0.0), vec2(1.0))).r;

            coverage += (sP + sM) * w;
            total += 2.0 * w;
        }
    }

    float normAlpha = clamp(coverage / max(total, 0.0001), 0.0, 1.0);
    fragColor = vec4(normAlpha, normAlpha, normAlpha, normAlpha);
}
