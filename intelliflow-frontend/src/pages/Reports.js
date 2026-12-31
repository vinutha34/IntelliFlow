import { useEffect, useState } from 'react';
import api from '../api';

export default function Reports() {
  const [d, setD] = useState(null);
  const [msg, setMsg] = useState('');

  useEffect(() => {
    api.get('/dashboard').then((r) => setD(r.data)).catch(() => {});
  }, []);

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
    </>
  );
}
