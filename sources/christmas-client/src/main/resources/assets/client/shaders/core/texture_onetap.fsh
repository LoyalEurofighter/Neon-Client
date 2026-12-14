#version 150

in vec2 fragCoord;
in vec2 pixelCoord;
in vec2 texCoord;
in vec2 rectSize;
in vec4 cornerRadii;
in vec4 fragColors[4];
in float fragSmoothness;
in float guiScale;

out vec4 fragColor;

uniform sampler2D Sampler0;

float rdistTexture(vec2 pos, vec2 size, vec4 radius) {
    radius.xy = pos.x > 0.0 ? radius.xy : radius.wz;
    radius.x = pos.y > 0.0 ? radius.x : radius.y;
    vec2 value = abs(pos) - size + radius.x;
    return min(max(value.x, value.y), 0.0) + length(max(value, 0.0)) - radius.x;
}

float ralphaTexture(vec2 size, vec2 coord, vec4 radius, float smoothness) {
    vec2 center = size * 0.5;
    float dist = rdistTexture(center - coord * size, center - 1.0, radius);
    return 1.0 - smoothstep(1.0 - smoothness, 1.0, dist);
}

vec4 textureTint(vec2 uv) {
    float x = clamp(uv.x, 0.0, 1.0);
    float y = clamp(uv.y, 0.0, 1.0);
    if (x >= y) {
        return fragColors[0] * (1.0 - x) + fragColors[3] * (x - y) + fragColors[2] * y;
    }
    return fragColors[0] * (1.0 - y) + fragColors[2] * x + fragColors[1] * (y - x);
}

void main() {
    vec4 radius = vec4(cornerRadii.x, cornerRadii.w, cornerRadii.z, cornerRadii.y);
    float alpha = ralphaTexture(rectSize, fragCoord, radius, fragSmoothness);
    vec4 color = vec4(1.0, 1.0, 1.0, alpha) * texture(Sampler0, texCoord) * textureTint(fragCoord);
    if (color.a == 0.0) discard;
    fragColor = color;
}
