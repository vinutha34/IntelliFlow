import { useEffect, useMemo, useState } from 'react';
import {
  BarChart, Bar, LineChart, Line, PieChart, Pie, Cell,
  XAxis, YAxis, Tooltip, Legend, ResponsiveContainer,
} from 'recharts';
import api from '../api';

const short = (name) => (name || '').replace(' (demo sample)', '');

export default function Reports() {
  const [d, setD] = useState(null);
  const [pipelines, setPipelines] = useState([]);
  const [executions, setExecutions] = useState([]);
  const [quality, setQuality] = useState([]);
  const [records, setRecords] = useState([]);
  const [msg, setMsg] = useState('');

  // All endpoints are owner-filtered on the backend, so charts/insights
  // only ever show the logged-in user's own pipelines and data.
  useEffect(() => {
    api.get('/dashboard').then((r) => setD(r.data)).catch(() => {});
    api.get('/pipelines').then((r) => setPipelines(r.data)).catch(() => {});
    api.get('/executions').then((r) => setExecutions(r.data)).catch(() => {});
    api.get('/quality').then((r) => setQuality(r.data)).catch(() => {});
    api.get('/records').then((r) => setRecords(r.data)).catch(() => {});
  }, []);

  const recordsPerPipeline = useMemo(() => {
    const counts = {};
    records.forEach((r) => {
      const name = short(r.pipeline?.name || 'Unknown');
      counts[name] = (counts[name] || 0) + 1;
    });
    pipelines.forEach((p) => {
      const name = short(p.name);
      if (!(name in counts)) counts[name] = 0;
    });
    return Object.entries(counts).map(([name, records]) => ({ name, records }));
  }, [records, pipelines]);

  // Latest quality score per pipeline (quality list is newest first).
  const qualityByPipeline = useMemo(() => {
    const seen = {};
    quality.forEach((q) => {
      const name = short(q.pipeline?.name || 'Unknown');
      if (!(name in seen)) seen[name] = q.qualityScore;
    });
    return Object.entries(seen).map(([name, score]) => ({ name, score }));
  }, [quality]);

  const qualityTrend = useMemo(
    () => [...quality].reverse().map((q, i) => ({
      run: i + 1,
      pipeline: short(q.pipeline?.name || ''),
      score: q.qualityScore,
    })),
    [quality],
  );

  const successVsFailed = d ? [
    { name: 'Successful', value: d.successfulExecutions },
    { name: 'Failed', value: d.failedExecutions },
  ].filter((x) => x.value > 0) : [];

  const insights = useMemo(() => {
    if (!d) return [];
    const out = [];
    const totalRuns = d.successfulExecutions + d.failedExecutions;
    if (totalRuns > 0) {
      out.push(`Success rate: ${Math.round((d.successfulExecutions / totalRuns) * 100)}% (${d.successfulExecutions} of ${totalRuns} executions).`);
    }
    if (qualityByPipeline.length) {
      const sorted = [...qualityByPipeline].sort((a, b) => b.score - a.score);
      out.push(`Best data quality: ${sorted[0].name} (${sorted[0].score}).`);
      if (sorted.length > 1) {
        const worst = sorted[sorted.length - 1];
        out.push(`Needs attention: ${worst.name} has the lowest quality score (${worst.score}) — check missing, duplicate or invalid records.`);
      }
    }
    if (recordsPerPipeline.length) {
      const top = [...recordsPerPipeline].sort((a, b) => b.records - a.records)[0];
      if (top.records > 0) out.push(`Most records collected: ${top.name} (${top.records} records).`);
    }
    out.push(`Average quality score across your pipelines: ${d.averageQualityScore}.`);
    return out;
  }, [d, qualityByPipeline, recordsPerPipeline]);

  // Download through axios so the JWT Authorization header is included
  // (a plain <a href> cannot send the header, and the route is protected).
  const downloadCsv = async () => {
    try {
      const r = await api.get('/reports/executions.csv', { responseType: 'blob' });
      const url = URL.createObjectURL(new Blob([r.data], { type: 'text/csv' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = 'executions.csv';
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setMsg('CSV download failed. Are you logged in?');
    }
  };

  return (
    <>
      <h1>Reports &amp; Analytics</h1>
      <div className="panel">
        {d
          ? <p>{d.totalRecords} records across {d.totalPipelines} pipelines.{' '}
              {d.successfulExecutions} successful, {d.failedExecutions} failed executions.{' '}
              Average quality score {d.averageQualityScore}.</p>
          : <p>Loading…</p>}
        <button className="button" onClick={downloadCsv}>Export executions CSV</button>
        {msg && <p>{msg}</p>}
      </div>

      <div className="panel">
        <h2>Insights</h2>
        {insights.length
          ? <ul>{insights.map((text) => <li key={text}>{text}</li>)}</ul>
          : <p>Run a pipeline to see insights from your data.</p>}
      </div>

      <div className="panel">
        <h2>Records per pipeline</h2>
        <ResponsiveContainer width="100%" height={260}>
          <BarChart data={recordsPerPipeline}>
            <XAxis dataKey="name" interval={0} angle={-15} textAnchor="end" height={60} />
            <YAxis allowDecimals={false} />
            <Tooltip />
            <Bar dataKey="records" fill="#4f46e5" />
          </BarChart>
        </ResponsiveContainer>
      </div>

      <div className="panel">
        <h2>Data quality by pipeline (latest run)</h2>
        <ResponsiveContainer width="100%" height={260}>
          <BarChart data={qualityByPipeline}>
            <XAxis dataKey="name" interval={0} angle={-15} textAnchor="end" height={60} />
            <YAxis domain={[0, 100]} />
            <Tooltip />
            <Bar dataKey="score" fill="#059669" />
          </BarChart>
        </ResponsiveContainer>
      </div>

      <div className="panel">
        <h2>Quality trend (per execution)</h2>
        <ResponsiveContainer width="100%" height={240}>
          <LineChart data={qualityTrend}>
            <XAxis dataKey="run" />
            <YAxis domain={[0, 100]} />
            <Tooltip />
            <Line type="monotone" dataKey="score" stroke="#4f46e5" />
          </LineChart>
        </ResponsiveContainer>
      </div>

      <div className="panel">
        <h2>Successful vs failed executions</h2>
        <ResponsiveContainer width="100%" height={240}>
          <PieChart>
            <Pie data={successVsFailed} dataKey="value" nameKey="name" label>
              <Cell fill="#059669" />
              <Cell fill="#dc2626" />
            </Pie>
            <Tooltip />
            <Legend />
          </PieChart>
        </ResponsiveContainer>
      </div>

      <div className="panel">
        <h2>Recent executions</h2>
        {executions.length ? (
          <table>
            <thead>
              <tr><th>Pipeline</th><th>Status</th><th>Fetched</th><th>Inserted</th>
                <th>Skipped</th><th>Failed</th><th>Duration (ms)</th><th>Started</th></tr>
            </thead>
            <tbody>
              {executions.slice(0, 10).map((e) => (
                <tr key={e.id}>
                  <td>{short(e.pipeline?.name)}</td>
                  <td>{e.status}</td>
                  <td>{e.recordsFetched}</td>
                  <td>{e.recordsInserted}</td>
                  <td>{e.recordsSkipped}</td>
                  <td>{e.recordsFailed}</td>
                  <td>{e.durationMs}</td>
                  <td>{e.startedAt ? new Date(e.startedAt).toLocaleString() : ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : <p>No executions yet.</p>}
      </div>
    </>
  );
}
