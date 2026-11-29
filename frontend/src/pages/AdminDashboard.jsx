import { useCallback, useEffect, useState } from 'react';
import { apiFetch } from '../api';

export default function AdminDashboard() {
  const [stats, setStats] = useState(null);
  const [institutes, setInstitutes] = useState([]);
  const [form, setForm] = useState({
    name: '',
    code: '',
    fullName: '',
    email: '',
    password: '',
  });
  const [loading, setLoading] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const loadData = useCallback(async () => {
    try {
      const [statsRes, instRes] = await Promise.all([
        apiFetch('/api/admin/stats'),
        apiFetch('/api/admin/institutes'),
      ]);
      setStats(statsRes);
      setInstitutes(instRes);
    } catch (err) {
      setError(err.message);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    setLoading(true);
    try {
      const created = await apiFetch('/api/admin/institutes', {
        method: 'POST',
        body: JSON.stringify(form),
      });
      setSuccess(`Created institute "${created.name}" (${created.walletAddress}).`);
      setForm({ name: '', code: '', fullName: '', email: '', password: '' });
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleAuthorize = async (id) => {
    setError('');
    setSuccess('');
    setBusyId(id);
    try {
      const updated = await apiFetch(`/api/admin/institutes/${id}/authorize`, {
        method: 'POST',
      });
      setSuccess(`Authorized ${updated.name} on-chain (tx: ${updated.authorizeTxHash}).`);
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleRemove = async (id) => {
    setError('');
    setSuccess('');
    setBusyId(id);
    try {
      const res = await apiFetch(`/api/admin/institutes/${id}`, {
        method: 'DELETE',
      });
      setSuccess(res.message);
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="container">
      <div className="page-header">
        <h1>Admin Dashboard</h1>
        <p>Manage academic institutes, on-chain authorization, and issuance statistics.</p>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {success && <div className="alert-success">{success}</div>}

      {stats && (
        <div className="stats-grid">
          <div className="stat-card">
            <div className="stat-label">Total Issued</div>
            <div className="stat-value">{stats.totalIssued}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">Valid Credentials</div>
            <div className="stat-value" style={{ color: '#059669' }}>{stats.validCount}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">Revoked</div>
            <div className="stat-value" style={{ color: '#d97706' }}>{stats.revokedCount}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">Authorized Institutes</div>
            <div className="stat-value">
              {stats.authorizedInstitutes} / {stats.totalInstitutes}
            </div>
          </div>
        </div>
      )}

      <div className="card">
        <h2>Add New Institute</h2>
        <form onSubmit={handleCreate}>
          <div className="form-grid">
            <div className="form-group">
              <label>Institute Name</label>
              <input
                type="text"
                required
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                placeholder="Nagpur University"
              />
            </div>
            <div className="form-group">
              <label>Institute Code</label>
              <input
                type="text"
                required
                value={form.code}
                onChange={(e) => setForm({ ...form, code: e.target.value })}
                placeholder="NGP01"
              />
            </div>
            <div className="form-group">
              <label>Registrar Full Name (optional)</label>
              <input
                type="text"
                value={form.fullName}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                placeholder="Controller of Examinations"
              />
            </div>
            <div className="form-group">
              <label>Login Email</label>
              <input
                type="email"
                required
                value={form.email}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                placeholder="registrar@nagpur.edu"
              />
            </div>
            <div className="form-group">
              <label>Initial Password</label>
              <input
                type="password"
                required
                minLength={8}
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                placeholder="Min 8 characters"
              />
            </div>
          </div>
          <button type="submit" className="btn btn-primary" disabled={loading}>
            {loading ? 'Creating & Generating Wallet...' : 'Create Institute'}
          </button>
        </form>
      </div>

      <div className="card">
        <h2>Registered Institutes</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Code</th>
                <th>Email</th>
                <th>Wallet Address</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {institutes.length === 0 ? (
                <tr>
                  <td colSpan={6} style={{ color: 'var(--muted)' }}>
                    No institutes created yet.
                  </td>
                </tr>
              ) : (
                institutes.map((inst) => (
                  <tr key={inst.id}>
                    <td><strong>{inst.name}</strong></td>
                    <td>{inst.code}</td>
                    <td>{inst.email}</td>
                    <td className="mono">{inst.walletAddress}</td>
                    <td>
                      {!inst.enabled ? (
                        <span className="badge badge-gray">Disabled</span>
                      ) : inst.authorized ? (
                        <span className="badge badge-green">Authorized</span>
                      ) : (
                        <span className="badge badge-yellow">Not Authorized</span>
                      )}
                    </td>
                    <td>
                      <div className="btn-row">
                        {inst.enabled && !inst.authorized && (
                          <button
                            type="button"
                            className="btn btn-success btn-sm"
                            disabled={busyId === inst.id}
                            onClick={() => handleAuthorize(inst.id)}
                          >
                            {busyId === inst.id ? 'Authorizing...' : 'Authorize On-Chain'}
                          </button>
                        )}
                        {inst.enabled && (
                          <button
                            type="button"
                            className="btn btn-danger btn-sm"
                            disabled={busyId === inst.id}
                            onClick={() => handleRemove(inst.id)}
                          >
                            Remove
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
