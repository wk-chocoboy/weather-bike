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
export async function serve(req,env,verify) {
  try {
    const u=new URL(req.url);
    if(u.protocol!=="https:" || u.search) return fail(400,"URL refusée");
    const stage=env.STAGE;
    if(stage!=="dev" && stage!=="prod") return fail(503,"Environnement inconnu");
    if(req.method==="GET" && u.pathname==="/") return json({service:"bike-weather-api-"+stage,version:"0.1.33"});
    const op=/^\/v1\/(search|route|check)$/.exec(u.pathname)?.[1];
    if(!op) return fail(404,"Chemin inconnu");
    if(req.method!=="POST") return fail(405,"POST requis");
    const key=env.HEIGIT_API_KEY?.trim();
    if(!key || !env.PROJECT_NUMBER || !env.APP_ID || !env.GATE || !env.BUDGET)
      return fail(503,"Relais désactivé");
    const token=req.headers.get("X-Firebase-AppCheck");
    if(!token || token.length>8192) return fail(401,"App Check requis");
    const ip=req.headers.get("CF-Connecting-IP") || "unknown";
    if(!(await env.GATE.limit({key:ip})).success) return fail(429,"Trop de demandes");
    if(!await verify(token,env)) return fail(401,"App Check refusé");
    if(op==="check") return json({ok:true});
    if(req.headers.get("Content-Type")?.split(";")[0]!=="application/json") return fail(415,"JSON requis");
    const size=Number(req.headers.get("Content-Length"));
    if(!(size>0 && size<=2048) || req.headers.has("Content-Encoding")) return fail(413,"Taille refusée");
    let q;
    try { q=query(op,await req.json()); } catch {}
    if(!q) return fail(400,"Adresse ou coordonnées invalides");
    const budget=env.BUDGET.get(env.BUDGET.idFromName(stage+"-v1"));
    const wait=await budget.take(op,ip);
    if(wait) return json({error:"Limite du relais"},429,{"Retry-After":String(wait)});
    const start=Date.now();
    const upstream={Authorization:key,Accept:"application/json, application/geo+json"};
    if(q.body) upstream["Content-Type"]="application/json";
    const r=await fetch(root+q.path,{method:q.body?"POST":"GET",headers:upstream,
      body:q.body,redirect:"manual",signal:AbortSignal.timeout(20000),cache:"no-store"});
    if(r.status===429) return fail(429,"Quota HeiGIT atteint. Réessayer plus tard.");
    if([401,403].includes(r.status)) return fail(502,"Accès HeiGIT refusé");
    if([400,404,422].includes(r.status)) return fail(422,"Recherche ou itinéraire impossible");
    if(!r.ok) return fail(502,"HeiGIT indisponible");
    const result=clean(op,await r.json());
    return json(result,200,{"Server-Timing":"heigit;dur="+(Date.now()-start)});
  } catch(e) {
    return e?.name==="TimeoutError"?fail(504,"Délai dépassé"):fail(502,"Service indisponible");
  }
}
