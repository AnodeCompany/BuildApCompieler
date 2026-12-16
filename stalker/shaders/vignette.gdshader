// Виньетка главного меню: четыре CSS-градиента из index.html, сложенные в одном шейдере.
shader_type canvas_item;

uniform vec2 rect_size = vec2(1280.0, 720.0);

vec4 layer(vec3 rgb, float a) { return vec4(rgb * a, a); }          // premultiplied
vec4 over(vec4 top, vec4 bottom) { return top + bottom * (1.0 - top.a); }

void fragment() {
	vec2 p = UV * rect_size;
	float w = rect_size.x;
	float h = rect_size.y;

	// linear-gradient(0deg, rgba(0,0,0,.65), transparent 25%)
	float a4 = 0.65 * (1.0 - clamp((h - p.y) / (0.25 * h), 0.0, 1.0));
	// linear-gradient(180deg, rgba(0,0,0,.45), transparent 28%)
	float a3 = 0.45 * (1.0 - clamp(p.y / (0.28 * h), 0.0, 1.0));
	// radial-gradient(130% 110% at 50% 45%, transparent 50%, rgba(0,0,0,.75) 100%)
	float t2 = length((p - vec2(0.5 * w, 0.45 * h)) / vec2(1.3 * w, 1.1 * h));
	float a2 = 0.75 * clamp((t2 - 0.5) / 0.5, 0.0, 1.0);
	// radial-gradient(34vmax 30vmax at 50% 62%, rgba(4,6,4,.55), transparent 100%)
	float vmax = max(w, h);
	float t1 = length((p - vec2(0.5 * w, 0.62 * h)) / vec2(0.34 * vmax, 0.30 * vmax));
	float a1 = 0.55 * (1.0 - clamp(t1, 0.0, 1.0));

	vec4 acc = layer(vec3(0.0), a4);
	acc = over(layer(vec3(0.0), a3), acc);
	acc = over(layer(vec3(0.0), a2), acc);
	acc = over(layer(vec3(4.0, 6.0, 4.0) / 255.0, a1), acc);
	COLOR = acc.a > 0.0001 ? vec4(acc.rgb / acc.a, acc.a) : vec4(0.0);
}
