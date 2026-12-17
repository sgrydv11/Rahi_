import {GroupList} from './GroupList';
import './chat-compact.css';
import {GroupControls} from './GroupControls';
import {useContactNames} from './contactNames';
import {senderLabel} from './chatIdentity';
import {canOffer,canBook} from '../auth/capabilities';
import {Icon} from '../../app/Icon';
import { Fragment,useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { authenticatedRequest, errorMessage } from '../auth/auth';
import { useAuth } from '../auth/AuthContext';
import { ridesApi, type Ride } from '../rides/api';

import { useSearchParams } from 'react-router';
import { useCommunity,chatDay } from './Community';
import { SwipeReply } from './SwipeReply';
interface Reply {id:number;senderId:string;senderName:string;mobileNumber?:string|null;mobilePlaceholder?:boolean;body:string}
interface Message {
  groupId:number;
  replyTo:Reply|null; member:{fullName:string;travelPreference:string;memberSince:string};
  phoneShared:boolean; mobileNumber:string|null; mobilePlaceholder?:boolean;mobileVerified:boolean;
  id: number; senderId: string; senderName: string; body: string; createdAt: string;
  ride: null | { id: string; origin: string; destination: string; departureAt: string; timeZone: string;
    availableSeats: number; pricePerSeat: number; currency: string; status: string };
}
const when = (value: string, timeZone = 'Asia/Kolkata') => new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium', timeStyle: 'short', hour12: true, timeZone,
}).format(new Date(value));

export function ChatPage() {
 const contacts=useContactNames();const label=(phone?:string|null,placeholder=false)=>placeholder?`Demo member ${phone?.slice(-4).toUpperCase()||''}`.trim():senderLabel(phone,contacts.names);
 const {user}=useAuth(),community=useCommunity();const[params,setParams]=useSearchParams();const groupId=params.has('group')?Number(params.get('group')):0;
 const selected=useRef(groupId);selected.current=groupId;
 const[messages,setMessages]=useState<Message[]>([]),[offers,setOffers]=useState<Ride[]>([]),[error,setError]=useState(''),[feedError,setFeedError]=useState(''),[offerError,setOfferError]=useState(''),[notice,setNotice]=useState(''),[loaded,setLoaded]=useState(false),[busy,setBusy]=useState(false),[olderBusy,setOlderBusy]=useState(false),[hasOlder,setHasOlder]=useState(false);
 type Draft={body:string;rideId:string;reply:Reply|null};const empty:Draft={body:'',rideId:'',reply:null};
 const[drafts,setDrafts]=useState<Record<number,Draft>>({}),[member,setMember]=useState<Message|null>(null);const draft=drafts[groupId]||empty;
 const update=(value:Partial<Draft>)=>setDrafts(previous=>({...previous,[groupId]:{...(previous[groupId]||empty),...value}}));
 const pending=useRef<Record<number,{clientId:string;body:string;rideId?:string;replyToId?:number;groupId:number}>>({});
 const feed=useRef<HTMLDivElement>(null),composer=useRef<HTMLTextAreaElement>(null),dialog=useRef<HTMLDialogElement>(null),groupsMenu=useRef<HTMLDetailsElement>(null),following=useRef(true),marked=useRef(0),marking=useRef(false);
 const group=community.groups.find(g=>g.id===groupId);const title=group?.name||'Ride community';
 useEffect(()=>{if(member)dialog.current?.showModal();},[member]);
 async function mark(upToId:number){if(marking.current||upToId<=marked.current||document.visibilityState==='hidden')return;marking.current=true;try{await authenticatedRequest(`/chat/groups/${groupId}/read`,{method:'POST',body:JSON.stringify({upToId})});if(selected.current===groupId){marked.current=upToId;community.refresh();}}catch{}finally{marking.current=false;}}
 function merge(previous:Message[],incoming:Message[]){const all=new Map(previous.map(m=>[m.id,m]));incoming.forEach(m=>all.set(m.id,m));return [...all.values()].filter(m=>Date.parse(m.createdAt)>=Date.now()-7*86400000).sort((a,b)=>a.id-b.id);}
 useEffect(()=>{let alive=true,running=false,first=true,cursor=0;const c=new AbortController();setMessages([]);setLoaded(false);setHasOlder(false);setError('');setFeedError('');setNotice('');following.current=true;marked.current=0;
  if(!groupId||group?.joined===false)return()=>c.abort();
  async function refresh(){if(running||document.visibilityState==='hidden')return;running=true;try{const result=await authenticatedRequest<{content:Message[];hasOlder:boolean;nextCursor:number}>(`/chat/messages?groupId=${groupId}&after=${cursor}`,{signal:c.signal});if(!alive)return;const snapshot=cursor>0?await authenticatedRequest<{content:Message[]}>(`/chat/messages?groupId=${groupId}`,{signal:c.signal}):result;if(!alive)return;cursor=result.nextCursor;setMessages(prev=>merge(merge(prev,snapshot.content),result.content));setLoaded(true);setFeedError('');if(first){setHasOlder(result.hasOlder);first=false;}if(following.current){requestAnimationFrame(()=>{if(alive&&feed.current)feed.current.scrollTop=feed.current.scrollHeight;});const last=result.content.at(-1);if(last)void mark(last.id);}}catch(e){if(alive)setFeedError(errorMessage(e));}finally{running=false;}}
  void refresh();const timer=setInterval(()=>void refresh(),3000);const visible=()=>void refresh();document.addEventListener('visibilitychange',visible);return()=>{alive=false;c.abort();clearInterval(timer);document.removeEventListener('visibilitychange',visible);};
 },[groupId,user?.id,group?.joined]);
 async function older(){if(olderBusy||!messages.length)return;const id=groupId,top=feed.current?.scrollTop||0,height=feed.current?.scrollHeight||0;setOlderBusy(true);try{const result=await authenticatedRequest<{content:Message[];hasOlder:boolean}>(`/chat/messages?groupId=${id}&before=${messages[0].id}`);if(selected.current!==id)return;setMessages(prev=>merge(prev,result.content));setHasOlder(result.hasOlder);requestAnimationFrame(()=>{if(feed.current)feed.current.scrollTop=top+feed.current.scrollHeight-height;});}catch(e){setError(errorMessage(e));}finally{setOlderBusy(false);}}
 async function loadOffers(){setOfferError('');try{const all:Ride[]=[];for(let page=0;;page++){const result=await ridesApi.mine(page);all.push(...result.content);if(page+1>=result.totalPages)break;}setOffers(all.filter(r=>r.status==='SCHEDULED'&&Date.parse(r.departureAt)>Date.now()));}catch(e){setOfferError(errorMessage(e));}}
 function reply(message:Reply){update({reply:message});composer.current?.focus();}
 async function send(event:FormEvent){event.preventDefault();if(busy||!draft.body.trim())return;const id=groupId,next={body:draft.body.trim(),rideId:draft.rideId||undefined,replyToId:draft.reply?.id,groupId:id},old=pending.current[id];if(!old||old.body!==next.body||old.rideId!==next.rideId||old.replyToId!==next.replyToId)pending.current[id]={...next,clientId:crypto.randomUUID()};setBusy(true);setError('');setNotice('');try{const message=await authenticatedRequest<Message>('/chat/messages',{method:'POST',body:JSON.stringify(pending.current[id])});setDrafts(prev=>({...prev,[id]:empty}));delete pending.current[id];if(selected.current===id){setMessages(prev=>merge(prev,[message]));setNotice('');following.current=true;requestAnimationFrame(()=>{if(feed.current)feed.current.scrollTop=feed.current.scrollHeight;});void mark(message.id);}}catch(e){setError(errorMessage(e));}finally{setBusy(false);}}
if(!groupId||group?.joined===false)return <section className="page narrow channel-page">{community.error&&<p role="alert">{community.error}</p>}<GroupList open={id=>setParams({group:String(id)})}/></section>;
 return <section className="page narrow chat-page">
 <header className="chat-header"><Link to="/chat" replace aria-label="Back to groups"><Icon name="arrow-back-outline"/></Link><span className="chat-avatar" aria-hidden="true"><Icon name="people-outline"/></span><div><h1>{title}</h1><small>{group?.memberCount??0} members</small></div>{group?.joined!==undefined&&<GroupControls group={group} onLeave={()=>setParams({})}/>}</header>

 <p className="chat-privacy">Last 7 days · Numbers visible to group members.</p>
 {contacts.supported&&<div className="chat-contact-settings"><button type="button" disabled={contacts.busy} onClick={()=>void contacts.enable()}>{contacts.busy?'Loading…':'Use saved contact names'}</button>{contacts.message&&<small role="status">{contacts.message}</small>}</div>}
 {(error||feedError||community.error)&&<p role="alert">{error||feedError||community.error} Your draft is kept.</p>}
 <div className="chat-feed panel" ref={feed} role="log" aria-label="Community messages" aria-live="polite" aria-relevant="additions" onScroll={()=>{if(feed.current){following.current=feed.current.scrollHeight-feed.current.scrollTop-feed.current.clientHeight<100;if(following.current&&messages.length)void mark(messages.at(-1)!.id);}}}>
 {hasOlder&&<button type="button" disabled={olderBusy} onClick={()=>void older()}>{olderBusy?'Loading…':'Load earlier messages (last 7 days)'}</button>}
 {!loaded&&!feedError&&<p role="status">Loading chat…</p>}{loaded&&!messages.length&&<p>No messages in the last 7 days. Start the conversation.</p>}
 {messages.map((m,i)=><Fragment key={m.id}>{(!i||chatDay(messages[i-1].createdAt)!==chatDay(m.createdAt))&&<div className="chat-date" role="separator">{chatDay(m.createdAt)}</div>}<SwipeReply disabled={busy} reply={()=>reply(m)}><article className={`chat-message${m.senderId===user?.id?' chat-own':''}`} data-message-id={m.id}>
 {m.senderId!==user?.id&&<button className="chat-contact" type="button" aria-label={`View member details for ${m.mobileNumber||'member'}`} onClick={()=>setMember(m)}>{label(m.mobileNumber,m.mobilePlaceholder)}</button>}
 {m.replyTo&&<blockquote className="chat-quote"><strong>{m.replyTo.senderId===user?.id?'You':label(m.replyTo.mobileNumber,m.replyTo.mobilePlaceholder)}</strong><p>{m.replyTo.body}</p></blockquote>}<p className="chat-body">{m.body}</p>
 {m.ride&&<div className="chat-offer"><strong>{m.ride.origin} → {m.ride.destination}</strong><p>{when(m.ride.departureAt,m.ride.timeZone)}</p><p>{m.ride.availableSeats} seats available · {m.ride.currency} {m.ride.pricePerSeat} per seat</p>{m.ride.status==='SCHEDULED'&&Date.parse(m.ride.departureAt)>Date.now()&&m.ride.availableSeats>0?<Link className="button button-small" to={`/rides/${m.ride.id}`}>{canBook(user)?'View ride / book seats':'View ride'}</Link>:<p>This ride is no longer available to book.</p>}</div>}
 <div className="chat-message-footer"><button type="button" disabled={busy} aria-label={`Reply to ${m.senderId===user?.id?'your message':label(m.mobileNumber,m.mobilePlaceholder)}`} onClick={()=>reply(m)}><Icon name="return-up-back-outline"/>Reply</button><small>{new Date(m.createdAt).toLocaleTimeString('en-IN',{hour:'numeric',minute:'2-digit',hour12:true,timeZone:'Asia/Kolkata'})}</small></div>
 </article></SwipeReply></Fragment>)}
 </div>
 {!following.current&&(group?.unreadCount||0)>0&&<button type="button" onClick={()=>{following.current=true;if(feed.current)feed.current.scrollTop=feed.current.scrollHeight;if(messages.length)void mark(messages.at(-1)!.id);}}>New messages · Jump to latest</button>}
 <form className="chat-composer" onSubmit={send}>{notice&&<small role="status">{notice}</small>}{draft.reply&&<div className="chat-reply-draft"><div><strong>Replying to {draft.reply.senderId===user?.id?'You':label(draft.reply.mobileNumber,draft.reply.mobilePlaceholder)}</strong><p>{draft.reply.body}</p></div><button type="button" aria-label="Cancel reply" disabled={busy} onClick={()=>update({reply:null})}><Icon name="close-outline"/></button></div>}
 <div className="chat-compose-row"><textarea ref={composer} aria-label="Message" maxLength={1000} rows={2} value={draft.body} disabled={busy} onChange={e=>update({body:e.target.value})} placeholder="Message"/><button className="chat-send" aria-label={busy?'Sending…':'Send message'} disabled={busy||!draft.body.trim()}><Icon name="send-outline"/></button></div>
 {canOffer(user)&&<details className="chat-attachments"><summary>＋ Share a ride</summary><button type="button" onClick={()=>void loadOffers()}>Load my rides to share</button>{offerError&&<p role="alert">{offerError}</p>}<label>Attach one of your upcoming rides<select value={draft.rideId} disabled={busy} onChange={e=>update({rideId:e.target.value})}><option value="">Message only</option>{offers.map(r=><option key={r.id} value={r.id}>{r.origin} → {r.destination} · {when(r.departureAt,r.timeZone)}</option>)}</select></label><Link to="/rides/new">Publish a new ride</Link></details>}
 </form>
 <dialog ref={dialog} className="chat-member-dialog" aria-labelledby="chat-member-title" onClose={()=>setMember(null)} onCancel={()=>setMember(null)}>{member&&<><h2 id="chat-member-title">Member details</h2><p><strong>{member.member.fullName}</strong></p><p>{label(member.mobileNumber,member.mobilePlaceholder)}{member.mobilePlaceholder?' · Demo placeholder (not callable)':member.mobileNumber&&!member.mobileVerified?' · Unverified number':''}</p><p>Travel preference: {member.member.travelPreference==='BOTH'?'Drive and ride':member.member.travelPreference==='DRIVER'?'Drive':'Ride'}</p><p>Member since {new Date(member.member.memberSince).toLocaleDateString('en-IN',{month:'long',year:'numeric'})}</p>{member.mobileNumber&&!member.mobilePlaceholder&&<p><a className="button button-small" href={`tel:${member.mobileNumber}`}>Call {member.member.fullName}</a></p>}<button type="button" onClick={()=>dialog.current?.close()}>Close</button></>}</dialog>
 </section>;
}
