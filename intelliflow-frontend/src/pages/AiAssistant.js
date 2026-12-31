import {useState} from 'react'; import api from '../api';
export default function AiAssistant(){const[msgs,setMsgs]=useState([{role:'assistant',content:'Ask me to create a pipeline from an API URL, run a pipeline, show status, or explain a failure.'}]);
const[input,setInput]=useState('');const[conv,setConv]=useState(null);const[proposal,setProposal]=useState(null);const[busy,setBusy]=useState(false);
const send=async text=>{const m=text||input;if(!m.trim())return;setMsgs(x=>[...x,{role:'user',content:m}]);setInput('');setBusy(true);
try{const r=await api.post('/ai/chat',{conversationId:conv,message:m});setConv(r.data.conversationId);
setMsgs(x=>[...x,{role:'assistant',content:r.data.reply}]);setProposal(r.data.proposal||null);}
catch{setMsgs(x=>[...x,{role:'assistant',content:'Backend not reachable.'}]);}setBusy(false);};
const approve=async()=>{await api.post('/ai/approve-pipeline',proposal);setProposal(null);
setMsgs(x=>[...x,{role:'assistant',content:'Approved and created. Go to Data Pipelines and click Run.'}]);};
return <><h1>AI Data Engineer</h1><div className="panel chat">
{msgs.map((m,i)=><div key={i} className={'bubble '+m.role}>{m.content}</div>)}
{busy&&<p>Thinking…</p>}
{proposal&&<div className="proposal"><h3>Proposed pipeline (needs your approval)</h3>
<pre>{JSON.stringify(proposal,null,2)}</pre><button onClick={approve}>Approve & create</button></div>}
<div className="suggestions">{['Create a pipeline using https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson every day','Show status of all pipelines','How many records were collected?','Explain why my pipeline failed']
.map(s=><button key={s} onClick={()=>send(s)}>{s}</button>)}</div>
<div className="chatrow"><input value={input} onChange={e=>setInput(e.target.value)} placeholder="Ask about your pipelines…" onKeyDown={e=>e.key==='Enter'&&send()}/>
<button onClick={()=>send()}>Send</button></div></div></>;}
