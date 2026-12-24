import {createRemoteJWKSet,jwtVerify,errors} from "jose";
const base="https://firebaseappcheck.googleapis.com";
const google=createRemoteJWKSet(new URL(base+"/v1/jwks"),{
  cacheMaxAge: 6*3600000, cooldownDuration:30000, timeoutDuration:5000
});
export async function verify(token,env,keys=google) {
  try {
    await jwtVerify(token,keys,{
      algorithms:["RS256"],typ:"JWT",issuer:base+"/"+env.PROJECT_NUMBER,
      audience:"projects/"+env.PROJECT_NUMBER,subject:env.APP_ID,
      requiredClaims:["iat","exp"],maxTokenAge:"7 days",clockTolerance:15
    });
    return true;
  } catch(e) {
    if(e instanceof errors.JWKSTimeout || e instanceof errors.JWKSInvalid ||
       !(e instanceof errors.JOSEError) || e.code==="ERR_JOSE_GENERIC") throw e;
    return false;
  }
}
