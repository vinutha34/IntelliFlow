import {useEffect,useState} from 'react'; import api from '../api';
export default function Quality(){const[rows,setRows]=useState([]);
useEffect(()=>{api.get('/quality').then(r=>setRows(r.data)).catch(()=>{});},[]);
return <><h1>Data Quality</h1><div className="panel">{rows.length===0?<p>No quality results yet. Run a pipeline first.</p>:
<table><thead><tr><th>Pipeline</th><th>Score</th><th>Checked</th><th>Valid</th><th>Invalid</th><th>Duplicates</th><th>Missing</th><th>Suggestions</th></tr></thead>
<tbody>{rows.map(x=><tr key={x.id}><td>{x.pipeline.name}</td><td>{x.qualityScore}</td><td>{x.totalChecked}</td><td>{x.validRecords}</td>
<td>{x.invalidRecords}</td><td>{x.duplicateRecords}</td><td>{x.missingValues}</td><td>{x.suggestions}</td></tr>)}</tbody></table>}</div></>;}
