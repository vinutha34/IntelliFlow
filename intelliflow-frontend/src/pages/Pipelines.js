import {useEffect,useState} from 'react'; import api from '../api';
export default function Pipelines(){const[list,setList]=useState([]);const[msg,setMsg]=useState('');
const presets=[
{name:'USGS Earthquakes (M4.5+, past day)',description:'Real-time earthquake events from USGS GeoJSON feed',apiUrl:'https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson'},
{name:'Bengaluru Weather (hourly)',description:'Open-Meteo hourly temperature, humidity and precipitation for Bengaluru',apiUrl:'https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1'},
{name:'Spring Framework Repos',description:'GitHub public repositories from the spring-projects organisation',apiUrl:'https://api.github.com/orgs/spring-projects/repos?per_page=20&sort=updated'},
{name:'Data Engineering Books',description:'Open Library catalogue search results',apiUrl:'https://openlibrary.org/search.json?q=data+engineering&limit=20&fields=key,title,author_name,first_publish_year'}];
const[csvFile,setCsvFile]=useState(null);const[csvName,setCsvName]=useState('');
const[form,setForm]=useState({...presets[0],httpMethod:'GET',scheduleIntervalMinutes:''});
const load=()=>api.get('/pipelines').then(r=>setList(r.data)).catch(()=>setMsg('Backend not reachable.'));
useEffect(load,[]);
const create=async e=>{e.preventDefault();await api.post('/pipelines',{...form,scheduleIntervalMinutes:form.scheduleIntervalMinutes?Number(form.scheduleIntervalMinutes):null});setMsg('Pipeline created.');load();};
const run=async id=>{setMsg('Running…');const r=await api.post(`/pipelines/${id}/run`);setMsg(`Run ${r.data.status}: fetched ${r.data.recordsFetched}, inserted ${r.data.recordsInserted}, skipped ${r.data.recordsSkipped}`);load();};
const uploadCsv=async e=>{e.preventDefault();if(!csvFile){setMsg('Choose a CSV file first.');return;}
const data=new FormData();data.append('file',csvFile);if(csvName)data.append('name',csvName);
setMsg('Uploading CSV…');try{const r=await api.post('/pipelines/upload-csv',data,{headers:{'Content-Type':'multipart/form-data'}});
setMsg(`CSV ${r.data.status}: fetched ${r.data.recordsFetched}, inserted ${r.data.recordsInserted}, skipped ${r.data.recordsSkipped}, failed ${r.data.recordsFailed}, quality ${r.data.qualityScore}`);load();}
catch(err){setMsg('CSV upload failed: '+((err.response&&err.response.data&&err.response.data.error)||err.message));}};
return <><h1>Data Pipelines</h1>{msg&&<p className="msg">{msg}</p>}
<div className="panel"><p>Relevant public data sources (no API key):</p>{presets.map(p=><button key={p.name} type="button" onClick={()=>setForm({...form,...p})}>{p.name}</button>)}</div>
<form className="panel form" onSubmit={create}>
<input value={form.name} onChange={e=>setForm({...form,name:e.target.value})} placeholder="Name" required/>
<input value={form.apiUrl} onChange={e=>setForm({...form,apiUrl:e.target.value})} placeholder="External REST API URL" required/>
<input value={form.description} onChange={e=>setForm({...form,description:e.target.value})} placeholder="Description"/>
<select value={form.httpMethod} onChange={e=>setForm({...form,httpMethod:e.target.value})}><option>GET</option><option>POST</option></select>
<input type="number" value={form.scheduleIntervalMinutes} onChange={e=>setForm({...form,scheduleIntervalMinutes:e.target.value})} placeholder="Schedule minutes (optional)"/>
<button>Create pipeline</button></form>
<form className="panel form" onSubmit={uploadCsv}><p>Or upload your own CSV file (header row required):</p>
<input value={csvName} onChange={e=>setCsvName(e.target.value)} placeholder="Pipeline name (optional)"/>
<input type="file" accept=".csv,text/csv" onChange={e=>setCsvFile(e.target.files[0]||null)}/>
<button>Upload CSV</button></form>
<div className="panel">{list.length===0?<p>No pipelines yet.</p>:<table><thead><tr><th>Name</th><th>Source</th><th>API URL</th><th>Enabled</th><th>Last run</th><th>Actions</th></tr></thead>
<tbody>{list.map(p=><tr key={p.id}><td>{p.name}</td><td>{p.sourceType==='CSV_UPLOAD'?'CSV upload':'API'}</td><td className="url">{p.apiUrl}</td><td>{p.enabled?'Yes':'No'}</td><td>{p.lastRunAt||'Never'}</td>
<td>{p.sourceType!=='CSV_UPLOAD'&&<button onClick={()=>run(p.id)}>Run</button>} <button onClick={async()=>{await api.post(`/pipelines/${p.id}/toggle`);load();}}>Toggle</button>{' '}
<button onClick={async()=>{await api.delete(`/pipelines/${p.id}`);load();}}>Delete</button></td></tr>)}</tbody></table>}</div></>;}
