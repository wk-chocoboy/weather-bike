import {limits} from "./config.js";
import {Miniflare,convertV4MiniflareOptions} from 'miniflare';
import {build} from 'esbuild';
import {generateKeyPair,SignJWT,exportJWK} from 'jose';
import assert from 'node:assert/strict';
const {privateKey,publicKey}=await generateKeyPair("RS256");
const jwk={...await exportJWK(publicKey),kid:"local",alg:"RS256",use:"sig"};
const sign=(sub="test",exp="1h")=>new SignJWT({}).setProtectedHeader({alg:"RS256",kid:"local",typ:"JWT"})
 .setIssuer("https://firebaseappcheck.googleapis.com/123").setAudience(["projects/123"])
 .setSubject(sub).setIssuedAt().setExpirationTime(exp).sign(privateKey);
const bundle=await build({entryPoints:["worker.js"],bundle:true,format:"esm",write:false,external:["cloudflare:workers"]});
let calls=0;
const mf=new Miniflare(convertV4MiniflareOptions({modules:true,script:bundle.outputFiles[0].text,compatibilityDate:"2026-01-15",
 bindings:{PROJECT_NUMBER:"123",APP_ID:"test",HEIGIT_API_KEY:"fake"},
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
 const token=await sign();
 async function test(op,expected,auth=token,data={}) {
  const r=await mf.dispatchFetch("https://example.org/v1/"+op,{method:"POST",
   headers:{"X-Firebase-AppCheck":auth,"Content-Type":"application/json"},body:JSON.stringify(data)});
  assert.equal(r.status,expected,await r.text());
 }
 await test("check",401,"");
 await test("check",401,"bad");
 await test("check",401,await sign("prod"));
 await test("check",401,await sign("test",1));
 await test("check",200);
 await test("route",400);
 assert.equal(calls,0);
 await test("search",200,token,{text:"Paris"});
 const max=limits.route.perIP;
 for(let i=0;i<=max;i++) await test("route",i<max?200:429,token,{coordinates:[[2,48],[3,49]]});
 assert.equal(calls,max+1);
 console.log("OK - "+(8+max)+" scenarios locaux reussis");
} finally {await mf.dispose()}
