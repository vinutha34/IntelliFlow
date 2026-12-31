import {useEffect,useState} from 'react'; import api from '../api';
export default function Monitoring(){const[rows,setRows]=useState([]);
useEffect(()=>{api.get('/executions').then(r=>setRows(r.data)).catch(()=>{});},[]);
return <><h1>Pipeline Monitoring</h1><div className="panel">{rows.length===0?<p>No executions yet.</p>:
<table><thead><tr><th>Pipeline</th><th>Status</th><th>Started</th><th>Duration ms</th><th>Fetched</th><th>Inserted</th><th>Skipped</th><th>Failed</th><th>Error</th></tr></thead>
<tbody>{rows.map(x=><tr key={x.id}><td>{x.pipeline.name}</td><td>{x.status}</td><td>{x.startedAt}</td><td>{x.durationMs}</td>
<td>{x.recordsFetched}</td><td>{x.recordsInserted}</td><td>{x.recordsSkipped}</td><td>{x.recordsFailed}</td><td>{x.errorMessage||''}</td></tr>)}</tbody></table>}</div></>;}
