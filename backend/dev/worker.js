import {quotas} from "./config.js";
import {DurableObject} from "cloudflare:workers";
import {serve} from "./api.js";
import {verify} from "./auth.js";
export default {fetch(req,env){return serve(req,env,verify)}};

// Un objet partagé par toutes les instances de chaque environnement.
// Les seules données persistées sont des horodatages par opération.
export class Budget extends DurableObject {
  constructor(ctx,env) {
    super(ctx,env);
    this.limits=quotas[env.STAGE];
    this.sql=ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS limits (op TEXT PRIMARY KEY, stamps TEXT NOT NULL)");
    this.clients=new Map();
  }
  take(op,ip){
    const now=Date.now(), day=86400000, minute=60000;
    const {perIP,perMinute,perDay}=this.limits[op];
    for(const [id,times] of this.clients) if(times.at(-1)<=now-minute) this.clients.delete(id);
    const id=op+":"+ip;
    const local=(this.clients.get(id)||[]).filter(t=>t>now-minute);
    if(local.length>=perIP) return 60;
    const row=this.sql.exec("SELECT stamps FROM limits WHERE op=?",op).toArray()[0];
    const stamps=JSON.parse(row?.stamps||"[]").filter(t=>t>now-day);
    if(stamps.length>=perDay) return Math.ceil((stamps[0]+day-now)/1000);
    if(stamps.filter(t=>t>now-minute).length>=perMinute) return 60;
    this.sql.exec("INSERT OR REPLACE INTO limits VALUES (?,?)",op,JSON.stringify([...stamps,now]));
    this.clients.set(id,[...local,now]);
    return 0;
  }
}
