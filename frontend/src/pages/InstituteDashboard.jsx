import { useCallback, useEffect, useState } from 'react';
import { apiFetch, openInNewTab } from '../api';

export default function InstituteDashboard() {
  const [tab, setTab] = useState('PENDING');
  const [requests, setRequests] = useState([]);
  const [credentials, setCredentials] = useState([]);
  const [rejectTargetId, setRejectTargetId] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const loadTab = useCallback(async () => {
    setError('');
    try {
      if (tab === 'CREDENTIALS') {
        const data = await apiFetch('/api/institute/credentials');
        setCredentials(data);
      } else {
        const data = await apiFetch(`/api/institute/requests?status=${tab}`);
        setRequests(data);
      }
    } catch (err) {
      setError(err.message);
    }
  }, [tab]);

  useEffect(() => {
    loadTab();
  }, [loadTab]);

  const handleViewDoc = async (requestId, index) => {
    setError('');
    try {
      await openInNewTab(`/api/institute/requests/${requestId}/documents?index=${index}`);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleApprove = async (requestId) => {
    setError('');
    setSuccess('');
    setBusyId(requestId);
    try {
      const cred = await apiFetch(`/api/institute/requests/${requestId}/approve`, {
        method: 'POST',
      });
      setSuccess(`Approved request #${requestId}. Credential UID: ${cred.credentialUid} (tx: ${cred.txHash})`);
      await loadTab();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleRejectSubmit = async (e) => {
    e.preventDefault();
    if (!rejectTargetId) return;
    setError('');
    setSuccess('');
    setBusyId(rejectTargetId);
    try {
      await apiFetch(`/api/institute/requests/${rejectTargetId}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason: rejectReason }),
      });
      setSuccess(`Rejected request #${rejectTargetId}.`);
      setRejectTargetId(null);
      setRejectReason('');
      await loadTab();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleRevoke = async (credentialId) => {
    setError('');
    setSuccess('');
    setBusyId(credentialId);
    try {
      const updated = await apiFetch(`/api/institute/credentials/${credentialId}/revoke`, {
        method: 'POST',
      });
      setSuccess(`Revoked credential ${updated.credentialUid} (tx: ${updated.revokeTxHash}).`);
      await loadTab();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="container">
      <div className="page-header">
        <h1>Institute Dashboard</h1>
        <p>Review student document requests, inspect proofs, issue on-chain credentials, and revoke.</p>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {success && <div className="alert-success">{success}</div>}

      <div className="card">
        <div className="tabs">
          <button
            type="button"
            className={`tab-btn${tab === 'PENDING' ? ' active' : ''}`}
            onClick={() => setTab('PENDING')}
          >
            Pending Requests
          </button>
          <button
            type="button"
            className={`tab-btn${tab === 'APPROVED' ? ' active' : ''}`}
            onClick={() => setTab('APPROVED')}
          >
            Approved
          </button>
          <button
            type="button"
            className={`tab-btn${tab === 'REJECTED' ? ' active' : ''}`}
            onClick={() => setTab('REJECTED')}
          >
            Rejected
          </button>
          <button
            type="button"
            className={`tab-btn${tab === 'CREDENTIALS' ? ' active' : ''}`}
            onClick={() => setTab('CREDENTIALS')}
          >
            Issued Credentials
          </button>
        </div>

        {tab !== 'CREDENTIALS' ? (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Student</th>
                  <th>Type / Degree</th>
                  <th>Enrollment</th>
                  <th>Proof Docs</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {requests.length === 0 ? (
                  <tr>
                    <td colSpan={7} style={{ color: 'var(--muted)' }}>
                      No {tab.toLowerCase()} requests found.
                    </td>
                  </tr>
                ) : (
                  requests.map((req) => (
                    <tr key={req.id}>
                      <td>#{req.id}</td>
                      <td>
                        <div><strong>{req.studentName}</strong></div>
                        <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>{req.studentEmail}</div>
                      </td>
                      <td>
                        <div>{req.credentialType}</div>
                        <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>{req.degreeName || '-'}</div>
                      </td>
                      <td>{req.enrollmentNo || '-'}</td>
                      <td>
                        <div className="btn-row">
                          {Array.from({ length: req.fileCount }, (_, idx) => (
                            <button
                              key={idx}
                              type="button"
                              className="btn btn-outline btn-sm"
                              onClick={() => handleViewDoc(req.id, idx)}
                            >
                              Doc {idx + 1}
                            </button>
                          ))}
                        </div>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            req.status === 'APPROVED'
                              ? 'badge-green'
                              : req.status === 'REJECTED'
                              ? 'badge-red'
                              : 'badge-yellow'
                          }`}
                        >
                          {req.status}
                        </span>
                        {req.rejectReason && (
                          <div style={{ fontSize: '0.8rem', color: 'var(--red-text)', marginTop: '0.25rem' }}>
                            {req.rejectReason}
                          </div>
                        )}
                      </td>
                      <td>
                        {req.status === 'PENDING' ? (
                          <div className="btn-row">
                            <button
                              type="button"
                              className="btn btn-success btn-sm"
                              disabled={busyId === req.id}
                              onClick={() => handleApprove(req.id)}
                            >
                              {busyId === req.id ? 'Issuing...' : 'Approve'}
                            </button>
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              disabled={busyId === req.id}
                              onClick={() => {
                                setRejectTargetId(req.id);
                                setRejectReason('');
                              }}
                            >
                              Reject
                            </button>
                          </div>
                        ) : (
                          <span style={{ color: 'var(--muted)', fontSize: '0.85rem' }}>Reviewed</span>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Student</th>
                  <th>Degree</th>
                  <th>UID</th>
                  <th>Tx Hash</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {credentials.length === 0 ? (
                  <tr>
                    <td colSpan={6} style={{ color: 'var(--muted)' }}>
                      No credentials issued yet.
                    </td>
                  </tr>
                ) : (
                  credentials.map((cred) => (
                    <tr key={cred.id}>
                      <td><strong>{cred.studentName}</strong></td>
                      <td>{cred.degreeName}</td>
                      <td className="mono">{cred.credentialUid}</td>
                      <td className="mono">{cred.txHash || '-'}</td>
                      <td>
                        <span className={`badge ${cred.status === 'VALID' ? 'badge-green' : 'badge-red'}`}>
                          {cred.status}
                        </span>
                      </td>
                      <td>
                        {cred.status === 'VALID' ? (
                          <button
                            type="button"
                            className="btn btn-warning btn-sm"
                            disabled={busyId === cred.id}
                            onClick={() => handleRevoke(cred.id)}
                          >
                            {busyId === cred.id ? 'Revoking...' : 'Revoke'}
                          </button>
                        ) : (
                          <span style={{ color: 'var(--muted)', fontSize: '0.85rem' }}>Revoked</span>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}

        {rejectTargetId && (
          <form onSubmit={handleRejectSubmit} className="card" style={{ marginTop: '1rem', background: '#fef2f2' }}>
            <h3 style={{ marginTop: 0 }}>Reject Request #{rejectTargetId}</h3>
            <div className="form-group">
              <label>Rejection Reason</label>
              <input
                type="text"
                required
                maxLength={500}
                value={rejectReason}
                onChange={(e) => setRejectReason(e.target.value)}
                placeholder="Explain why the submission was rejected"
              />
            </div>
            <div className="btn-row">
              <button type="submit" className="btn btn-danger" disabled={busyId === rejectTargetId}>
                Confirm Reject
              </button>
              <button
                type="button"
                className="btn btn-outline"
                onClick={() => setRejectTargetId(null)}
              >
                Cancel
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
