import assert from "node:assert/strict";
import worker from "./worker.js";
const token="t".repeat(32), env={TEST_TOKEN:token,HEIGIT_API_KEY:"fake-key"};
let calls=0,status=200;
const coordinates=[[2,48],[3,49]];
global.fetch=async (url,options)=>{
  calls++;
  assert.equal(new URL(url).hostname,"api.heigit.org");
  assert.equal(options.headers.Authorization,env.HEIGIT_API_KEY);
  assert.equal(options.redirect,"error");
  if(status!==200) return new Response("private",{status});
  if(options.body) assert.deepEqual(JSON.parse(options.body),{coordinates,units:"m",instructions:false});
  return Response.json({metadata:"private",features:[options.body?
    {geometry:{type:"LineString",coordinates},properties:{summary:{distance:100,duration:20}}}:
    {geometry:{coordinates:coordinates[0]},properties:{label:"Paris"}}]});
};
async function call(op,data,expected,auth=token,config=env){
  const body=JSON.stringify(data);
  const r=await worker.fetch(new Request("https://example.org/v1/"+op,{method:"POST",
    headers:{"Content-Length":String(Buffer.byteLength(body)),"Content-Type":"application/json",Authorization:"Bearer "+auth},body}),config);
  assert.equal(r.status,expected);
  const raw=await r.text();
  for(const s of ["private",token,"fake-key"]) assert(!raw.includes(s));
  return JSON.parse(raw);
}
await call("check",{},503,token,{});
await call("check",{},200);
await call("route",{coordinates},401,"incorrect");
await call("other",{},404);
await call("route",{coordinates:[[181,0],[1,1]]},400);
await call("route",{coordinates,profile:"car"},400);
await call("search",{text:"  "},400);
await call("search",{text:"Paris"},429,token,{...env,SEARCH_LIMIT:{limit:async()=>({success:false})}});
assert.equal(calls,0);
assert.equal((await call("search",{text:"République, Paris"},200)).features[0].properties.label,"Paris");
assert.deepEqual((await call("route",{coordinates},200)).features[0].geometry.coordinates,coordinates);
for(status of [429,403,500,404]) await call("route",{coordinates},status===429?429:status===404?422:502);
await call("route",{coordinates},429);
assert.equal(calls,6);
console.log("15 scénarios OK, aucun appel réseau");
