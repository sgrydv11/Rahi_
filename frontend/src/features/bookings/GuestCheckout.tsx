import {useEffect,useState,type FormEvent} from 'react';
import {Link} from 'react-router';
import {errorMessage,requestGuestOtp,verifyEmailOtp} from '../auth/auth';

export function GuestCheckout(){
  const [email,setEmail]=useState(''),[code,setCode]=useState('');
  const [terms,setTerms]=useState(false),[privacy,setPrivacy]=useState(false);
  const [challenge,setChallenge]=useState<{challengeId:string;expiresIn:number}|null>(null);
  const [resendAt,setResendAt]=useState(0),[expiresAt,setExpiresAt]=useState(0),[now,setNow]=useState(Date.now());
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  useEffect(()=>{const timer=setInterval(()=>setNow(Date.now()),1000);return()=>clearInterval(timer);},[]);
  const remaining=Math.max(0,Math.ceil((resendAt-now)/1000));
  async function send(){
    if(busy||remaining)return;
    setBusy(true);setError('');
    try{const next=await requestGuestOtp(email.trim(),terms,privacy);setChallenge(next);setCode('');setResendAt(Date.now()+60000);setExpiresAt(Date.now()+next.expiresIn*1000);setNow(Date.now());}
    catch(e){setError(errorMessage(e));}finally{setBusy(false);}
  }
  async function submit(e:FormEvent){e.preventDefault();if(!challenge){await send();return;}
    if(busy)return;setBusy(true);setError('');
    try{await verifyEmailOtp(challenge.challengeId,code);}catch(e){setError(errorMessage(e));}finally{setBusy(false);}
  }
  return <form className="panel auth-form" onSubmit={submit} aria-busy={busy}>
    <h2>Book as a guest</h2><p>Verify your email to continue here. No password or separate signup is needed. A passenger account is created automatically for new guests to manage their bookings.</p>
    <label>Email<input aria-label="Guest email" type="email" autoComplete="email" required maxLength={254} value={email} disabled={busy||!!challenge} onChange={e=>setEmail(e.target.value)}/></label>
    <label><input type="checkbox" checked={terms} required disabled={busy||!!challenge} onChange={e=>setTerms(e.target.checked)}/>I accept the <Link to="/terms" target="_blank" rel="noopener noreferrer">Terms &amp; Conditions</Link></label>
    <label><input type="checkbox" checked={privacy} required disabled={busy||!!challenge} onChange={e=>setPrivacy(e.target.checked)}/>I accept the <Link to="/privacy" target="_blank" rel="noopener noreferrer">Privacy Policy</Link></label>
    {challenge&&<><p role="status">A six-digit code was sent to {email}. It expires in five minutes.</p><label>Email code<input aria-label="Guest email code" inputMode="numeric" autoComplete="one-time-code" required pattern="[0-9]{6}" maxLength={6} value={code} disabled={busy} onChange={e=>setCode(e.target.value.replace(/\D/g,''))}/></label>
      {now>=expiresAt&&<p role="alert">This code has expired. Request another code.</p>}
      <button type="button" className="button button-secondary" disabled={busy||remaining>0} onClick={()=>void send()}>{remaining?`Resend code in ${remaining}s`:'Resend code'}</button>
      <button type="button" className="button button-secondary" disabled={busy} onClick={()=>{setChallenge(null);setCode('');setError('');}}>Change email</button></>}
    {error&&<p role="alert">{error}</p>}
    <button className="button" disabled={busy||!terms||!privacy||(!!challenge&&(code.length!==6||now>=expiresAt))||(!challenge&&remaining>0)}>{busy?'Please wait…':challenge?'Verify email and continue':'Send email code'}</button>
    <p>Choose direct payment to the driver at confirmation. No online payment is collected.</p>
  </form>;
}
