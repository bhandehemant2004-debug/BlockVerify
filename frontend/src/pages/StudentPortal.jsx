import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { apiFetch, triggerDownload } from '../api';

export default function StudentPortal() {
  const [institutes, setInstitutes] = useState([]);
  const [requests, setRequests] = useState([]);
  const [credentials, setCredentials] = useState([]);
  const [instituteId, setInstituteId] = useState('');
  const [credentialType, setCredentialType] = useState('DEGREE');
  const [enrollmentNo, setEnrollmentNo] = useState('');
  const [degreeName, setDegreeName] = useState('');
  const [files, setFiles] = useState([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const loadData = useCallback(async () => {
    try {
      const [instRes, reqRes, credRes] = await Promise.all([
        apiFetch('/api/student/institutes'),
        apiFetch('/api/student/requests'),
        apiFetch('/api/student/credentials'),
      ]);
      setInstitutes(instRes);
      setRequests(reqRes);
      setCredentials(credRes);
      setInstituteId((prev) => prev || (instRes[0]?.id ? String(instRes[0].id) : ''));
    } catch (err) {
      setError(err.message);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!instituteId) {
      setError('No authorized institute selected.');
      return;
    }
    if (!files.length) {
      setError('Please select at least one proof file (PDF/JPG/PNG).');
      return;
    }

    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      const formData = new FormData();
      formData.append('instituteId', instituteId);
      formData.append('credentialType', credentialType);
      if (enrollmentNo.trim()) formData.append('enrollmentNo', enrollmentNo.trim());
      if (degreeName.trim()) formData.append('degreeName', degreeName.trim());
      for (const f of files) {
        formData.append('files', f);
      }

      const created = await apiFetch('/api/student/requests', {
        method: 'POST',
        body: formData,
      });
      setSuccess(`Submitted request #${created.id} to ${created.instituteName}.`);
      setEnrollmentNo('');
      setDegreeName('');
      setFiles([]);
      e.target.reset();
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleDownload = async (path, fallback) => {
    setError('');
    try {
      await triggerDownload(path, fallback);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="container">
      <div className="page-header">
        <h1>Student Portal</h1>
        <p>Submit documents for verification, track request status, and download verified credentials.</p>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {success && <div className="alert-success">{success}</div>}

      <div className="card">
        <h2>Submit Document Verification Request</h2>
        <form onSubmit={handleSubmit}>
          <div className="form-grid">
            <div className="form-group">
              <label>Authorized Institute</label>
              <select value={instituteId} onChange={(e) => setInstituteId(e.target.value)} required>
                {institutes.length === 0 && <option value="">No authorized institutes available</option>}
                {institutes.map((inst) => (
                  <option key={inst.id} value={inst.id}>
                    {inst.name} ({inst.code})
                  </option>
                ))}
              </select>
            </div>

            <div className="form-group">
              <label>Credential Type</label>
              <select value={credentialType} onChange={(e) => setCredentialType(e.target.value)}>
                <option value="DEGREE">DEGREE</option>
                <option value="TENTH">TENTH</option>
                <option value="TWELFTH">TWELFTH</option>
                <option value="OTHER">OTHER</option>
              </select>
            </div>

            <div className="form-group">
              <label>Enrollment No</label>
              <input
                type="text"
                maxLength={50}
                value={enrollmentNo}
                onChange={(e) => setEnrollmentNo(e.target.value)}
                placeholder="EN2026001"
              />
            </div>

            <div className="form-group">
              <label>Degree / Certificate Name</label>
              <input
                type="text"
                maxLength={150}
                required={credentialType === 'DEGREE'}
                value={degreeName}
                onChange={(e) => setDegreeName(e.target.value)}
                placeholder="B.Tech Computer Science"
              />
            </div>
          </div>

          <div className="form-group">
            <label>Proof Documents (PDF, JPG, PNG — up to 5 files)</label>
            <input
              type="file"
              multiple
              accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
              onChange={(e) => setFiles(Array.from(e.target.files || []))}
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={submitting || institutes.length === 0}>
            {submitting ? 'Uploading...' : 'Submit Request'}
          </button>
        </form>
      </div>

      <div className="card">
        <h2>My Verified Credentials Wallet</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Degree</th>
                <th>Institute</th>
                <th>UID</th>
                <th>Status</th>
                <th>Downloads</th>
              </tr>
            </thead>
            <tbody>
              {credentials.length === 0 ? (
                <tr>
                  <td colSpan={5} style={{ color: 'var(--muted)' }}>
                    No verified credentials issued yet.
                  </td>
                </tr>
              ) : (
                credentials.map((cred) => (
                  <tr key={cred.id}>
                    <td><strong>{cred.degreeName}</strong></td>
                    <td>{cred.instituteName}</td>
                    <td className="mono">{cred.credentialUid}</td>
                    <td>
                      <span className={`badge ${cred.status === 'VALID' ? 'badge-green' : 'badge-red'}`}>
                        {cred.status}
                      </span>
                    </td>
                    <td>
                      <div className="btn-row">
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          onClick={() =>
                            handleDownload(
                              `/api/student/credentials/${cred.id}/pdf`,
                              `credential-${cred.credentialUid}.pdf`
                            )
                          }
                        >
                          Download PDF
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          onClick={() =>
                            handleDownload(
                              `/api/student/credentials/${cred.id}/qr`,
                              `qr-${cred.credentialUid}.png`
                            )
                          }
                        >
                          Download QR
                        </button>
                        <Link to={`/verify?uid=${cred.credentialUid}`} className="btn btn-outline btn-sm">
                          Verify Link
                        </Link>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <div className="card">
        <h2>My Verification Requests</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Institute</th>
                <th>Type / Degree</th>
                <th>Files</th>
                <th>Status</th>
                <th>Submitted</th>
              </tr>
            </thead>
            <tbody>
              {requests.length === 0 ? (
                <tr>
                  <td colSpan={6} style={{ color: 'var(--muted)' }}>
                    No verification requests submitted yet.
                  </td>
                </tr>
              ) : (
                requests.map((req) => (
                  <tr key={req.id}>
                    <td>#{req.id}</td>
                    <td>{req.instituteName}</td>
                    <td>
                      <div>{req.credentialType}</div>
                      <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>{req.degreeName || '-'}</div>
                    </td>
                    <td>{req.fileCount}</td>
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
                          Reason: {req.rejectReason}
                        </div>
                      )}
                    </td>
                    <td>{req.createdAt ? new Date(req.createdAt).toLocaleString() : '-'}</td>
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
