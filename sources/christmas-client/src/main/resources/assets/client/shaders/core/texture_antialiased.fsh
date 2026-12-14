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

vec4 textureTint(vec2 uv) {
    float x = clamp(uv.x, 0.0, 1.0);
    float y = clamp(uv.y, 0.0, 1.0);
    if (x >= y) {
        return fragColors[0] * (1.0 - x) + fragColors[3] * (x - y) + fragColors[2] * y;
    }
    return fragColors[0] * (1.0 - y) + fragColors[2] * x + fragColors[1] * (y - x);
}

vec4 sampleAntialiased(vec2 uv) {
    vec2 dx = dFdx(uv);
    vec2 dy = dFdy(uv);
    vec4 sum = vec4(0.0);
    for (int row = 0; row < 4; row++) {
        for (int column = 0; column < 4; column++) {
            float ox = (float(column) - 1.5) * 0.25;
            float oy = (float(row) - 1.5) * 0.25;
            vec4 tap = texture(Sampler0, uv + dx * ox + dy * oy);
            sum.rgb += tap.rgb * tap.a;
            sum.a += tap.a;
        }
    }
    float alpha = sum.a * 0.0625;
    vec3 rgb = sum.a > 0.0001 ? sum.rgb / sum.a : vec3(0.0);
    return vec4(rgb, alpha);
}

void main() {
    vec4 color = sampleAntialiased(texCoord) * textureTint(fragCoord);
    if (color.a <= 0.001) discard;
    fragColor = color;
}
