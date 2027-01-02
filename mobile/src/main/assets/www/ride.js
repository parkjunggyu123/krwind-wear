'use strict';
/* 경로 다시 보기: 바다·하늘·길·타는 사람을 폰 안에서 그린다 (WebGL + 글자용 캔버스). 지도 조각과 인터넷을 쓰지 않는다 */
const Ride = (() => {
  const mix = (a, b, t) => a + (b - a) * t, cl = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x)), ss = (a, b, x) => { x = cl((x - a) / (b - a)); return x * x * (3 - 2 * x); };
  const unit = v => { const l = Math.hypot(...v) || 1; return v.map(q => q / l); }, rgb = (c, a = 1) => `rgba(${c.map(Math.round).join()},${a})`;
  const HEAT = [[0, [70, 214, 255]], [.36, [64, 232, 170]], [.66, [255, 214, 64]], [1, [255, 92, 60]]];
  const heat = q => { q = cl(q); let i = 1; while (i < 3 && q > HEAT[i][0]) i++; const a = HEAT[i - 1], b = HEAT[i], t = cl((q - a[0]) / (b[0] - a[0])); return a[1].map((c, k) => mix(c, b[1][k], t)); };
  /* 모델이 없는 종목은 사람 대신 동그란 표시로 보여 준다 */
  const MESH = { Windsurf: 'surf_w', Windfoil: 'foil', Wingfoil: 'wing', SUP: 'sup', Surf: 'surf', Wakesurf: 'surf', Kite: 'kite' };
  const SUN = 'const vec3 sun=vec3(.6232,.7438,.2412);', NOISE = `
float h(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float n(vec2 p){vec2 i=floor(p),q=fract(p);q=q*q*(3.-2.*q);return mix(mix(h(i),h(i+vec2(1,0)),q.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),q.x),q.y);}`;
  const VS2 = 'attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}';
  const SEA = `precision highp float;uniform vec3 e,f,r,up;uniform float F,t,sh,sc;uniform vec2 R;${SUN}${NOISE}
float fb(vec2 p){float a=.5,s=0.;for(int i=0;i<4;i++){s+=a*n(p);p=mat2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
vec3 sky(vec3 d){float y=max(d.z,0.);vec3 c=mix(vec3(1.,.80,.58),vec3(.38,.66,.84),smoothstep(0.,.16,y));c=mix(c,vec3(.05,.25,.50),smoothstep(.1,.75,y));float s=max(dot(d,sun),0.);return c+vec3(1.,.72,.38)*(pow(s,10.)*.32+pow(s,900.)*2.);}
vec3 cloud(vec3 d,vec3 c){if(d.z>.015){vec2 q=d.xy/(d.z+.09);float m=fb(q*.9+t*.012);float v=smoothstep(.50,.78,m)*smoothstep(.015,.14,d.z);c=mix(c,mix(vec3(.97,.86,.78),vec3(1.),n(q*4.6)),v*.72);}return c;}
float wv(vec2 p){float a=n(p*.045+vec2(t*.35,t*.10));a+=n(p*.11+vec2(-t*.5,t*.42))*.55;a+=n(p*.27+vec2(t*.8,-t*.6))*.28;a+=n(p*.7+vec2(t*1.2,t*.9))*.13;return a;}
void main(){vec2 p=(gl_FragCoord.xy-vec2(.5,.5-sh)*R)/F;vec3 d=normalize(f+r*p.x+up*p.y),c;
if(d.z<-.0006){float L=-e.z/d.z/sc;vec2 q=e.xy/sc+d.xy*L;float s=1./(1.+L*.0035),E=.8+L*.004;float a=wv(q),bx=wv(q+vec2(E,0.))-a,by=wv(q+vec2(0.,E))-a;vec3 N=normalize(vec3(-bx*2.*s/E,-by*2.*s/E,1.));
vec3 rf=reflect(d,N);rf.z=abs(rf.z);float fr=.04+.96*pow(1.-max(dot(-d,N),0.),5.);vec3 deep=mix(vec3(.012,.22,.31),vec3(.02,.42,.47),smoothstep(.55,1.35,a)*s+.22*n(q*.006));
c=mix(deep,sky(rf)*.92,clamp(fr,0.,.9));c+=vec3(1.,.83,.55)*pow(max(dot(rf,sun),0.),220.)*1.5;c+=vec3(1.)*smoothstep(1.50,1.72,a)*.34*s;c=mix(c,sky(normalize(vec3(d.xy,.012))),1.-exp(-L*.00021));}
else c=cloud(d,sky(d));gl_FragColor=vec4(pow(c,vec3(.95)),1.);}`;
  const CAMV = 'uniform vec3 e,f,r,up;uniform vec4 P;vec4 pj(vec3 w){vec3 d=w-e;float z=dot(d,f);return vec4(dot(d,r)*P.x,dot(d,up)*P.y-P.z*z,z*1.0-P.w,z);}';
  const PATHV = `${CAMV}attribute vec3 a;attribute vec2 o;attribute vec4 c;uniform float w;varying vec4 C;varying float D;void main(){C=c/255.;D=a.z;gl_Position=pj(vec3(a.xy+o*w,.05));}`;
  const PATHF = 'precision mediump float;varying vec4 C;varying float D;uniform float u,al;void main(){if(D>u)discard;gl_FragColor=vec4(C.rgb,al);}';
  const WAKEV = `${CAMV}attribute vec2 a;uniform vec3 pos;uniform vec2 hd;uniform float K;varying vec2 q;void main(){q=a;vec2 g=a*K;gl_Position=pj(vec3(pos.xy+hd*g.x+vec2(-hd.y,hd.x)*g.y,.04));}`;
  const WAKEF = `precision highp float;varying vec2 q;uniform float t,kind;${NOISE}void main(){float b=-q.x,w=.10+b*mix(.13,.075,kind),y=abs(q.y);float ed=exp(-pow((y-w)/(.05+b*.022),2.))*.8,mid=(1.-smoothstep(w*.5,w,y))*mix(.75,.35,kind);
float f=n(vec2(q.x*5.+t*9.,q.y*9.))*.6+n(vec2(q.x*13.+t*22.,q.y*21.))*.5;float a=(ed+mid)*smoothstep(.30,.78,f)*exp(-max(b,0.)*.16)*smoothstep(-.9,.3,b)*(1.-smoothstep(11.,14.,b));gl_FragColor=vec4(.93,.98,1.,a);}`;
  const RIDV = `${CAMV}attribute vec4 a;attribute vec3 N;attribute float sh;attribute vec4 c;uniform vec3 pos;uniform vec2 hd;uniform vec4 T;uniform float K,refl,t,side;uniform vec2 sw;varying vec3 n,w,l;varying vec4 C;varying float ao;
void main(){vec3 p=a.xyz/4000.,m=N/127.;p.y*=side;m.y*=side;float z0=T.w;float b=smoothstep(z0+.35,z0+1.25,p.z)*sw.x;float cb=cos(b),sb=sin(b);vec3 o=vec3(-.1,0.,z0+.75);vec3 k=p-o;if(sw.x!=0.){p=o+vec3(k.x*cb+k.z*sb,k.y,k.z*cb-k.x*sb);m=vec3(m.x*cb+m.z*sb,m.y,m.z*cb-m.x*sb);}l=p;
float cr=cos(T.x),sr=sin(T.x);p=vec3(p.x,p.y*cr-p.z*sr,p.y*sr+p.z*cr);m=vec3(m.x,m.y*cr-m.z*sr,m.y*sr+m.z*cr);float cp=cos(T.y),sp=sin(T.y);p=vec3(p.x*cp+p.z*sp,p.y,p.z*cp-p.x*sp);m=vec3(m.x*cp+m.z*sp,m.y,m.z*cp-m.x*sp);p.z+=T.z;
if(refl>.5){p.y+=sin(p.z*9.+t*7.)*.035*p.z;p.x+=sin(p.z*6.-t*5.)*.03*p.z;}l.z=p.z;vec3 q=vec3(p.xy,refl>.5?-p.z:p.z);if(refl>.5)m.z=-m.z;vec3 g=vec3(hd*q.x+vec2(-hd.y,hd.x)*q.y,q.z);n=vec3(hd*m.x+vec2(-hd.y,hd.x)*m.y,m.z);w=pos+g*K;C=c;ao=sh/255.;gl_Position=pj(w);}`;
  const RIDF = `precision highp float;varying vec3 n,w,l;varying vec4 C;varying float ao;uniform vec3 e;uniform float refl,fade,alt;${SUN}
float ln(float x,float c,float w){return 1.-smoothstep(w*.55,w,abs(x-c));}
void main(){if(refl>.5&&l.z<0.)discard;float mt=floor(C.a+.5);vec3 k=C.rgb/255.,N=normalize(n),V=normalize(e-w);float al=1.;if(dot(N,V)<0.)N=-N;
if(mt>2.5){float u=k.r,v=k.g,top=smoothstep(.52,.56,k.b);vec3 a1=vec3(.06,.64,.67),a2=alt>.5?vec3(1.,.48,.18):vec3(1.,.82,.25);vec3 d=vec3(.97,.97,.95);float nz=u+v*v*.05;d=mix(d,a1,smoothstep(.715,.719,nz));d=mix(d,vec3(.99),smoothstep(.868,.872,nz));d=mix(d,a2,smoothstep(.885,.889,nz));d=mix(d,a1,1.-smoothstep(.066,.070,u));float pad=smoothstep(.17,.174,u)*(1.-smoothstep(.62,.624,u))*(1.-smoothstep(.70,.72,v));d=mix(d,vec3(.13,.19,.25)*(.9+.2*step(.5,fract(u*40.))),pad);k=mix(vec3(.90,.93,.94),d,top);mt=1.;}else if(mt>1.5){float u=k.r,v=k.g;if(k.b<.5){vec3 top=mix(vec3(1.,.80,.22),vec3(1.,.36,.12),smoothstep(.36,.95,v));k=top;float band=smoothstep(.0,.012,v-(.30+.16*u));k=mix(vec3(.97),k,band);float win=step(v,.30+.16*u-.03)*step(.16,u)*step(.09,v);k=mix(k,vec3(.62,.80,.86),win);al=mix(.97,.52,win);
float tl=step(.60+.20*v,u)*step(.36+.16*u,v);k=mix(k,vec3(.06,.64,.66),tl);float nv=max(max(step(v,.055),step(.955,v)),step(u,.10+.10*v));k=mix(k,vec3(.07,.16,.23),nv);al=mix(al,1.,nv);
float s=max(max(ln(v,.15-.02*u,.007),ln(v,.315-.02*u,.007)),max(ln(v,.47,.007),max(ln(v,.62+.02*u,.007),max(ln(v,.76+.03*u,.008),ln(v,.89+.03*u,.009)))));s=max(s,ln(u,.985,.014));k=mix(k,vec3(.08,.15,.21),s*.85);al=max(al,s);}
else{float y=abs(v*2.-1.),k0=k.b;k=mix(vec3(.98,.98,.96),vec3(1.,.74,.18),smoothstep(.50,.51,y+u*.10));k=mix(k,vec3(.05,.62,.65),smoothstep(.74,.75,y+u*.06));float win=step(.75,k0)*step(.10,y)*step(y,.36)*step(.26,u)*step(u,.66);k=mix(k,vec3(.60,.80,.87),win);al=mix(.97,.5,win);float s=max(ln(u,.985,.016),max(ln(y,.43-u*.05,.008),ln(y,.68-u*.05,.008)));k=mix(k,vec3(.08,.15,.21),s*.8);al=max(al,s);}}
k=pow(k,vec3(2.2));float df=max(dot(N,sun),0.),wr=max(dot(N,sun)*.5+.5,0.);vec3 amb=mix(vec3(.20,.36,.41),vec3(.56,.68,.82),N.z*.5+.5);vec3 L=amb*.98*mix(.30,1.,ao)+vec3(1.,.86,.66)*(df*1.02+wr*.30)*mix(.45,1.,ao);vec3 c=k*L;
if(mt>1.5)c+=k*vec3(1.,.82,.55)*max(-dot(N,sun),0.)*1.1+k*.16;vec3 H=normalize(sun+V);float sp=mt>.5&&mt<1.5?pow(max(dot(N,H),0.),70.)*.9:mt>1.5?pow(max(dot(N,H),0.),40.)*.22:pow(max(dot(N,H),0.),22.)*.10;float fr=pow(1.-max(dot(N,V),0.),4.);c+=vec3(1.,.9,.75)*sp*ao+vec3(.55,.70,.82)*fr*(mt>.5&&mt<1.5?.45:.30)*ao;
c=pow(c/(1.+c*.22),vec3(1./2.2));if(refl>.5){c=mix(c,vec3(.03,.36,.42),.45);al*=.42*(1.-smoothstep(.2,3.6,l.z));}else if(l.z<.02){float z=-l.z;c=mix(c,vec3(.02,.34,.40),.55);al*=.55*(1.-smoothstep(0.,.55,z));}gl_FragColor=vec4(c,al*fade);}`;
  const dec = s => { const b = atob(s), a = new Uint8Array(b.length); for (let i = 0; i < a.length; i++) a[i] = b.charCodeAt(i); return a; };

  /* o: {gl, cv, pts:[[x,y,속도,거리,시각]], top, sport, wind(바람이 불어오는 쪽 단위벡터), title, sub, day, name, unit 등} */
  class R {
    constructor(glc, cv) {
      this.glc = glc; this.cv = cv; this.g = cv.getContext('2d'); const gl = this.gl = glc.getContext('webgl', { antialias: true, alpha: false, preserveDrawingBuffer: false }); if (!gl) throw new Error('3D를 쓸 수 없는 폰이에요');
      const pg = (v, f) => { const p = gl.createProgram(); for (const [t, s] of [[gl.VERTEX_SHADER, v], [gl.FRAGMENT_SHADER, f]]) { const o = gl.createShader(t); gl.shaderSource(o, s); gl.compileShader(o); if (!gl.getShaderParameter(o, gl.COMPILE_STATUS) && !gl.isContextLost()) throw new Error(gl.getShaderInfoLog(o)); gl.attachShader(p, o); } gl.linkProgram(p); const u = {}; return { p, u: k => k in u ? u[k] : (u[k] = gl.getUniformLocation(p, k)), a: k => gl.getAttribLocation(p, k) }; };
      this.P = { sea: pg(VS2, SEA), path: pg(PATHV, PATHF), wake: pg(WAKEV, WAKEF), rid: pg(RIDV, RIDF) };
      const bf = d => { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, d, gl.STATIC_DRAW); return b; }; this.bf = bf;
      this.tri = bf(new Float32Array([-1, -1, 3, -1, -1, 3])); const W = []; for (let i = 0; i < 40; i++) { const a = 1 - i * .38, b = a - .38, w = 2.3; W.push(a, -w, b, -w, b, w, a, -w, b, w, a, w); } this.wk = bf(new Float32Array(W)); this.wn = W.length / 2;
    }
    /* q: 바다와 사람만 작게 그려 느린 폰에서도 부드럽게. 글자는 늘 또렷하게 */
    size(W, H, q = this.q || 1) { this.q = q; this.glc.width = Math.round(W * q); this.glc.height = Math.round(H * q); if (this.cv.width !== W || this.cv.height !== H) { this.cv.width = W; this.cv.height = H; } this.W = W; this.H = H; this.U = Math.min(W, H) / 720; }
    mesh(sport) {
      const gl = this.gl, k = MESH[sport] || ''; if (this.mk === k) return; this.mk = k; if (!k) return; const [n, t, solid, v, i] = RIDERS[k]; this.mv = this.bf(dec(v)); this.mi = gl.createBuffer(); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.mi); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, dec(i), gl.STATIC_DRAW); this.mt = t; this.ms = solid;
      this.fly = k === 'foil' || k === 'wing'; this.deck = { foil: .8, wing: .74 }[k] || .13;
    }
    load(o) {
      const gl = this.gl; this.o = o; this.mesh(o.sport); const L = o.pts, N = this.N = L.length - 1; this.mx = Math.max(...L.map(p => p[2])); let lo = [1e9, 1e9], hi = [-1e9, -1e9]; for (const p of L) for (const k of [0, 1]) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); }
      this.mid = [(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2]; this.rad = Math.max(40, Math.hypot(hi[0] - lo[0], hi[1] - lo[1]) / 2);
      const T = this.T = { intro: 2.6, hold: 2.4, all: 2.9, end: 3 }; T.ride = Math.max(4, o.len - 10.9); this.t1 = T.intro; this.t2 = T.intro + T.ride + T.hold; this.t3 = this.t2 + T.all; this.END = this.t3 + T.end; this.sTop = this.t1 + T.ride * o.top / N;
      const len = L[N][3] - L[0][3]; this.D = cl(len / T.ride * .42, 55, Math.max(60, this.rad * .9)); this.slow = cl(this.D * .11 / Math.max(.01, len / N), .5, 7); this.sc = this.D / 230; this.K = this.D * .105;
      const A = [], lim = cl(this.mx * .3, 4, 14); for (let i = 0; i <= N; i++) { const p = L[i], q = L[Math.min(N, i + 1)], b = L[Math.max(0, i - 1)], d = unit([q[0] - b[0], q[1] - b[1]]), c = heat((p[2] - lim) / Math.max(1, this.mx - lim)); for (const s of [1, -1]) A.push(p[0], p[1], i, -d[1] * s, d[0] * s, ...c, 255); } this.pb = this.bf(new Float32Array(A)); this.pn = A.length / 9;
      /* 바람이 왼쪽에서 오나 오른쪽에서 오나. 애매할 때는 앞의 것을 지킨다 */
      let keep = 0; const sailing = this.fly || this.mk === 'surf_w' || this.mk === 'kite';
      // 방향은 미리 고르게 다듬어 둔다
      this.hd = L.map((_, i) => { let x = 0, y = 0; for (let k = -6; k <= 6; k++) { const a = L[cl(i + k - 1, 0, N)], b = L[cl(i + k + 1, 0, N)], w = 1 - Math.abs(k) / 7; x += (b[0] - a[0]) * w; y += (b[1] - a[1]) * w; } return unit([x || 1e-6, y]); }); const side = this.hd.map(h => { const q = -h[1] * o.wind[0] + h[0] * o.wind[1]; if (!sailing) return 1; if (!keep || Math.abs(q) > .2) keep = q < 0 ? -1 : 1; return keep; }); this.side = side.map(x => [x]);
      this.cx = L.map((_, i) => { let x = 0, y = 0, n = 0; for (let k = -34; k <= 34; k += 2) { const p = L[cl(i + k, 0, N)], w = Math.exp(-k * k / 420); x += p[0] * w; y += p[1] * w; n += w; } return [x / n, y / n]; });
    }
    lerp(A, u) { u = cl(u, 0, this.N); const i = Math.min(this.N - 1, Math.floor(u)), f = u - i; return A[i].map((v, k) => mix(v, A[i + 1][k], f)); }
    at(u) { return this.lerp(this.o.pts, u); }
    uOf(s) { const { T, t1, N } = this, tp = this.o.top, r = s - t1, A = T.ride * tp / N, slow = Math.min(this.slow, N - tp); if (r <= 0) return 0; if (r < A) return tp * r / A; if (r < A + T.hold) return tp + slow * (r - A) / T.hold; return Math.min(N, tp + slow + (N - tp - slow) * (r - A - T.hold) / Math.max(.001, T.ride - A)); }
    sOf(u) { let a = 0, b = this.t2; for (let i = 0; i < 24; i++) { const m = (a + b) / 2; if (this.uOf(m) < u) a = m; else b = m; } return b; }
    cam(s) {
      const { t1, t2, t3, sTop, T, D, rad, mid } = this, c = this.lerp(this.cx, this.uOf(s)), p = this.at(this.uOf(s)), ang = -2.35 + 1.7 * ss(0, t2, s) + .45 * ss(t2 - .3, t3, s), top = ss(sTop - .7, sTop + .3, s) * (1 - ss(sTop + T.hold - .3, sTop + T.hold + .8, s)), far = ss(t2 - .5, t2 + 1.2, s), open = 1 - ss(.2, t1 + .5, s), wide = this.W > this.H ? .92 : 1;
      const dist = mix(mix(mix(D, D * 3.4, open), D * .46, top), rad * 1.62 * wide, far), hgt = mix(mix(mix(D * .24, D * 1.7, open), D * .10, top), rad * 1.32 * wide, far), tx = k => mix(mix(p[k] * .8 + c[k] * .2, p[k], top), mid[k], far), e = [tx(0) - Math.cos(ang) * dist, tx(1) - Math.sin(ang) * dist, hgt], look = [tx(0), tx(1), mix(mix(D * .17, D * .22, top), 0, Math.max(far, open * .7))];
      const f = unit(look.map((v, i) => v - e[i])), r = unit([f[1], -f[0], 0]), up = [r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]]; return { e, f, r, up, F: .75 * Math.min(this.W, this.H), sh: mix(.03, 0, far), top, far };
    }
    proj(C, p) { const d = [p[0] - C.e[0], p[1] - C.e[1], (p[2] || 0) - C.e[2]], dt = a => d[0] * a[0] + d[1] * a[1] + d[2] * a[2], z = dt(C.f); return z < 1 ? null : [this.W / 2 + dt(C.r) / z * C.F, this.H * (.5 + C.sh) - dt(C.up) / z * C.F, z]; }
    use(p, C) { const gl = this.gl; gl.useProgram(p.p); for (const k of ['e', 'f', 'r', 'up']) gl.uniform3fv(p.u(k), C[k]); gl.uniform4f(p.u('P'), C.F * 2 / this.W, C.F * 2 / this.H, C.sh * 2, 2 * (C.near || this.D * .02)); }
    attr(p, list, stride) { const gl = this.gl; for (let i = 0; i < 4; i++) gl.disableVertexAttribArray(i); for (const [k, n, t, off] of list) { const a = p.a(k); if (a < 0) continue; gl.enableVertexAttribArray(a); gl.vertexAttribPointer(a, n, t, false, stride, off); } }
    sea(C, s) { const gl = this.gl, p = this.P.sea; gl.disable(gl.DEPTH_TEST); gl.disable(gl.BLEND); this.use(p, C); gl.uniform1f(p.u('F'), C.F * this.q); gl.uniform1f(p.u('sh'), C.sh); gl.uniform1f(p.u('t'), s); gl.uniform1f(p.u('sc'), this.sc); gl.uniform2f(p.u('R'), this.glc.width, this.glc.height); gl.bindBuffer(gl.ARRAY_BUFFER, this.tri); this.attr(p, [['a', 2, gl.FLOAT, 0]], 0); gl.drawArrays(gl.TRIANGLES, 0, 3); }
    path(C, u, far) { const gl = this.gl, p = this.P.path; gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); this.use(p, C); gl.bindBuffer(gl.ARRAY_BUFFER, this.pb); this.attr(p, [['a', 3, gl.FLOAT, 0], ['o', 2, gl.FLOAT, 12], ['c', 4, gl.FLOAT, 20]], 36); gl.uniform1f(p.u('u'), u); const w = mix(this.D * .010, this.rad * .0135, far); for (const [k, a] of [[2.6, .20], [1, .95]]) { gl.uniform1f(p.u('w'), w * k); gl.uniform1f(p.u('al'), a); gl.drawArrays(gl.TRIANGLE_STRIP, 0, this.pn); } }
    rider(C, pos, hd, s, o) {
      const gl = this.gl, K = o.K, sway = this.mk === 'sup' ? .16 + .20 * Math.sin(s * 3.4) : .035 * Math.sin(s * 2.3), roll = o.roll + .035 * Math.sin(s * 1.9), pitch = .02 * Math.sin(s * 2.7 + 1), lift = (this.fly ? .07 * Math.sin(s * 1.7) : .03 * Math.sin(s * 2.1)); gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      if (!o.still) { const p = this.P.wake; this.use(p, C); gl.uniform3fv(p.u('pos'), pos); gl.uniform2fv(p.u('hd'), hd); gl.uniform1f(p.u('K'), K); gl.uniform1f(p.u('t'), s); gl.uniform1f(p.u('kind'), this.fly ? 1 : 0); gl.bindBuffer(gl.ARRAY_BUFFER, this.wk); this.attr(p, [['a', 2, gl.FLOAT, 0]], 0); gl.drawArrays(gl.TRIANGLES, 0, this.wn); }
      const p = this.P.rid; this.use(p, C); gl.bindBuffer(gl.ARRAY_BUFFER, this.mv); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.mi); this.attr(p, [['a', 4, gl.SHORT, 0], ['N', 3, gl.BYTE, 8], ['sh', 1, gl.UNSIGNED_BYTE, 11], ['c', 4, gl.UNSIGNED_BYTE, 12]], 16);
      gl.uniform3fv(p.u('pos'), pos); gl.uniform2fv(p.u('hd'), hd); gl.uniform1f(p.u('K'), K); gl.uniform1f(p.u('t'), s); gl.uniform1f(p.u('side'), o.side); gl.uniform4f(p.u('T'), roll, pitch, lift, this.deck); gl.uniform2f(p.u('sw'), sway, 0); gl.uniform1f(p.u('fade'), o.fade); gl.uniform1f(p.u('alt'), this.mk === 'sup' || this.mk === 'surf' ? 1 : 0);
      for (const refl of [1, 0]) { gl.uniform1f(p.u('refl'), refl); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.clear(gl.DEPTH_BUFFER_BIT); gl.colorMask(false, false, false, false); gl.drawElements(gl.TRIANGLES, (refl ? this.mt : this.ms) * 3, gl.UNSIGNED_SHORT, 0); gl.colorMask(true, true, true, true); gl.drawElements(gl.TRIANGLES, this.mt * 3, gl.UNSIGNED_SHORT, 0); } gl.disable(gl.DEPTH_TEST);
    }
    text(t, x, y, z, w = 800, c = '#fff', al = 'left') { const g = this.g; g.font = `${w} ${z}px system-ui,"Noto Sans KR","Noto Sans CJK KR",sans-serif`; g.textAlign = al; g.fillStyle = c; g.fillText(t, x, y); return g.measureText(t).width; }
    fit(t, x, y, z, max, w, c, al) { this.g.font = `${w} ${z}px system-ui,"Noto Sans KR","Noto Sans CJK KR",sans-serif`; const n = this.g.measureText(t).width; return this.text(t, x, y, n > max ? z * max / n : z, w, c, al); }
    shade(y0, y1, a, c = '6,26,40') { const g = this.g, G = g.createLinearGradient(0, y0, 0, y1); G.addColorStop(0, `rgba(${c},${a})`); G.addColorStop(1, `rgba(${c},0)`); g.fillStyle = G; g.fillRect(0, Math.min(y0, y1), this.vw, Math.abs(y1 - y0)); }
    draw(s) {
      const gl = this.gl, { o, t1, t2, t3, T, sTop, N } = this, g = this.g, U = this.U; if (gl.isContextLost()) return; s = cl(s, 0, this.END - .001); this.vw = this.W / U; this.vh = this.H / U; const C = this.cam(s), u = this.uOf(s), p = this.at(u); gl.viewport(0, 0, this.glc.width, this.glc.height);
      if (s < t3 + .5) {
        this.sea(C, s + 20); this.path(C, s < t1 ? 0 : u, C.far); const fade = 1 - ss(t2 - .7, t2 - .1, s);
        if (this.mk && fade > 0) { // 방향과 세일 쪽은 영상 시간으로 한 번 더 다듬어 휙 돌지 않게
          const av = (A, w) => { const r = []; for (let k = -3; k <= 3; k++) this.lerp(A, this.uOf(s + k * w / 3)).forEach((v, i) => { r[i] = (r[i] || 0) + v / 7; }); return r; }; const h = unit(av(this.hd, .22)), a = this.lerp(this.hd, this.uOf(s - .14)), b = this.lerp(this.hd, this.uOf(s + .14)), sd = av(this.side, .26)[0];
          this.rider(C, [p[0], p[1], 0], h, s, { K: this.K * (this.mk === 'kite' ? .8 : 1), side: (sd < 0 ? -1 : 1) * Math.max(.15, Math.abs(sd)), roll: cl(-(a[0] * b[1] - a[1] * b[0]) * .55, -.38, .38), fade, still: s < t1 });
        }
      }
      g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, this.W, this.H); g.setTransform(U, 0, 0, U, 0, 0); g.textBaseline = 'alphabetic'; const vw = this.vw, vh = this.vh, low = vh < 900, scr = q => q && [q[0] / U, q[1] / U, q[2]];
      if (!this.mk && s < t2) { const q = scr(this.proj(C, [p[0], p[1], .1])); if (q) { const r = 24 + 7 * Math.sin(s * 5); g.fillStyle = 'rgba(255,255,255,.3)'; g.beginPath(); g.ellipse(q[0], q[1], r * 1.8, r * .8, 0, 0, 7); g.fill(); g.fillStyle = '#ffd23f'; g.strokeStyle = '#fff'; g.lineWidth = 5; g.beginPath(); g.arc(q[0], q[1], 15, 0, 7); g.fill(); g.stroke(); } }
      if (s < t3 + .5) { this.top(C, s, scr); this.open(s, low); this.hud(s, u, p, low); this.sum(s, low); } this.end(s, low);
    }
    top(C, s, scr) {
      const { sTop, T, o } = this, a = ss(sTop - .05, sTop + .3, s) * (1 - ss(sTop + T.hold - .1, sTop + T.hold + .4, s)); if (a <= 0) return; const q = scr(this.proj(C, [...this.at(o.top).slice(0, 2), .1])); if (!q) return; const g = this.g, low = this.vh < 900, b = (a + .12 * Math.sin(a * Math.PI)) * (low ? .74 : 1), R = 108 * b, x = low ? 130 : 156, y = low ? 196 : 262;
      g.save(); g.globalAlpha = a; g.strokeStyle = '#fff'; g.lineWidth = 4; const d = Math.hypot(q[0] - x, q[1] - y) || 1; g.beginPath(); g.moveTo(x + (q[0] - x) / d * R, y + (q[1] - y) / d * R); g.lineTo(q[0], q[1]); g.stroke(); g.fillStyle = '#fff'; g.beginPath(); g.arc(q[0], q[1], 9, 0, 7); g.fill(); g.fillStyle = '#0b2a3d'; g.beginPath(); g.arc(x, y, R, 0, 7); g.fill(); g.strokeStyle = '#ffd23f'; g.lineWidth = 7; g.stroke();
      this.text('최고 속도', x, y - 42 * b, 27 * b, 800, '#ffd23f', 'center'); this.text(o.spd(this.mx), x, y + 28 * b, 74 * b, 900, '#fff', 'center'); this.text(o.unit, x, y + 66 * b, 26 * b, 800, '#cfe7f0', 'center'); g.restore();
    }
    open(s, low) { const a = ss(.1, .6, s) * (1 - ss(this.t1 - .6, this.t1 - .05, s)); if (a <= 0) return; const g = this.g, y = (low ? 190 : 300) + 24 * (1 - ss(0, .9, s)); g.save(); g.globalAlpha = a; this.shade(0, low ? 420 : 640, .62); this.fit(this.o.title, 44, y, 76, this.vw - 88, 900); this.fit(this.o.sub, 46, y + 56, 32, this.vw - 92, 700, '#dff0f5'); g.fillStyle = '#ffd23f'; g.fillRect(46, y - 102, 74, 9); g.restore(); }
    hud(s, u, p, low) {
      const { t1, t2, o } = this, a = ss(t1 - .2, t1 + .5, s) * (1 - ss(t2 - .7, t2 - .2, s)); if (a <= 0) return; const g = this.g, W = this.vw, H = this.vh, k = low ? .7 : 1, hue = heat((p[2] - 4) / Math.max(1, this.mx - 4)); g.save(); g.globalAlpha = a; this.shade(H, H - (low ? 300 : 470), .78); this.shade(0, 170, .5); this.text(o.day, 44, low ? 62 : 82, 27, 700); if (!low) this.text(o.name, W - 44, 82, 27, 800, '#ffd23f', 'right');
      g.translate(0, H); g.scale(k, k); const w = W / k, y = -150, v = this.text(o.spd(p[2], 1), 44, y - 50, 150, 900); this.text(o.unit, 44 + v + 14, y - 50, 38, 800, '#cfe7f0'); const B = (q, c) => { g.fillStyle = c; g.beginPath(); g.roundRect ? g.roundRect(44, y, Math.max(12, (w - 88) * q), 12, 6) : g.rect(44, y, Math.max(12, (w - 88) * q), 12); g.fill(); }; B(1, 'rgba(255,255,255,.25)'); B(cl(p[2] / this.mx), rgb(hue));
      let m = 0; for (let i = 0; i <= u; i++) m = Math.max(m, this.o.pts[i][2]); [['거리', o.km(p[3])], ['시간', o.tm(p[4])], ['최고', o.spd(m)]].forEach(([n, t], i) => { const x = 44 + (w - 88) * [0, .405, .735][i]; this.text(n, x, -94, 25, 700, '#b9d4e0'); this.text(t, x, -48, 40, 900); }); g.restore();
    }
    sum(s, low) {
      const { t2, o } = this, a = ss(t2 + .3, t2 + .9, s); if (a <= 0) return; const g = this.g, W = this.vw, H = this.vh, P = this.o.pts[this.N]; g.save(); g.globalAlpha = a; this.shade(0, low ? 240 : 330, .62); this.shade(H, H - (low ? 280 : 470), .84); this.fit(o.done, 44, low ? 88 : 128, low ? 42 : 52, W - 88, 900); this.fit(o.foot, 46, low ? 130 : 176, low ? 25 : 29, W - 92, 700, '#dff0f5');
      const [km, ku] = o.km(P[3]).split(' '); [['거리', km, ku], ['최고 속도', o.spd(this.mx), o.unit], ['시간', o.tm(P[4]), '']].forEach(([k, v, un], i) => { const x = 44 + (W - 88) * [0, .34, .74][i], b = H - (low ? 56 : 108); g.globalAlpha = a * ss(t2 + .5 + i * .15, t2 + 1.1 + i * .15, s); this.text(k, x, b - 66, 28, 700, '#b9d4e0'); const w = this.text(v, x, b, v.length > 5 ? 46 : 58, 900, i === 1 ? '#ffd23f' : '#fff'); this.text(un, x + w + 8, b, 26, 800, '#cfe7f0'); }); g.restore();
    }
    /* 끝 화면: 윈드로그 그림. 모양이 달라도 위아래는 그림 가장자리 색으로 이어 준다 */
    end(s, low) {
      const a = ss(this.t3 - .35, this.t3 + .35, s), B = this.o.end; if (a <= 0) return; const g = this.g, W = this.vw, H = this.vh; g.save(); g.globalAlpha = a; g.fillStyle = '#0d3350'; g.fillRect(0, 0, W, H);
      if (B && B.naturalWidth) {
        const r = B.naturalHeight / B.naturalWidth, h0 = W * r, z = 1 + .05 * (s - this.t3) / this.T.end, bw = W * z, bh = bw * r, by = (H > W ? H * .336 : Math.max(0, (H - h0) * .25)) - (bh - h0) / 2; if (!this.eg) { const e = document.createElement('canvas'); e.width = 4; e.height = 2; const q = e.getContext('2d'); q.drawImage(B, 0, 0, B.naturalWidth, 14, 0, 0, 4, 1); q.drawImage(B, 0, B.naturalHeight - 14, B.naturalWidth, 14, 0, 1, 4, 1); const D = q.getImageData(0, 0, 4, 2).data; this.eg = [0, 1].map(j => [0, 1, 2, 3].map(i => `rgb(${D[(j * 4 + i) * 4]},${D[(j * 4 + i) * 4 + 1]},${D[(j * 4 + i) * 4 + 2]})`)); }
        const row = (j, y, h) => { const G = g.createLinearGradient(0, 0, W, 0); this.eg[j].forEach((c, i) => G.addColorStop(.125 + i * .25, c)); g.fillStyle = G; g.fillRect(0, y, W, h); };
        row(0, 0, by + bh * .3); row(1, by + bh * .75, H); this.shade(0, by, .55, '8,38,62');
        const k = this.ec || (this.ec = document.createElement('canvas')); k.width = Math.ceil(W); k.height = Math.ceil(bh); const q = k.getContext('2d'); q.drawImage(B, (W - bw) / 2, 0, bw, bh); q.globalCompositeOperation = 'destination-in'; const M = q.createLinearGradient(0, 0, 0, bh); M.addColorStop(0, 'rgba(0,0,0,0)'); M.addColorStop(.12, '#000'); M.addColorStop(.86, '#000'); M.addColorStop(1, 'rgba(0,0,0,0)'); q.fillStyle = M; q.fillRect(0, 0, W, bh); g.drawImage(k, 0, by);
        this.shade(H, by + bh * (H > W ? .97 : .62), .96, '6,28,51'); g.globalAlpha = a * ss(this.t3 + .5, this.t3 + 1.1, s); const y = H > W ? by + bh + 120 : H - 74; this.fit('윈드로그로 기록했어요', W / 2, y, low ? 38 : 46, W - 80, 900, '#fff', 'center'); this.fit('바람 · 물때 · 기록 · 랭킹을 한 앱에서', W / 2, y + (low ? 40 : 52), low ? 24 : 29, W - 80, 700, '#bfe0ea', 'center');
      } g.restore();
    }
  }
  return { R, mix, cl, ss, heat, rgb, unit, MESH };
})();
