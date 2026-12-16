shader_type sky;
uniform sampler2D noise : repeat_enable, filter_linear_mipmap;
uniform vec3 zenith = vec3(0.17, 0.32, 0.55);
uniform vec3 horizon = vec3(0.66, 0.7, 0.74);
uniform vec3 cloud_lit = vec3(0.9, 0.88, 0.85);
uniform vec3 cloud_dark = vec3(0.35, 0.37, 0.42);
uniform float cover = 0.4;
uniform float night = 0.0;
uniform float disc = 6.0;
void sky(){
	float h = max(EYEDIR.y, 0.0);
	vec3 col = mix(horizon, zenith, pow(h, 0.55));
	if (EYEDIR.y < 0.0) col = horizon;
	// звёзды (без мерцания), гаснут от облаков
	vec3 q = floor(EYEDIR * 260.0);
	float r = fract(sin(dot(q, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
	col += vec3(step(0.9965, r)) * smoothstep(0.05, 0.3, h) * night * (1.0 - cover * 0.9);
	vec2 uv = EYEDIR.xz / (h + 0.16) * 0.16 + TIME * 0.002;
	float c = texture(noise, uv).r * 0.65 + texture(noise, uv * 3.1).r * 0.25 + texture(noise, uv * 9.0).r * 0.1;
	float thr = mix(0.6, 0.3, cover);
	float cl = smoothstep(thr, thr + 0.22, c) * smoothstep(0.0, 0.12, h);
	vec3 ccol = mix(cloud_lit, cloud_dark, smoothstep(0.5, 0.85, c) * 0.6 + cover * 0.4);
	col = mix(col, ccol, cl);
	if (LIGHT0_ENABLED) {
		float s = max(dot(EYEDIR, LIGHT0_DIRECTION), 0.0);
		col += LIGHT0_COLOR * (pow(s, 900.0) * disc * (1.0 - cl * 0.8) + pow(s, 12.0) * 0.12 * (1.0 - cover * 0.6));
	}
	COLOR = col;
}
