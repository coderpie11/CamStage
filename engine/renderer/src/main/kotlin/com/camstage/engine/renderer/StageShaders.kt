package com.camstage.engine.renderer

internal const val HEADER = """#version 300 es
precision highp float;
in vec2 uv;
out vec4 color;
"""

internal const val BLUR = HEADER + """
uniform sampler2D src;
uniform vec2 stepUV, scaleUV;
void main(){
 vec2 p=(uv-.5)*scaleUV+.5;
 color=texture(src,p)*.227027;
 for(int i=1;i<=4;i++){
   float w=i==1?.1945946:i==2?.1216216:i==3?.054054:.016216;
   color+=w*(texture(src,p+stepUV*float(i))+texture(src,p-stepUV*float(i)));
 }
}
"""

internal const val FILL = HEADER + """
uniform sampler2D src,background;
uniform vec2 extent,pan;
uniform vec4 topEdge,bottomEdge,leftEdge,rightEdge,solid;
uniform int mode;
void main(){
 vec2 screen=vec2(uv.x,1.-uv.y);
 vec2 p=(screen*2.-1.-pan)/extent*.5+.5;
 vec4 bg=solid;
 if(mode==2){
   vec4 weights=pow(max(vec4(1.-screen.y,screen.y,1.-screen.x,screen.x),vec4(.001)),vec4(6.));
   bg=(weights.x*topEdge+weights.y*bottomEdge+weights.z*leftEdge+weights.w*rightEdge)/dot(weights,vec4(1));
 }
 if(mode==3) bg=texture(background,screen);
 if(mode==0) p=screen;
 color=bg;
 if(all(greaterThanEqual(p,vec2(0))) && all(lessThanEqual(p,vec2(1)))){
   vec4 fg=texture(src,p);
   color=vec4(fg.rgb+bg.rgb*(1.-fg.a),1.);
 }
}
"""

internal const val TRANSITION = HEADER + """
uniform sampler2D uFromTex,uToTex;
uniform float uProgress,uDirection,uAspect;
uniform int style;
vec4 a(vec2 p){return texture(uFromTex,p);}
vec4 b(vec2 p){return texture(uToTex,p);}
void main(){
 float t=uProgress,d=uDirection,s=sin(3.141593*t);
 vec2 p=uv,q=uv-.5,shift=vec2(d,0);
 if(t>=1. || style==0){color=b(p);return;}
 if(t<=0.){color=a(p);return;}
 float x=d>0.?p.x:1.-p.x, edge=1.-t;
 if(style==1) color=mix(a(.5+q/(1.+.16*t)),b(.5+q/(1.+.08*(1.-t))),t);
 else if(style==2){
   color=vec4(0);
   for(int i=-4;i<=4;i++){
     vec2 r=p+shift*(t+float(i)*s*.012);
     color+=(r.x>=0. && r.x<=1.?a(r):b(r-shift))/9.;
   }
 }else if(style==3 || style==6){
   vec2 r=p+shift*t*(style==6?.32:0.);
   vec4 back=a(.5+(r-.5)/(style==3?1.-.12*t:1.));
   if(style==3 && any(greaterThan(abs(q),vec2(.5*(1.-.12*t))))) back=vec4(0,0,0,1);
   back.rgb*=style==3?1.-.25*t:mix(.75,1.,smoothstep(0.,.045,edge-x));
   color=x>=edge?b(p-shift*edge):back;
 }else if(style==4){
   float dist=length(q*vec2(uAspect,1.)),radius=t*.5*length(vec2(uAspect,1.));
   color=mix(b(p),a(p),smoothstep(radius-fwidth(dist),radius+fwidth(dist),dist));
 }else if(style==5){
   color=vec4(0);float sum=0.;
   for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
     vec2 o=vec2(i,j);float w=exp(-dot(o,o)*.5);
     vec2 z=p+o*vec2(1./uAspect,1.)*.012*s;
     color+=w*mix(a(z),b(z),t);sum+=w;
   } color/=sum;
 }else if(style==7){
   vec2 r=.5+q/(1.-.45*t);
   color=any(greaterThan(abs(r-.5),vec2(.5)))?b(p):mix(a(r),b(p),t);
 }else if(style==8){
   float angle=t*1.5707963;
   vec3 normalA=vec3(-sin(angle),0,cos(angle));
   vec3 normalB=vec3(cos(angle),0,sin(angle));
   vec3 eye=vec3(0,0,6);
   vec3 ray=vec3(2.*x-1.,2.*q.y,-5.);
   // Dolly back slightly so the rotating corner stays inside the stage.
   eye.z+=.5*s;
   color=vec4(0,0,0,1);
   for(int face=0;face<2;face++){
     bool front=face==0;
     vec3 normal=front?normalA:normalB;
     float denom=dot(ray,normal);
     if(denom>=-.0001)continue;
     vec3 hit=eye+ray*((1.-dot(eye,normal))/denom);
     vec2 local=vec2(dot(hit,front?normalB:-normalA),hit.y);
     if(all(lessThanEqual(abs(local),vec2(1.0001)))){
       vec2 r=.5+.5*local*vec2(d,1.);
       color=(front?a(r):b(r))*vec4(vec3(.78+.22*normal.z),1.);
       break;
     }
   }
 }else{
   float offset=sign(q.x)*t*.5;
   color=abs(q.x)<abs(offset)?b(p):a(p-vec2(offset,0));
 }
}
"""
