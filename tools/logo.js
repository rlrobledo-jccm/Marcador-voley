// Genera los iconos (un marcador con un balón de vóley delante). Uso: node tools/logo.js [carpeta de salida] [color de fondo]
// Necesita Playwright. El balón es el mismo dibujo que lleva la app multideporte.
const {chromium}=require('playwright'),path=require('path'),fs=require('fs');
const ROOT=process.argv[2]||path.join(__dirname,'..'),NAVY='#0b1a3a',FONDO=process.argv[3]||'#f5b800';
const pol=(r,d)=>[r*Math.cos(d*Math.PI/180),r*Math.sin(d*Math.PI/180)];
const rot=(p,d)=>{const c=Math.cos(d*Math.PI/180),s=Math.sin(d*Math.PI/180);return [p[0]*c-p[1]*s,p[0]*s+p[1]*c]};
const n=p=>p.map(v=>v.toFixed(1)).join(',');
const balon=()=>{const col=['#1f4fd8','#ffc91f','#fff'];let f='',l='';
  // Tres gajos iguales girados 120°; cada uno lleva dos costuras paralelas a su primer borde.
  const C=pol(70,-58),E=pol(100,0),q=(D,G,t)=>[0,1].map(k=>2*t*(1-t)*D[k]+t*t*G[k]);
  for(let i=0;i<3;i++){const a=120*i,C1=rot(C,a),E1=rot(E,a),C2=rot(C,a+120),E2=rot(E,a+120);
    f+=`<path d="M0,0Q${n(C1)} ${n(E1)}A100,100 0 0 1 ${n(E2)}Q${n(C2)} 0,0Z" fill="${col[i]}"/>`;
    l+=`<path d="M0,0Q${n(C1)} ${n(E1)}"/>`;
    for(const t of [.36,.7]){const m=q(C2,E2,t),d=k=>n([m[0]+k[0],m[1]+k[1]]);l+=`<path d="M${n(m)}Q${d(C1)} ${d(E1)}"/>`}}
  return `<g clip-path="url(#c)">${f}<g fill="none" stroke="${NAVY}" stroke-width="6">${l}</g></g><circle r="97" fill="none" stroke="${NAVY}" stroke-width="6"/>`};
// Marcador de dos hojas (2-1) con el balón delante. Las cifras van dibujadas, sin depender de ninguna fuente.
const escena=()=>`<g stroke="${NAVY}" stroke-width="10"><rect x="-160" y="-160" width="154" height="262" rx="26" fill="#1f4fd8"/><rect x="6" y="-160" width="154" height="262" rx="26" fill="#fff"/></g>`
  +`<g fill="none" stroke-width="25" stroke-linejoin="round" stroke-linecap="round"><path d="M-116,-104C-112,-142 -52,-142 -52,-102C-52,-76 -92,-58 -114,-28H-50" stroke="#fff"/><path d="M60,-108L88,-130V-28" stroke="${NAVY}"/></g>`
  +`<g transform="translate(0,84)"><circle r="108" fill="${FONDO}"/><g transform="scale(.96)">${balon()}</g></g>`;
const svg=(k,rx)=>`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="100%" height="100%" style="display:block"><defs><clipPath id="c"><circle r="100"/></clipPath></defs>`
  +(rx===null?'':`<rect width="512" height="512" rx="${rx}" fill="${FONDO}"/>`)+`<g transform="translate(256,${256-8*k}) scale(${k})">${escena()}</g></svg>`;
const full=svg(1.22,0),round=svg(1.18,100),mask=svg(.94,0),fore=svg(.71,null); // fore: zona segura del icono adaptable de Android
const res='android/app/src/main/res/';
const out=[['icon-192.png',192,full],['icon-512.png',512,full],['apple-touch-icon.png',180,full],['icon-maskable-512.png',512,mask]];
for(const [d,k] of [['mdpi',1],['hdpi',1.5],['xhdpi',2],['xxhdpi',3],['xxxhdpi',4]])out.push([`${res}mipmap-${d}/ic_launcher.png`,48*k,round],[`${res}mipmap-${d}/ic_launcher_foreground.png`,108*k,fore]);
(async()=>{const b=await chromium.launch(),p=await b.newPage();
  for(const [f,s,g] of out){await p.setViewportSize({width:s,height:s});await p.setContent(`<body style="margin:0;background:transparent">${g}`);const o=path.join(ROOT,f);fs.mkdirSync(path.dirname(o),{recursive:true});await p.screenshot({path:o,omitBackground:true})}
  await b.close()})();
