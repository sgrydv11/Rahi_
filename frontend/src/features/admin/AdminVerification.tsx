import {useEffect,useState,type ReactNode} from 'react';
import {authenticatedRequest,errorMessage,logout} from '../auth/auth';
import {Link,useNavigate} from 'react-router';
type Status={verified:boolean;expiresIn:number};
type Challenge={challengeId:string;expiresIn:number;resendAfter:number};
export function AdminVerification({children}:{children:ReactNode}){
 const navigate=useNavigate();
 const[status,setStatus]=useState<Status|null>(null),[challenge,setChallenge]=useState<Challenge|null>(null),[code,setCode]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false),[resendAt,setResendAt]=useState(0),[now,setNow]=useState(Date.now());
 useEffect(()=>{const c=new AbortController();authenticatedRequest<Status>('/admin-auth/status',{signal:c.signal}).then(setStatus).catch(e=>{if(!c.signal.aborted)setError(errorMessage(e));});return()=>c.abort();},[]);
 useEffect(()=>{const t=setInterval(()=>setNow(Date.now()),1000);return()=>clearInterval(t);},[]);
 useEffect(()=>{if(!status?.verified)return;const t=setTimeout(()=>{setStatus({verified:false,expiresIn:0});setChallenge(null);setCode('');},status.expiresIn*1000);return()=>clearTimeout(t);},[status]);
 async function request(){setBusy(true);setError('');try{const next=await authenticatedRequest<Challenge>('/admin-auth/request',{method:'POST',body:'{}'});setChallenge(next);setCode('');setResendAt(Date.now()+next.resendAfter*1000);}catch(e){setError(errorMessage(e));}finally{setBusy(false);}}
 async function verify(){if(!challenge)return;setBusy(true);setError('');try{setStatus(await authenticatedRequest<Status>('/admin-auth/verify',{method:'POST',body:JSON.stringify({challengeId:challenge.challengeId,code})}));setCode('');}catch(e){setError(errorMessage(e));}finally{setBusy(false);}}
 if(status?.verified)return children;
 const remaining=Math.max(0,Math.ceil((resendAt-now)/1000));
 return <main className="page narrow"><h1>Verify administrator access</h1><p>Sign in with your password or Google, then confirm the code sent to your account email. Verification applies to this session for 30 minutes.</p>{error&&<p role="alert">{error}</p>}{!status&&!error?<p role="status">Checking verification…</p>:<><button className="button" disabled={busy||remaining>0} onClick={()=>void request()}>{remaining>0?`Resend in ${remaining}s`:challenge?'Resend code':'Send verification code'}</button>{challenge&&<form onSubmit={e=>{e.preventDefault();void verify();}}><label>Email code<input aria-label="Administrator email code" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required value={code} onChange={e=>setCode(e.target.value.replace(/\D/g,''))}/></label><button className="button" disabled={busy||code.length!==6}>Verify and continue</button></form>}</>}<p><Link to="/">Return home</Link></p><button disabled={busy} onClick={()=>{setBusy(true);void logout().then(()=>navigate('/login',{replace:true})).catch(e=>setError(errorMessage(e))).finally(()=>setBusy(false));}}>Sign out</button></main>;
}
