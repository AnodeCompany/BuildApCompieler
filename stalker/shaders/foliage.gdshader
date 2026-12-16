shader_type spatial;
render_mode cull_disabled, depth_draw_opaque, diffuse_lambert_wrap;
uniform sampler2D tex : source_color, filter_linear_mipmap;
uniform vec3 tint = vec3(1.0);
uniform float sway = 0.12;
varying float shade;
void vertex(){
	vec3 w=(MODEL_MATRIX*vec4(VERTEX,1.0)).xyz;
	float k=1.0-UV.y;
	float d=distance((MODEL_MATRIX*vec4(0.0,0.0,0.0,1.0)).xyz,CAMERA_POSITION_WORLD);
	VERTEX*=1.0-smoothstep(26.0,42.0,d);  // вдали трава не мерцает
	VERTEX.x+=sin(TIME*1.3+w.x*0.4+w.z*0.3)*sway*k;
	VERTEX.z+=cos(TIME*0.9+w.z*0.5)*sway*0.6*k;
	NORMAL=normalize(mix(NORMAL,vec3(0,1,0),0.7));
	shade=0.55+0.45*k;
}
void fragment(){
	vec4 c=texture(tex,UV);
	ALBEDO=c.rgb*COLOR.rgb*shade*tint;
	ALPHA=c.a; ALPHA_SCISSOR_THRESHOLD=0.4;
	ROUGHNESS=0.95; SPECULAR=0.1;
	BACKLIGHT=ALBEDO*0.5;
	if(!FRONT_FACING) NORMAL=-NORMAL;
}
