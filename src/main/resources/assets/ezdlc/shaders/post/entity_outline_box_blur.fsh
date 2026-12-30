#version 330

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius;
};

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 oneTexel = 1.0 / InSize;
    vec2 sampleStep = oneTexel * BlurDir;

    float radius = clamp(Radius, 1.0, 16.0);
    float sigma = max(radius * 0.5, 0.5);
    float invTwoSigmaSq = 0.5 / (sigma * sigma);

    vec4 centerSample = texture(InSampler, texCoord);
    vec3 color = centerSample.rgb * centerSample.a;
    float coverage = centerSample.a;
    float total = 1.0;

    for (float i = 1.0; i <= radius; i += 2.0) {
        float iNext = i + 1.0;
        if (iNext <= radius) {
            float wA = exp(-i * i * invTwoSigmaSq);
            float wB = exp(-iNext * iNext * invTwoSigmaSq);
            float wSum = wA + wB;
            float offset = i + wB / wSum;

            vec4 sampleP = texture(InSampler, texCoord + sampleStep * offset);
            vec4 sampleM = texture(InSampler, texCoord - sampleStep * offset);

            color += (sampleP.rgb * sampleP.a + sampleM.rgb * sampleM.a) * wSum;
            coverage += (sampleP.a + sampleM.a) * wSum;
            total += 2.0 * wSum;
        } else {
            float w = exp(-i * i * invTwoSigmaSq);
            vec4 sampleP = texture(InSampler, texCoord + sampleStep * i);
            vec4 sampleM = texture(InSampler, texCoord - sampleStep * i);

            color += (sampleP.rgb * sampleP.a + sampleM.rgb * sampleM.a) * w;
            coverage += (sampleP.a + sampleM.a) * w;
            total += 2.0 * w;
        }
    }

    if (coverage <= 0.0001) {
        fragColor = vec4(0.0);
        return;
    }

    float normAlpha = coverage / max(total, 0.0001);
    fragColor = vec4(color / coverage, clamp(normAlpha, 0.0, 1.0));
}
