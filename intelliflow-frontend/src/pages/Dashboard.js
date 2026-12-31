import {useEffect,useState} from 'react'; import api from '../api';
import {BarChart,Bar,XAxis,YAxis,Tooltip,ResponsiveContainer} from 'recharts';
export default function Dashboard(){const[d,setD]=useState(null);const[e,setE]=useState('');
useEffect(()=>{api.get('/dashboard').then(r=>setD(r.data)).catch(()=>setE('Backend not reachable. Start Spring Boot on port 8080.'));},[]);
if(e)return <p className="error">{e}</p>; if(!d)return <p>Loading…</p>;
const chart=[{name:'Success',value:d.successfulExecutions},{name:'Failed',value:d.failedExecutions}];
return <><h1>Dashboard</h1><div className="cards">
{[['Total records',d.totalRecords],['Pipelines',d.totalPipelines],['Active',d.activePipelines],
['Successful runs',d.successfulExecutions],['Failed runs',d.failedExecutions],['Avg quality',d.averageQualityScore]]
.map(([k,v])=><div className="card" key={k}><span>{k}</span><strong>{v}</strong></div>)}</div>
<div className="panel"><h3>Executions</h3><ResponsiveContainer width="100%" height={220}>
<BarChart data={chart}><XAxis dataKey="name"/><YAxis allowDecimals={false}/><Tooltip/><Bar dataKey="value" fill="#4f46e5"/></BarChart>
</ResponsiveContainer></div>
<div className="panel"><h3>Recent activity</h3>{d.recentExecutions.length===0?<p>No executions yet. Create and run a pipeline.</p>:
<table><thead><tr><th>Pipeline</th><th>Status</th><th>Fetched</th><th>Inserted</th><th>Started</th></tr></thead>
<tbody>{d.recentExecutions.map(x=><tr key={x.id}><td>{x.pipeline.name}</td><td>{x.status}</td><td>{x.recordsFetched}</td><td>{x.recordsInserted}</td><td>{x.startedAt}</td></tr>)}</tbody></table>}</div></>;}
