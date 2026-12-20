import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { MapPin, Navigation, CheckCircle2 } from 'lucide-react';

/**
 * Browser geolocation with an honest fallback: if permission is denied or the
 * device cannot locate itself, the collector types the area manually. The
 * backend only needs the coordinates for distance estimates; the readable
 * address is stored for the recycler to find the pickup.
 */
export default function LocationPicker({ value, onChange, showAddress = true }) {
  const { t } = useTranslation();
  const [locating, setLocating] = useState(false);
  const [message, setMessage] = useState(null);
  const [denied, setDenied] = useState(false);

  const capture = () => {
    if (!navigator.geolocation) {
      setDenied(true);
      setMessage(t('newLot.locationUnavailable'));
      return;
    }
    setLocating(true);
    setMessage(null);
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setLocating(false);
        setDenied(false);
        onChange({
          ...value,
          latitude: Number(position.coords.latitude.toFixed(6)),
          longitude: Number(position.coords.longitude.toFixed(6)),
          accuracy: Math.round(position.coords.accuracy),
        });
      },
      (err) => {
        setLocating(false);
        setDenied(true);
        setMessage(
          err.code === err.PERMISSION_DENIED
            ? t('newLot.locationDenied')
            : t('newLot.locationUnavailable')
        );
      },
      { enableHighAccuracy: true, timeout: 12000, maximumAge: 60000 }
    );
  };

  const hasCoords = value?.latitude != null && value?.longitude != null;

  return (
    <div className="stack-sm">
      <div className="row">
        <button type="button" className="btn btn-secondary" onClick={capture} disabled={locating}>
          <Navigation size={17} />
          {locating ? t('newLot.locating') : t('newLot.useLocation')}
        </button>
        {hasCoords ? (
          <span className="row small" style={{ gap: 5, color: 'var(--green-700)' }}>
            <CheckCircle2 size={15} /> {t('newLot.locationCaptured')}
            <span className="muted nums">
              ({Number(value.latitude).toFixed(4)}, {Number(value.longitude).toFixed(4)})
            </span>
          </span>
        ) : null}
      </div>

      {message ? (
        <div className="form-alert warn" role="status">
          <MapPin size={16} />
          <span>{message}</span>
        </div>
      ) : null}

      {showAddress ? (
        <div className="input-grid">
          <div className="field">
            <label htmlFor="loc-address">{t('newLot.addressLabel')}</label>
            <input
              id="loc-address"
              className="input"
              value={value?.address || ''}
              onChange={(event) => onChange({ ...value, address: event.target.value })}
              placeholder="Kuniyamuthur"
              maxLength={300}
            />
          </div>
          <div className="field">
            <label htmlFor="loc-city">{t('newLot.cityLabel')}</label>
            <input
              id="loc-city"
              className="input"
              value={value?.city || ''}
              onChange={(event) => onChange({ ...value, city: event.target.value })}
              placeholder="Coimbatore"
              maxLength={120}
            />
          </div>
        </div>
      ) : null}

      {denied && !hasCoords ? (
        <div className="input-grid">
          <div className="field">
            <label htmlFor="loc-lat">{t('newLot.latitude')}</label>
            <input
              id="loc-lat"
              className="input"
              type="number"
              step="0.000001"
              min="-90"
              max="90"
              value={value?.latitude ?? ''}
              onChange={(event) =>
                onChange({ ...value, latitude: event.target.value === '' ? null : Number(event.target.value) })
              }
            />
          </div>
          <div className="field">
            <label htmlFor="loc-lng">{t('newLot.longitude')}</label>
            <input
              id="loc-lng"
              className="input"
              type="number"
              step="0.000001"
              min="-180"
              max="180"
              value={value?.longitude ?? ''}
              onChange={(event) =>
                onChange({ ...value, longitude: event.target.value === '' ? null : Number(event.target.value) })
              }
            />
          </div>
        </div>
      ) : null}
    </div>
  );
}
