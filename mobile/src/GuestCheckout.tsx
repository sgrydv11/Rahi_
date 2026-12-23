import {useEffect,useState} from 'react';
import {requestGuestOtp,verifyEmailOtp,type User} from './api';
import {LegalChecks} from './LegalChecks';
import {Button,Card,Copy,ErrorText,Field,useAction} from './ui';

export function GuestCheckout({onVerified}:{onVerified:(user:User)=>void}){
  const[email,setEmail]=useState(''),[code,setCode]=useState('');
  const[terms,setTerms]=useState(false),[privacy,setPrivacy]=useState(false);
  const[challenge,setChallenge]=useState<{challengeId:string;expiresIn:number}|null>(null);
  const[resendAt,setResendAt]=useState(0),[expiresAt,setExpiresAt]=useState(0),[now,setNow]=useState(Date.now());
  const action=useAction();
  useEffect(()=>{const timer=setInterval(()=>setNow(Date.now()),1000);return()=>clearInterval(timer);},[]);
  const remaining=Math.max(0,Math.ceil((resendAt-now)/1000));
  async function send(){
    if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())||email.trim().length>254)throw new Error('Enter a valid email address.');
    if(!terms||!privacy)throw new Error('Accept the Terms & Conditions and Privacy Policy.');
    if(remaining)return;
    const next=await requestGuestOtp(email.trim(),terms,privacy);setChallenge(next);setCode('');setResendAt(Date.now()+60000);setExpiresAt(Date.now()+next.expiresIn*1000);setNow(Date.now());
  }
  return <Card><Copy>Book as a guest</Copy><Copy>Verify your email here. No password or separate signup is needed. New guests receive a passenger account automatically to manage bookings.</Copy>
    {challenge?<Copy>Email: {email}</Copy>:<Field label="Guest email" value={email} change={setEmail}/>}
    <LegalChecks terms={terms} privacy={privacy} setTerms={setTerms} setPrivacy={setPrivacy} disabled={action.busy||!!challenge}/>
    {!challenge?<Button label={action.busy?'Sending…':'Send email code'} disabled={action.busy||!terms||!privacy||remaining>0} onPress={()=>void action.run(send)}/>:<>
      <Copy>A six-digit code was sent to your email. It expires in five minutes.</Copy>
      <Field label="Guest email code" numeric value={code} change={value=>setCode(value.replace(/\D/g,'').slice(0,6))}/>
      {now>=expiresAt&&<Copy>This code has expired. Request another code.</Copy>}
      <Button label={action.busy?'Verifying…':'Verify email and continue'} disabled={action.busy||code.length!==6||now>=expiresAt} onPress={()=>void action.run(async()=>onVerified(await verifyEmailOtp(challenge.challengeId,code)))}/>
      <Button variant="link" label={remaining?`Resend code in ${remaining}s`:'Resend code'} disabled={action.busy||remaining>0} onPress={()=>void action.run(send)}/>
      <Button variant="link" label="Change email" disabled={action.busy} onPress={()=>{setChallenge(null);setCode('');}}/>
    </>}
    <ErrorText message={action.error}/><Copy>Pay the driver directly. No online payment is collected.</Copy>
  </Card>;
}
