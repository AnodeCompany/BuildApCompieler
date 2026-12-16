shader_type spatial;
render_mode unshaded, cull_disabled, depth_draw_never;
uniform vec4 color : source_color = vec4(0.72, 0.76, 0.82, 0.35);
varying vec3 wp;
uniform vec4 roof_at[3]; // x, z, cos, sin
uniform vec4 roof_sz[3]; // полуширина, полуглубина, карниз, подъём
bool covered(vec3 p){
	for(int i=0;i<3;i++){
		vec2 d=p.xz-roof_at[i].xy;
		vec2 l=vec2(roof_at[i].z*d.x-roof_at[i].w*d.y, roof_at[i].w*d.x+roof_at[i].z*d.y);
		if(abs(l.x)<roof_sz[i].x && abs(l.y)<roof_sz[i].y && p.y<roof_sz[i].z+roof_sz[i].w*(1.0-abs(l.x)/roof_sz[i].x)) return true;
	}
	return false;
}
void vertex(){ wp=(MODEL_MATRIX*vec4(VERTEX,1.0)).xyz; }
void fragment(){
	if(covered(wp)) discard;
	ALBEDO=color.rgb; ALPHA=color.a;
}
