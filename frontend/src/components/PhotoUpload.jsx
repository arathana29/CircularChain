import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Camera, CheckCircle2, ImagePlus, UploadCloud } from 'lucide-react';
import { uploadImage } from '../services/api.js';

/**
 * Lets the collector take or choose a photo.
 * When online the file is uploaded immediately; when offline the File object is
 * handed back so NewLot can keep it in IndexedDB until connectivity returns.
 */
export default function PhotoUpload({ value, onChange, disabled = false }) {
  const { t } = useTranslation();
  const fileRef = useRef(null);
  const cameraRef = useRef(null);
  const [preview, setPreview] = useState(value?.url || null);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (value?.url) setPreview(value.url);
  }, [value?.url]);

  useEffect(() => {
    return () => {
      if (preview?.startsWith('blob:')) URL.revokeObjectURL(preview);
    };
  }, [preview]);

  const handleFile = async (file) => {
    if (!file) return;
    setError(null);
    const localUrl = URL.createObjectURL(file);
    setPreview(localUrl);
    onChange({ file, path: null, url: null, preview: localUrl });

    if (!navigator.onLine) {
      return; // keep the file for the offline queue
    }
    setUploading(true);
    try {
      const uploaded = await uploadImage(file);
      onChange({ file, path: uploaded.path, url: uploaded.url, preview: localUrl });
    } catch (err) {
      setError(err.message || t('newLot.photoFailed'));
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="stack-sm">
      <div
        className="row"
        style={{
          gap: 14,
          alignItems: 'flex-start',
        }}
      >
        <div
          style={{
            width: 104,
            height: 104,
            borderRadius: 14,
            overflow: 'hidden',
            border: '1px dashed var(--border-strong)',
            background: 'var(--surface-2)',
            display: 'grid',
            placeItems: 'center',
            flex: '0 0 auto',
          }}
        >
          {preview ? (
            <img src={preview} alt={t('lots.photo')} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
          ) : (
            <ImagePlus size={26} className="muted" />
          )}
        </div>

        <div className="stack-sm grow">
          <div className="row">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => cameraRef.current?.click()}
              disabled={disabled || uploading}
            >
              <Camera size={17} />
              {preview ? t('newLot.retake') : t('newLot.takePhoto')}
            </button>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => fileRef.current?.click()}
              disabled={disabled || uploading}
            >
              {t('newLot.choosePhoto')}
            </button>
          </div>
          <span className="field-hint">{t('newLot.photoHint')}</span>
          {uploading ? (
            <span className="row small muted" style={{ gap: 6 }}>
              <UploadCloud size={15} /> {t('newLot.uploadingPhoto')}
            </span>
          ) : value?.path ? (
            <span className="row small" style={{ gap: 6, color: 'var(--green-700)' }}>
              <CheckCircle2 size={15} /> {t('newLot.photoUploaded')}
            </span>
          ) : null}
          {error ? <span className="field-error">{error}</span> : null}
        </div>
      </div>

      <input
        ref={cameraRef}
        type="file"
        accept="image/*"
        capture="environment"
        hidden
        onChange={(event) => handleFile(event.target.files?.[0])}
      />
      <input
        ref={fileRef}
        type="file"
        accept="image/jpeg,image/png,image/webp"
        hidden
        onChange={(event) => handleFile(event.target.files?.[0])}
      />
    </div>
  );
}
