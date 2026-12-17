import assert from 'node:assert/strict';
const base=process.argv[2]||'http://127.0.0.1:8080';
const origin=new URL(base);
assert(['https:','http:'].includes(origin.protocol)&&!origin.username&&!origin.password,'Supply a clean HTTP(S) origin');
assert(origin.protocol==='https:'||['localhost','127.0.0.1'].includes(origin.hostname),'Remote checks require HTTPS');
const results=[];
for(const [path,expected] of [['/api/v1/health',200],['/api/v1/users/me',401],['/api/v1/chat/messages',401],['/api/v1/admin/access',401],['/actuator/env',401]]){
 const r=await fetch(new URL(path,origin),{redirect:'error',signal:AbortSignal.timeout(60000)});
 assert.equal(r.status,expected,path);
 results.push({path,status:r.status});
}
const cross=await fetch(new URL('/api/v1/health',origin),{headers:{Origin:'https://untrusted.example'},redirect:'error',signal:AbortSignal.timeout(60000)});
assert.equal(cross.status,403);
assert.equal(cross.headers.get('access-control-allow-origin'),null);
console.log(JSON.stringify({checkedAt:new Date().toISOString(),base:origin.origin,passed:true,anonymousAccess:results,untrustedOriginRejected:true},null,2));
