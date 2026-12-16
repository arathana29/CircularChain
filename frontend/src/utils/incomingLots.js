export const emptyIncomingFilters = {
  query: '',
  material: '',
  status: '',
  city: '',
  offerStatus: '',
  minWeight: '',
  maxWeight: '',
  sort: 'newest',
};

function createdTime(lot) {
  const time = new Date(lot?.createdAt || 0).getTime();
  return Number.isFinite(time) ? time : 0;
}

function numericOrNull(value) {
  if (value === '' || value === null || value === undefined) return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

function compareNullableDesc(a, b) {
  const left = numericOrNull(a);
  const right = numericOrNull(b);
  if (left === null && right === null) return 0;
  if (left === null) return 1;
  if (right === null) return -1;
  return right - left;
}

const SORTERS = {
  newest: (a, b) => createdTime(b) - createdTime(a) || (b.lotId || 0) - (a.lotId || 0),
  oldest: (a, b) => createdTime(a) - createdTime(b) || (a.lotId || 0) - (b.lotId || 0),
  price_desc: (a, b) =>
    compareNullableDesc(a.expectedPricePerKg, b.expectedPricePerKg) || (b.lotId || 0) - (a.lotId || 0),
  value_desc: (a, b) =>
    compareNullableDesc(a.estimatedValue, b.estimatedValue) || (b.lotId || 0) - (a.lotId || 0),
  weight_desc: (a, b) =>
    compareNullableDesc(a.estimatedWeightKg, b.estimatedWeightKg) || (b.lotId || 0) - (a.lotId || 0),
  weight_asc: (a, b) => {
    const left = numericOrNull(a.estimatedWeightKg);
    const right = numericOrNull(b.estimatedWeightKg);
    if (left === null && right === null) return 0;
    if (left === null) return 1;
    if (right === null) return -1;
    return left - right || (a.lotId || 0) - (b.lotId || 0);
  },
};

/**
 * Applies the recycler's local search, filters and sorting to the permitted
 * incoming-lot list. It never adds data that the API did not return.
 */
export function filterAndSortIncomingLots(lots = [], filters = {}) {
  const active = { ...emptyIncomingFilters, ...filters };
  const query = active.query.trim().toLowerCase();
  const minWeight = numericOrNull(active.minWeight);
  const maxWeight = numericOrNull(active.maxWeight);

  const filtered = lots.filter((lot) => {
    if (active.material && !(lot.items || []).some((item) => item.materialCode === active.material)) {
      return false;
    }
    if (active.status && lot.status !== active.status) return false;
    if (active.city && (lot.city || '') !== active.city) return false;

    if (active.offerStatus) {
      if (active.offerStatus === 'NONE') {
        if (lot.myOffer) return false;
      } else if ((lot.myOffer?.status || '') !== active.offerStatus) {
        return false;
      }
    }

    const weight = numericOrNull(lot.estimatedWeightKg);
    if (minWeight !== null && (weight === null || weight < minWeight)) return false;
    if (maxWeight !== null && (weight === null || weight > maxWeight)) return false;

    if (query) {
      const haystack = [
        String(lot.lotId ?? ''),
        `#${String(lot.lotId ?? '').padStart(3, '0')}`,
        lot.status,
        lot.city,
        lot.collectorName,
        ...(lot.items || []).flatMap((item) => [item.materialCode, item.materialName]),
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      if (!haystack.includes(query)) return false;
    }
    return true;
  });

  const sorter = SORTERS[active.sort] || SORTERS.newest;
  return [...filtered].sort(sorter);
}
