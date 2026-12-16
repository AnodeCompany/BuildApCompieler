shader_type spatial;
uniform sampler2D concrete_a : source_color, repeat_enable, filter_linear_mipmap_anisotropic;
uniform sampler2D concrete_n : hint_normal, repeat_enable, filter_linear_mipmap_anisotropic;
uniform sampler2D noise : repeat_enable, filter_linear_mipmap;
uniform float wet : hint_range(0.0, 1.0) = 0.0; // 0 — сухо, 1 — после сильного дождя
uniform float snow = 0.0;
uniform float autumn = 0.0;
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
	vec2 p=wp.xz;
	float fade=1.0-smoothstep(20.0,60.0,length(VERTEX));  // вдали без мелкой ряби
	float n=texture(noise,p*0.035).r, f=texture(noise,p*0.31).r, g=texture(noise,p*1.7).r;
	// асфальтовая площадка и дорога, вокруг — земля
	float open=covered(vec3(p.x,0.5,p.y))?0.0:1.0;
	float road=max(1.0-smoothstep(9.0,11.0,length(p*vec2(1.0,0.8))+(n-0.5)*9.0),
		1.0-smoothstep(2.4,3.4,abs(p.x)+(f-0.5)*3.0));
	vec3 asphalt=texture(concrete_a,p*0.22).rgb*vec3(0.34,0.33,0.31)*(0.7+n*0.6);
	vec3 dirt=mix(vec3(0.045,0.033,0.02),vec3(0.13,0.11,0.055),f)*mix(1.0,0.6+g*0.8,fade);
	// лужи появляются только после дождя и занимают лишь самые низкие места
	float thr=mix(1.01,0.69,smoothstep(0.0,1.0,wet));
	float puddle=smoothstep(thr,thr+0.05,texture(noise,p*0.08+0.37).r)*step(0.02,wet)*open*(1.0-snow);
	vec3 col=mix(dirt,asphalt,road);
	col=mix(col,col*vec3(1.6,0.95,0.5),autumn*(1.0-road));
	col*=1.0-0.25*wet*open; // мокрая земля темнее
	col=mix(col,vec3(0.55,0.58,0.63)*(0.85+f*0.2),snow*open*mix(0.95,0.7,road));
	ALBEDO=mix(col,col*0.45,puddle);
	ROUGHNESS=mix(mix(0.94,0.7,wet),mix(0.35,0.04,fade),puddle);
	NORMAL_MAP=mix(texture(concrete_n,p*0.22).rgb,vec3(0.5,0.5,1.0),puddle);
	NORMAL_MAP_DEPTH=1.2*fade;
}
