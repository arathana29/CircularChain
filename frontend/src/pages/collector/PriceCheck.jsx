import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AlertTriangle,
  ArrowDownRight,
  ArrowUpRight,
  Info,
  Minus,
  Search,
  TrendingUp,
} from 'lucide-react';
import { useFetch } from '../../hooks/useFetch.js';
import { listMaterials } from '../../services/materials.js';
import { getPriceEstimate, getPriceStats } from '../../services/prices.js';
import {
  Badge,
  Card,
  ErrorState,
  Field,
  LoadingBlock,
  PageHead,
  Spinner,
} from '../../components/ui.jsx';
import MaterialIcon from '../../components/MaterialIcon.jsx';
import PriceChart from '../../components/PriceChart.jsx';
import { formatDate, formatMoney, formatNumber } from '../../utils/format.js';
import {
  localizeMaterialName,
  localizePriceEstimate,
  localizePriceStatsMessage,
} from '../../utils/serverText.js';

function TrendBadge({ trend, percent }) {
  const { t } = useTranslation();
  const map = {
    UP: { tone: 'green', icon: <ArrowUpRight size={13} />, label: t('price.up') },
    DOWN: { tone: 'red', icon: <ArrowDownRight size={13} />, label: t('price.down') },
    FLAT: { tone: 'grey', icon: <Minus size={13} />, label: t('price.flat') },
    UNKNOWN: { tone: 'grey', icon: <Minus size={13} />, label: t('price.unknown') },
  };
  const entry = map[trend] || map.UNKNOWN;
  return (
    <span className="row" style={{ gap: 8 }}>
      <Badge tone={entry.tone}>
        {entry.icon} {entry.label}
      </Badge>
      {percent != null ? (
        <span className="small muted">{t('price.trendPercent', { value: formatNumber(percent, 1) })}</span>
      ) : null}
    </span>
  );
}

export default function PriceCheck() {
  const { t } = useTranslation();
  const { data: materials, loading: materialsLoading, error: materialsError, reload } = useFetch(
    () => listMaterials(),
    []
  );
  const [materialId, setMaterialId] = useState(null);
  const [city, setCity] = useState('');
  const [cityApplied, setCityApplied] = useState('');
  const [offerInput, setOfferInput] = useState('');
  const [offerApplied, setOfferApplied] = useState(null);
  const [stats, setStats] = useState(null);
  const [estimate, setEstimate] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!materialId && materials?.length) {
      setMaterialId(materials[0].id);
    }
  }, [materials, materialId]);

  const load = async () => {
    if (!materialId) return;
    setLoading(true);
    setError(null);
    try {
      const [result, meta] = await Promise.all([
        getPriceStats(materialId, {
          city: cityApplied || undefined,
          offer: offerApplied ?? undefined,
        }),
        getPriceEstimate(materialId, { city: cityApplied || undefined }).catch(() => null),
      ]);
      setStats(result);
      setEstimate(meta);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [materialId, cityApplied, offerApplied]);

  if (materialsLoading) return <LoadingBlock label={t('price.checking')} />;
  if (materialsError) return <ErrorState message={materialsError.message} onRetry={reload} retryLabel={t('common.retry')} />;

  const materialCode = materials?.find((material) => material.id === stats?.materialId)?.code;

  return (
    <>
      <PageHead title={t('price.title')} subtitle={t('price.subtitle')} />

      <div className="split">
        <div className="stack">
          <Card>
            <div className="grid grid-2" style={{ gap: 12, marginBottom: 14 }}>
              <Field label={t('price.material')}>
                <select
                  className="select"
                  value={materialId || ''}
                  onChange={(event) => {
                    setMaterialId(Number(event.target.value));
                    setOfferApplied(null);
                    setOfferInput('');
                  }}
                >
                  {(materials || []).map((material) => (
                    <option key={material.id} value={material.id}>
                      {t(`materials.${material.code}`, material.name)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t('price.cityOptional')} hint={t('price.locationAll')}>
                <div className="row" style={{ gap: 8, flexWrap: 'nowrap' }}>
                  <input
                    className="input"
                    value={city}
                    placeholder="Coimbatore"
                    onChange={(event) => setCity(event.target.value)}
                    onKeyDown={(event) => {
                      if (event.key === 'Enter') {
                        event.preventDefault();
                        setCityApplied(city.trim());
                      }
                    }}
                  />
                  <button
                    type="button"
                    className="icon-btn"
                    aria-label={t('common.search')}
                    onClick={() => setCityApplied(city.trim())}
                  >
                    <Search size={17} />
                  </button>
                </div>
              </Field>
            </div>

            {loading ? (
              <LoadingBlock label={t('price.checking')} />
            ) : error ? (
              <ErrorState message={error.message} onRetry={load} retryLabel={t('common.retry')} />
            ) : stats ? (
              <div className="stack">
                <div className="row-between">
                  <span className="row" style={{ gap: 10 }}>
                    <span className="tile-icon" style={{ width: 38, height: 38 }}>
                      <MaterialIcon code={materials?.find((m) => m.id === materialId)?.code} size={19} />
                    </span>
                    <span>
                      <div className="card-title">
                        {localizeMaterialName(t, materialCode || stats.materialName)}
                      </div>
                      <div className="card-sub">
                        {stats.windowDays === 90 ? t('price.windowFallback') : t('price.windowPrimary')} ·{' '}
                        {t('price.samples', { count: stats.sampleCount, days: stats.windowDays })}
                      </div>
                    </span>
                  </span>
                  <Badge tone={stats.reliable ? 'green' : stats.available ? 'amber' : 'red'}>
                    {stats.reliable ? t('price.reliable') : stats.available ? t('price.indicative') : t('price.unavailable')}
                  </Badge>
                </div>

                {stats.available ? (
                  <>
                    <div className="row-between" style={{ alignItems: 'flex-end' }}>
                      <div>
                        <div className="small muted">{t('price.range')}</div>
                        <div className="nums" style={{ fontSize: '1.9rem', fontWeight: 680, color: 'var(--green-900)', letterSpacing: '-0.02em' }}>
                          {formatMoney(stats.lowerPrice)} – {formatMoney(stats.upperPrice)}
                        </div>
                        <div className="small muted">
                          {t('price.midpoint')} <strong className="nums">{formatMoney(stats.midpoint)}</strong>
                          {' · '}
                          {t('price.average')} <span className="nums">{formatMoney(stats.averagePrice)}</span>
                        </div>
                      </div>
                      <TrendBadge trend={stats.trend} percent={stats.trendPercent} />
                    </div>

                    <div className="price-meter">
                      <div className="price-meter-track">
                        <span
                          className="price-meter-marker"
                          style={{
                            left: `${Math.max(4, Math.min(96, 50 + ((offerApplied - stats.midpoint) / Math.max(1, stats.midpoint)) * 100))}%`,
                            display: offerApplied ? 'block' : 'none',
                            background: stats.offerBelowMarket ? 'var(--accent)' : 'var(--green-900)',
                          }}
                        />
                      </div>
                      <div className="price-meter-labels">
                        <span>{formatMoney(stats.lowerPrice)} ({t('price.lower')})</span>
                        <span>{formatMoney(stats.upperPrice)} ({t('price.upper')})</span>
                      </div>
                    </div>

                    <div className="small muted">
                      {localizePriceStatsMessage(t, stats, materialCode)}
                    </div>

                    {estimate ? (
                      <div className="card flat tight" style={{ background: 'var(--surface-2)' }}>
                        <div className="row" style={{ gap: 8, flexWrap: 'wrap', marginBottom: 6 }}>
                          <span className="small strong">{t('price.provenance')}</span>
                          <Badge tone={estimate.sourceType === 'VERIFIED_TRANSACTIONS' ? 'green' : 'blue'}>
                            {estimate.sourceType === 'VERIFIED_TRANSACTIONS'
                              ? t('price.verifiedTransactions')
                              : estimate.sourceType === 'SOURCED_MARKET'
                                ? t('price.sourcedMarket')
                                : t('price.insufficient')}
                          </Badge>
                          <Badge tone="grey">{t('price.confidence')}: {estimate.confidence}</Badge>
                        </div>
                        <p className="small" style={{ margin: 0 }}>
                          {localizePriceEstimate(t, estimate, materialCode)}
                        </p>
                        <p className="tiny muted" style={{ marginTop: 6 }}>{t('price.neverFinal')}</p>
                      </div>
                    ) : null}

                    <div className="row small muted" style={{ gap: 14 }}>
                      <span>
                        {stats.location ? t('price.locationScope', { city: stats.location }) : t('price.locationAll')}
                      </span>
                      <span>·</span>
                      <span>
                        {t('common.updated')}: {formatDate(stats.windowTo)}
                      </span>
                    </div>

                    <div>
                      <div className="card-title" style={{ fontSize: '0.92rem', marginBottom: 6 }}>
                        {t('price.chartTitle')}
                      </div>
                      <PriceChart points={stats.history} emptyLabel={t('price.chartEmpty')} />
                    </div>
                  </>
                ) : (
                  <>
                    <div className="form-alert warn">
                      <AlertTriangle size={17} />
                      <div>
                        <strong>{t('price.unavailable')}.</strong>{' '}
                        {t('price.unavailableHelp', {
                          material: localizeMaterialName(t, materialCode || stats.materialName),
                          days: stats.windowDays,
                        })}
                      </div>
                    </div>

                    {stats.demoSamples?.length ? (
                      <div className="card flat tight" style={{ background: 'var(--accent-soft)', borderColor: '#EFD6C8' }}>
                        <div className="row-between" style={{ marginBottom: 8 }}>
                          <Badge tone="terracotta">{t('price.demoTitle')}</Badge>
                          <span className="tiny muted">{t('price.records', { count: stats.simulatedRecordCount })}</span>
                        </div>
                        <p className="small" style={{ color: '#7A4A31' }}>
                          {t('price.demoNote')}
                        </p>
                        <div className="list" style={{ marginTop: 8 }}>
                          {stats.demoSamples.slice(0, 5).map((sample, index) => (
                            <div className="list-row" key={`${sample.date}-${index}`} style={{ padding: '8px 0' }}>
                              <span className="list-main small">{formatDate(sample.date)}</span>
                              <span className="list-main small muted">{sample.location}</span>
                              <strong className="nums">{formatMoney(sample.pricePerKg)}/kg</strong>
                            </div>
                          ))}
                        </div>
                        <p className="tiny muted" style={{ marginTop: 8 }}>
                          {stats.disclaimer}
                        </p>
                      </div>
                    ) : null}
                  </>
                )}

                {stats.sources?.length ? (
                  <div>
                    <div className="small strong" style={{ marginBottom: 6 }}>
                      {t('price.sources')}
                    </div>
                    <div className="list">
                      {stats.sources.map((source) => (
                        <div className="list-row" key={source.source} style={{ padding: '8px 0' }}>
                          <span className="list-main small">{source.source}</span>
                          <span className="small muted nowrap">{formatDate(source.lastDate)}</span>
                          <span className="badge badge-grey">{source.recordCount}</span>
                        </div>
                      ))}
                    </div>
                  </div>
                ) : (
                  <span className="small muted">{t('price.sourcesEmpty')}</span>
                )}
              </div>
            ) : null}
          </Card>

          <Card>
            <div className="card-head">
              <div>
                <div className="card-title">{t('price.disclaimerTitle')}</div>
                <div className="card-sub">{t('price.disclaimerText')}</div>
              </div>
              <Info size={18} className="muted" />
            </div>
            <div className="small muted">{t('serverText.priceStats.disclaimer')}</div>
          </Card>
        </div>

        <Card style={{ position: 'sticky', top: 84 }}>
          <div className="card-title">{t('price.offerTitle')}</div>
          <p className="card-sub">{t('price.offerHint')}</p>

          <form
            onSubmit={(event) => {
              event.preventDefault();
              setOfferApplied(offerInput === '' ? null : Number(offerInput));
            }}
            style={{ marginTop: 12 }}
          >
            <Field label={`${t('common.pricePerKg')} (₹)`}>
              <input
                className="input"
                type="number"
                min="0.01"
                step="0.01"
                inputMode="decimal"
                value={offerInput}
                onChange={(event) => setOfferInput(event.target.value)}
                placeholder="190"
              />
            </Field>
            <button type="submit" className="btn btn-primary btn-block" style={{ marginTop: 12 }}>
              <TrendingUp size={17} /> {t('price.checkOffer')}
            </button>
          </form>

          <hr className="divider" style={{ margin: '16px 0' }} />

          {stats?.offer != null && stats.midpoint != null ? (
            <div className="stack-sm">
              <div className="row-between">
                <span className="muted small">{t('price.midpoint')}</span>
                <strong className="nums">{formatMoney(stats.midpoint)}</strong>
              </div>
              <div className="row-between">
                <span className="muted small">{t('price.offerLabel')}</span>
                <strong className="nums">{formatMoney(stats.offer)}</strong>
              </div>
              <div className={`form-alert ${stats.offerBelowMarket ? 'error' : 'success'}`}>
                <span>
                  {t('price.offerDeviation', { value: formatNumber(stats.offerDeviationPercent, 2) })}
                  <br />
                  <strong>{stats.offerBelowMarket ? t('price.belowMarket') : t('price.fairOffer')}</strong>
                </span>
              </div>
              <span className="tiny muted">
                {t('price.warningBelow', { value: formatNumber(stats.lowOfferThresholdPercent, 1) })}
              </span>
            </div>
          ) : (
            <span className="small muted">{t('price.noOffer')}</span>
          )}

          {loading ? (
            <div className="row small muted" style={{ marginTop: 12, gap: 6 }}>
              <Spinner /> {t('common.loading')}
            </div>
          ) : null}
        </Card>
      </div>
    </>
  );
}
