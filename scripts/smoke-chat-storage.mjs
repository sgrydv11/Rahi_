import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {execFileSync} from 'node:child_process';

const base=process.env.SMOKE_API_BASE_URL;
const target=new URL(base||'http://127.0.0.1:8097/api/v1');
const database=new URL((process.env.TEST_DB_URL||'').replace(/^jdbc:/,''));
assert(['localhost','127.0.0.1'].includes(target.hostname),'This write-enabled test is local only');
assert(['localhost','127.0.0.1'].includes(database.hostname)&&database.pathname==='/hoopr_test','Dedicated local test DB required');
const schema=database.searchParams.get('currentSchema');assert(/^[a-z0-9_]+$/.test(schema||''),'Explicit test schema required');
const sessions=[];
async function request(path,token,body){
 const r=await fetch(target.href.replace(/\/$/,'')+path,{method:body?'POST':'GET',headers:{...(token?{Authorization:'Bearer '+token}:{}),...(body?{'Content-Type':'application/json'}:{})},body:body?JSON.stringify(body):undefined,signal:AbortSignal.timeout(20000)});
 return {status:r.status,body:r.status===204?null:await r.json()};
}
async function account(){
 const email=randomUUID()+'@qa.example.test',password='QA-only-'+randomUUID();
 assert.equal((await request('/mobile/auth/register',null,{email,password,fullName:'Chat encryption QA',travelPreference:'BOTH'})).status,201);
 const r=await request('/mobile/auth/login',null,{email,password});assert.equal(r.status,200);sessions.push(r.body);return r.body.accessToken;
}
function stored(id){
 assert(Number.isSafeInteger(id)&&id>0);
 return execFileSync(process.env.SMOKE_PSQL_BIN||'psql',['-X','-A','-t','-h',database.hostname,'-p',database.port||'5432','-U',process.env.TEST_DB_USERNAME,'-d','hoopr_test','-v','ON_ERROR_STOP=1','-c',`SELECT body FROM chat_messages WHERE id=${id}`],{encoding:'utf8',env:{...process.env,PGPASSWORD:process.env.TEST_DB_PASSWORD,PGOPTIONS:`-c search_path=${schema}`}}).trim();
}
try{
 assert.equal((await request('/health')).status,200);
 assert.equal((await request('/chat/messages?groupId=2')).status,401);
 const a=await account(),b=await account(),text='Private QA message '+randomUUID();
 const payload={clientId:randomUUID(),groupId:2,body:text};
 const first=await request('/chat/messages',a,payload);assert.equal(first.status,200);assert.equal(first.body.body,text);
 const raw=stored(first.body.id);assert(raw.startsWith('enc:v1:'));assert(!raw.includes(text));
 const retry=await request('/chat/messages',a,payload);assert.equal(retry.status,200);assert.equal(retry.body.id,first.body.id);assert.equal(stored(first.body.id),raw);
 const reply=await request('/chat/messages',b,{clientId:randomUUID(),groupId:2,replyToId:first.body.id,body:'Private QA reply'});
 assert.equal(reply.status,200);assert.equal(reply.body.replyTo.body,text);assert(stored(reply.body.id).startsWith('enc:v1:'));
 const feed=await request('/chat/messages?groupId=2',a);assert.equal(feed.status,200);assert(feed.body.content.some(m=>m.id===reply.body.id&&m.body==='Private QA reply'));
 const groups=await request('/chat/groups',b);assert.equal(groups.status,200);assert.equal(groups.body.find(g=>g.id===2).latest.body,'Private QA reply');
 console.log(JSON.stringify({passed:true,checks:['anonymous rejection','encrypted DB body','authorized plaintext read','idempotent retry','encrypted reply','group preview'],schema}));
}finally{
 for(const session of sessions)assert.equal((await request('/mobile/auth/logout',null,{refreshToken:session.refreshToken})).status,204);
}
