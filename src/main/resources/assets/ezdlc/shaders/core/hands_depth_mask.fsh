#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D DepthBeforeSampler;
uniform sampler2D DepthAfterSampler;

void main() {
    float depthBefore = texture(DepthBeforeSampler, texCoord).r;
    float depthAfter = texture(DepthAfterSampler, texCoord).r;

    float mask = (depthBefore - depthAfter > 0.00001) ? 1.0 : 0.0;
    fragColor = vec4(mask, mask, mask, mask);
}
