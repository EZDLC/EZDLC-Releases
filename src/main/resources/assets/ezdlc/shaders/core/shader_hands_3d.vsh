#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec2 texCoord0;
out vec4 vertexColor;
out vec3 viewPos;

void main() {
    texCoord0 = UV0;
    vertexColor = Color;

    if (UV2 == ivec2(16, 240) && Position.y >= -1000.0) {
        vec3 v = (ModelViewMat * vec4(Position, 1.0)).xyz;
        if (v.x > -2.0 && v.x < 2.0 && v.y > -3.0 && v.y < 1.6 && v.z > -5.0 && v.z < 1.5) {
            gl_Position = vec4(0.0, 0.0, 2.0, 1.0);
            viewPos = vec3(0.0);
            return;
        }
    }

    int y = int(round(Position.y));
    if (y <= -2000 && y > -3000) {
        int band = (-2000 - y) / 1000;
        vec3 local = Position;
        local.y += float(band * 1000 + 2500);
        vec4 clipPos = ProjMat * vec4(local, 1.0);
        clipPos.z *= 0.01;
        gl_Position = clipPos;
        viewPos = local;
        return;
    }

    vec4 pos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * pos;
    viewPos = pos.xyz;
}
