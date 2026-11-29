import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Html5Qrcode } from 'html5-qrcode';
import { apiFetch } from '../api';

function extractUidFromQrText(decodedText) {
  const trimmed = (decodedText || '').trim();
  try {
    const parsed = new URL(trimmed);
    const uidParam = parsed.searchParams.get('uid');
    if (uidParam) return uidParam.trim();
  } catch {
    // Not a URL; treat as raw credential UID
  }
  return trimmed;
}

export default function VerifyPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [mode, setMode] = useState('qr');
  const [uidInput, setUidInput] = useState(() => searchParams.get('uid') || '');
  const [pdfFile, setPdfFile] = useState(null);
  const [scanning, setScanning] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState(null);
  const scannerRef = useRef(null);

  const stopScanner = useCallback(async () => {
    const instance = scannerRef.current;
    scannerRef.current = null;
    if (instance) {
      try {
        if (instance.isScanning) {
          await instance.stop();
        }
        instance.clear();
      } catch {
        // Ignore cleanup errors
      }
    }
    setScanning(false);
  }, []);

  const verifyUid = useCallback(async (uid) => {
    const cleanUid = (uid || '').trim();
    if (!cleanUid) {
      setError('Please enter or scan a credential UID.');
      return;
    }
    setError('');
    setLoading(true);
    try {
      const data = await apiFetch(`/api/verify/uid/${encodeURIComponent(cleanUid)}`);
      setResult(data);
    } catch (err) {
      setResult(null);
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const queryUid = searchParams.get('uid');
    if (queryUid) {
      setUidInput(queryUid);
      verifyUid(queryUid);
    }
  }, [searchParams, verifyUid]);

  useEffect(() => {
    return () => {
      stopScanner();
    };
  }, [stopScanner]);

  const startScanner = async () => {
    setError('');
    setResult(null);
    await stopScanner();
    try {
      const html5Qr = new Html5Qrcode('qr-reader');
      scannerRef.current = html5Qr;
      setScanning(true);
      await html5Qr.start(
        { facingMode: 'environment' },
        { fps: 10, qrbox: { width: 240, height: 240 } },
        async (decodedText) => {
          const extractedUid = extractUidFromQrText(decodedText);
          setUidInput(extractedUid);
          setSearchParams({ uid: extractedUid });
          await stopScanner();
          await verifyUid(extractedUid);
        },
        () => {
          // Ignore per-frame decode misses
        }
      );
    } catch (err) {
      setScanning(false);
      setError(
        `Camera access failed (${err?.message || 'permission denied or no camera'}). You can enter the UID manually or upload the PDF.`
      );
    }
  };

  const handleUidSubmit = async (e) => {
    e.preventDefault();
    const cleanUid = extractUidFromQrText(uidInput);
    setUidInput(cleanUid);
    setSearchParams(cleanUid ? { uid: cleanUid } : {});
    await verifyUid(cleanUid);
  };

  const handlePdfSubmit = async (e) => {
    e.preventDefault();
    if (!pdfFile) {
      setError('Please select a credential PDF file.');
      return;
    }
    setError('');
    setLoading(true);
    try {
      const formData = new FormData();
      formData.append('file', pdfFile);
      const data = await apiFetch('/api/verify/upload', {
        method: 'POST',
        body: formData,
      });
      setResult(data);
    } catch (err) {
      setResult(null);
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const switchMode = async (nextMode) => {
    await stopScanner();
    setMode(nextMode);
    setError('');
  };

  const resultClass =
    result?.status === 'VALID'
      ? 'result-card result-valid'
      : result?.status === 'REVOKED'
      ? 'result-card result-revoked'
      : 'result-card result-tampered';

  const resultHeading =
    result?.status === 'VALID'
      ? 'VALID CREDENTIAL'
      : result?.status === 'REVOKED'
      ? 'REVOKED CREDENTIAL'
      : 'TAMPERED / NOT VERIFIED';

  return (
    <div className="container">
      <div className="page-header">
        <h1>Public Credential Verifier</h1>
        <p>Fake Degree? Verify in 2 Seconds. No login required.</p>
      </div>

      <div className="card">
        <div className="tabs">
          <button
            type="button"
            className={`tab-btn${mode === 'qr' ? ' active' : ''}`}
            onClick={() => switchMode('qr')}
          >
            Scan QR / Enter UID
          </button>
          <button
            type="button"
            className={`tab-btn${mode === 'pdf' ? ' active' : ''}`}
            onClick={() => switchMode('pdf')}
          >
            Upload PDF
          </button>
        </div>

        {error && <div className="alert-error">{error}</div>}

        {mode === 'qr' ? (
          <div>
            <div className="btn-row" style={{ marginBottom: '1rem' }}>
              {!scanning ? (
                <button type="button" className="btn btn-primary" onClick={startScanner}>
                  Start QR Camera Scan
                </button>
              ) : (
                <button type="button" className="btn btn-outline" onClick={stopScanner}>
                  Stop Camera
                </button>
              )}
            </div>

            <div id="qr-reader" className={scanning ? 'qr-reader-box' : ''} />

            <form onSubmit={handleUidSubmit} style={{ marginTop: '1rem' }}>
              <div className="form-group">
                <label htmlFor="uid-input">Credential UID or Verification URL</label>
                <input
                  id="uid-input"
                  type="text"
                  value={uidInput}
                  onChange={(e) => setUidInput(e.target.value)}
                  placeholder="Paste credential UUID or scanned URL"
                />
              </div>
              <button type="submit" className="btn btn-primary" disabled={loading}>
                {loading ? 'Verifying...' : 'Verify by UID'}
              </button>
            </form>
          </div>
        ) : (
          <form onSubmit={handlePdfSubmit}>
            <div className="form-group">
              <label htmlFor="verify-pdf">Select Credential PDF</label>
              <input
                id="verify-pdf"
                type="file"
                accept="application/pdf,.pdf"
                onChange={(e) => setPdfFile(e.target.files?.[0] || null)}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              {loading ? 'Checking SHA-256 on Blockchain...' : 'Verify Uploaded PDF'}
            </button>
          </form>
        )}

        {result && (
          <div className={resultClass}>
            <div className="result-header">
              <span>{result.status === 'VALID' ? '✅' : result.status === 'REVOKED' ? '⚠️' : '❌'}</span>
              <span>{resultHeading}</span>
            </div>
            <div>{result.message}</div>

            {result.status !== 'TAMPERED' && (
              <div className="result-meta">
                <div>
                  <div className="stat-label">Student</div>
                  <strong>{result.studentName}</strong>
                </div>
                <div>
                  <div className="stat-label">Degree / Credential</div>
                  <strong>{result.degreeName}</strong>
                </div>
                <div>
                  <div className="stat-label">Issuing Institute</div>
                  <strong>{result.instituteName}</strong>
                </div>
                <div>
                  <div className="stat-label">Issued At</div>
                  <strong>{result.issuedAt ? new Date(result.issuedAt).toLocaleString() : '-'}</strong>
                </div>
                {result.txHash && (
                  <div style={{ gridColumn: '1 / -1' }}>
                    <div className="stat-label">On-Chain Transaction Hash</div>
                    <div className="mono">{result.txHash}</div>
                  </div>
                )}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
