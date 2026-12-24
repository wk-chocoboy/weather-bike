// Bike Weather 0.1.31 — relais privé. Secrets Cloudflare uniquement.
const root = "https://api.heigit.org";
const headers = {
  "Cache-Control":"no-store", "Referrer-Policy":"same-origin",
  "X-Content-Type-Options":"nosniff", "Cross-Origin-Resource-Policy":"same-origin"
};
function json(value, status=200, extra={}) {
  return Response.json(value, {status, headers:{...headers,...extra}});
}
const fail = (status,error) => json({error},status);
const point = p => Array.isArray(p) && p.length===2 && p.every(Number.isFinite)
  && Math.abs(p[0])<=180 && Math.abs(p[1])<=90;
const equal = (a,b) => a[0]===b[0] && a[1]===b[1];

// Fenêtre glissante locale à une instance, pour les essais privés.
// Les bindings Cloudflare facultatifs renforcent la limite par centre de données.
const recent = {search:[],route:[]};
async function allowed(op,env) {
  const now=Date.now(), times=recent[op];
  while(times.length && times[0]<=now-60000) times.shift();
  if(times.length >= (op==="route"?5:10)) return false;
  times.push(now);
  const limiter=op==="route"?env.ROUTE_LIMIT:env.SEARCH_LIMIT;
  return !limiter || (await limiter.limit({key:op})).success;
}
function query(op,data) {
  if(!data || Object.keys(data).length!==1) return null;
  if(op==="search") {
    const text=typeof data.text==="string"?data.text.trim():"";
    if(text.length<3 || text.length>160 || /[\x00-\x1f\x7f]/.test(text)) return null;
    return {path:"/pelias/v1/search?"+new URLSearchParams({text,size:"6"})};
  }
  const c=data.coordinates;
  if(!Array.isArray(c)||c.length!==2||!c.every(point)||equal(...c)) return null;
  return {path:"/openrouteservice/v2/directions/cycling-regular/geojson",
    body:JSON.stringify({coordinates:c,instructions:false,units:"m"})};
}
// Conserver les champs lus par Trip.kt et exclure les métadonnées de requête.
function clean(op,data) {
  if(!Array.isArray(data?.features)) throw Error();
  const out={type:"FeatureCollection",features:[]};
  if(op==="search") {
    for(const f of data.features.slice(0,6)) {
      const label=f?.properties?.label, coordinates=f?.geometry?.coordinates;
      if(typeof label==="string" && label.trim() && point(coordinates))
        out.features.push({type:"Feature",properties:{label},geometry:{type:"Point",coordinates}});
    }
    if(data.features.length && !out.features.length) throw Error();
  } else {
    const f=data.features[0], coordinates=f?.geometry?.coordinates;
    const {distance,duration}=f?.properties?.summary??{};
    if(f?.geometry?.type!=="LineString" || !Array.isArray(coordinates) ||
       coordinates.length<2 || !coordinates.every(point) || !coordinates.some(p=>!equal(p,coordinates[0])) ||
       !Number.isFinite(distance) || distance<=0 || !Number.isFinite(duration) || duration<=0) throw Error();
    out.features.push({type:"Feature",properties:{summary:{distance,duration}},
      geometry:{type:"LineString",coordinates}});
  }
  return out;
}
async function requestApi(req,env) {
  const u=new URL(req.url);
  if(u.protocol!=="https:" || u.search) return fail(400,"URL refusée");
  const token=env.TEST_TOKEN?.trim(), key=env.HEIGIT_API_KEY?.trim();
  if(!token || token.length<32 || !key || token===key) return fail(503,"Relais désactivé");
  if(req.method==="GET" && u.pathname==="/") return ui();
  const op=/^\/v1\/(search|route|check)$/.exec(u.pathname)?.[1];
  if(!op) return fail(404,"Chemin inconnu");
  if(req.method!=="POST") return fail(405,"POST requis");
  if(req.headers.has("Origin") && req.headers.get("Origin")!==u.origin) return fail(403,"Origine refusée");
  if(req.headers.get("Authorization")!=="Bearer "+token) return fail(401,"Code refusé");
  if(op==="check") return json({ok:true});
  if(req.headers.get("Content-Type")?.split(";")[0]!=="application/json") return fail(415,"JSON requis");
  const size=Number(req.headers.get("Content-Length"));
  if(!(size>0 && size<=2048) || req.headers.has("Content-Encoding")) return fail(413,"Taille refusée");
  let q;
  try { q=query(op,await req.json()); } catch {}
  if(!q) return fail(400,"Adresse ou coordonnées invalides");
  if(!await allowed(op,env)) return json({error:"Limite du relais. Attendre une minute."},429,{"Retry-After":"60"});
  const start=Date.now();
  const upstream={Authorization:key,Accept:"application/json, application/geo+json"};
  if(q.body) upstream["Content-Type"]="application/json";
  const r=await fetch(root+q.path,{method:q.body?"POST":"GET",headers:upstream,
    body:q.body,redirect:"error",signal:AbortSignal.timeout(20000),cache:"no-store"});
  if(r.status===429) return fail(429,"Quota HeiGIT atteint. Réessayer plus tard.");
  if([401,403].includes(r.status)) return fail(502,"Accès HeiGIT refusé");
  if([400,404,422].includes(r.status)) return fail(422,"Recherche ou itinéraire impossible");
  if(!r.ok) return fail(502,"HeiGIT indisponible");
  const result=clean(op,await r.json());
  return json(result,200,{"Server-Timing":"heigit;dur="+(Date.now()-start)});
}
export default {
  async fetch(req,env) {
    try { return await requestApi(req,env); }
    catch(e) { return e?.name==="TimeoutError"?fail(504,"Délai dépassé"):fail(502,"Service ou réponse indisponible"); }
  }
};

function ui() {
  const nonce=crypto.randomUUID();
  return new Response(`<!doctype html><html lang="fr"><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Bike Weather · 0.1.31</title>
<style nonce="${nonce}">
body{font:16px/1.45 system-ui;color:#201d36;max-width:520px;margin:4vh auto;padding:16px}
h1{font-size:23px;margin:0}small{color:#625879}label{display:block;font-weight:600;margin-top:16px}
input,select,button{box-sizing:border-box;font:inherit;width:100%;padding:10px;border:1px solid #ccc5de;border-radius:12px;margin:5px 0}
button{color:#5034a0;background:#f1edff;border:none;cursor:pointer;font-weight:600}
#route{color:white;background:#6141ba;margin-top:18px}button:disabled{opacity:.5}
output{display:block;white-space:pre-line;padding:8px 0;font-weight:600}
</style><h1>Bike Weather · 0.1.31</h1><small>Trajet vélo · Essai privé · Utiliser des lieux publics</small>
<label>TEST_TOKEN uniquement<input id="code" type="password" autocomplete="off"></label>
<button id="check">Vérifier le code sans appel HeiGIT</button>
<label>Départ<input id="a" autocomplete="off" placeholder="Place de la République, Paris"></label>
<button id="sa">Chercher le départ</button><select hidden id="pa" aria-label="Départ trouvé"></select>
<label>Arrivée<input id="b" autocomplete="off" placeholder="Place de la Bastille, Paris"></label>
<button id="sb">Chercher l’arrivée</button><select hidden id="pb" aria-label="Arrivée trouvée"></select>
<button id="route" disabled>Calculer à vélo</button>
<output id="result" aria-live="polite"></output><small>openrouteservice.org · © OpenStreetMap contributors</small>
<script nonce="${nonce}">
const el=id=>document.getElementById(id), out=el("result"), route=el("route");
const controls=document.querySelectorAll("input,button,select");
function ready(){route.disabled=!el("pa").value||!el("pb").value}
async function run(op,data,done){
  const token=el("code").value.trim();
  if(!token){out.textContent="Saisis le code temporaire.";return}
  controls.forEach(c=>c.disabled=true);
  out.textContent="En cours…";
  try{
    const start=performance.now();
    const r=await fetch("/v1/"+op,{method:"POST",redirect:"error",credentials:"omit",
      headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify(data)});
    const j=await r.json();
    const ms=Math.round(performance.now()-start);
    const timing=r.headers.get("Server-Timing")?.split("=")[1];
    out.textContent="HTTP "+r.status+" · "+(r.ok?done(j):j.error)+
      (timing?" · "+ms+" ms au total, dont "+timing+" ms côté relais vers HeiGIT":"");
  }catch{out.textContent="Erreur réseau ou réponse inattendue."}
  finally{controls.forEach(c=>c.disabled=false);ready()}
}
el("check").onclick=()=>run("check",{},()=>"Code accepté");
for(const id of ["a","b"]){
  const field=el(id), list=el("p"+id);
  field.oninput=()=>{list.replaceChildren();list.hidden=true;out.textContent="";ready()};
  list.onchange=()=>{out.textContent="";ready()};
  el("s"+id).onclick=()=>{
    field.oninput();
    run("search",{text:field.value},j=>{
      for(const f of j.features) list.add(new Option(f.properties.label,JSON.stringify(f.geometry.coordinates)));
      list.hidden=!list.length;
      return list.length?list.length+" résultat(s). Vérifie le lieu sélectionné.":"Aucun résultat";
    })
  }
}
route.onclick=()=>run("route",{coordinates:["pa","pb"].map(id=>JSON.parse(el(id).value))},j=>{
  const f=j.features[0], s=f.properties.summary;
  return (s.distance/1000).toFixed(2)+" km · "+(s.duration/60).toFixed(1)+" min (HeiGIT) · "+f.geometry.coordinates.length+" points";
});
</script></html>`,{headers:{...headers,"Content-Type":"text/html; charset=utf-8",
  "Content-Security-Policy":"default-src 'none'; script-src 'nonce-"+nonce+"'; style-src 'nonce-"+nonce+"'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"}});
}
