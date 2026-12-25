import {quotas} from "./config.js";
import {Miniflare,convertV4MiniflareOptions} from 'miniflare';
import {build} from 'esbuild';
import {generateKeyPair,SignJWT,exportJWK} from 'jose';
import assert from 'node:assert/strict';
const {privateKey,publicKey}=await generateKeyPair("RS256");
const jwk={...await exportJWK(publicKey),kid:"local",alg:"RS256",use:"sig"};
import {readFileSync} from "node:fs";
// Clé commune. Les deux Workers doivent préserver la réserve HeiGIT.
for (const [op,dev,prod,capacity,reserve] of [
 ["search",[10,10,300],[3,80,2400],[100,3000],[10,300]],
 ["route",[5,5,200],[2,30,1600],[40,2000],[5,200]]
]) {
 const d=quotas.dev[op], p=quotas.prod[op];
 assert.deepEqual([d.perIP,d.perMinute,d.perDay],dev);
 assert.deepEqual([p.perIP,p.perMinute,p.perDay],prod);
 assert.deepEqual([capacity[0]-d.perMinute-p.perMinute,capacity[1]-d.perDay-p.perDay],reserve);
}
const profiles={};
for(const [stage,file,number,app,ns] of [
 ["dev","wrangler.toml","66578773476","9f3f17dfcb0f60016483f1","3201"],
 ["prod","wrangler.prod.toml","62879337246","d06811a8dcd6b93afc970f","3301"]
]){
 const source=readFileSync(file,"utf8");
 const field=k=>{
  const values=[...source.matchAll(new RegExp('^'+k+' = "([^"]+)"',"gm"))];
  assert.equal(values.length,1,k);
  return values[0][1];
 };
 const vars={STAGE:field("STAGE"),PROJECT_NUMBER:field("PROJECT_NUMBER"),APP_ID:field("APP_ID")};
 assert.deepEqual(vars,{STAGE:stage,PROJECT_NUMBER:number,APP_ID:"1:"+number+":android:"+app});
 assert.equal(field("namespace_id"),ns);
 assert.ok(source.startsWith('name = "bike-weather-api-'+stage+'"'));
 profiles[stage]=vars;
}
const sign=(profile,exp="1h")=>new SignJWT({}).setProtectedHeader({alg:"RS256",kid:"local",typ:"JWT"})
 .setIssuer("https://firebaseappcheck.googleapis.com/"+profile.PROJECT_NUMBER).setAudience(["projects/"+profile.PROJECT_NUMBER])
 .setSubject(profile.APP_ID).setIssuedAt().setExpirationTime(exp).sign(privateKey);
const bundle=await build({entryPoints:["worker.js"],bundle:true,format:"esm",write:false,external:["cloudflare:workers"]});
for(const [stage,profile] of Object.entries(profiles)){
const limits=quotas[stage];
let calls=0;
const mf=new Miniflare(convertV4MiniflareOptions({modules:true,script:bundle.outputFiles[0].text,compatibilityDate:"2026-01-15",
 bindings:{...profile,HEIGIT_API_KEY:"fake"},
 durableObjects:{BUDGET:{className:"Budget",useSQLite:true}},
 ratelimits:{GATE:{namespace_id:"3201",simple:{limit:Math.max(45,limits.route.perIP+10),period:60}}},
 outboundService:async req=>{
  if(req.url==="https://firebaseappcheck.googleapis.com/v1/jwks") return Response.json({keys:[jwk]});
  calls++;
  assert.equal(req.headers.get("authorization"),"fake");
  assert.equal(req.headers.get("X-Firebase-AppCheck"),null);
  return Response.json({features:[req.method==="GET"?{geometry:{coordinates:[2,48]},properties:{label:"Paris"}}:
    {geometry:{type:"LineString",coordinates:[[2,48],[3,49]]},properties:{summary:{distance:100,duration:20}}}]});
 }}));
try {
 const token=await sign(profile);
 const other=profiles[stage==="prod"?"dev":"prod"];
 const info=await (await mf.dispatchFetch("https://example.org/")).json();
 assert.deepEqual(info,{service:"bike-weather-api-"+stage,version:"0.1.33"});
 async function test(op,expected,auth=token,data={}) {
  const r=await mf.dispatchFetch("https://example.org/v1/"+op,{method:"POST",
   headers:{"X-Firebase-AppCheck":auth,"Content-Type":"application/json"},body:JSON.stringify(data)});
  assert.equal(r.status,expected,await r.text());
 }
 await test("check",401,"");
 await test("check",401,"bad");
 await test("check",401,await sign(other));
 await test("check",401,await sign({...profile,APP_ID:other.APP_ID}));
 await test("check",401,await sign({...other,APP_ID:profile.APP_ID}));
 await test("check",401,await sign(profile,1));
 await test("check",200);
 await test("route",400);
 assert.equal(calls,0);
 await test("search",200,token,{text:"Paris"});
 const max=limits.route.perIP;
 for(let i=0;i<=max;i++) await test("route",i<max?200:429,token,{coordinates:[[2,48],[3,49]]});
 assert.equal(calls,max+1);
 console.log("OK "+stage+" - "+(11+max)+" scenarios locaux reussis");
} finally {await mf.dispose()}
}
