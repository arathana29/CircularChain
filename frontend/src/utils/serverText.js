/**
 * Safe localisation for text that the server writes into responses.
 *
 * Only exact, known server templates are translated. Anything unknown,
 * including a user-entered rejection reason appended after a colon, is kept
 * verbatim. Financial numbers and stored data are never changed.
 */

const MATERIAL_CODES = new Set([
  'PCB',
  'CABLE',
  'BATTERY',
  'MOTOR',
  'ALUMINIUM',
  'PLASTIC',
]);

const CODE_BY_NAME = {
  pcb: 'PCB',
  cable: 'CABLE',
  battery: 'BATTERY',
  motor: 'MOTOR',
  aluminium: 'ALUMINIUM',
  aluminum: 'ALUMINIUM',
  plastic: 'PLASTIC',
};

export function localizeMaterialName(t, value) {
  if (!value) return value || '';
  const raw = String(value).trim();
  const upper = raw.toUpperCase();
  const code = MATERIAL_CODES.has(upper) ? upper : CODE_BY_NAME[raw.toLowerCase()];
  return code ? t(`materials.${code}`, raw) : value;
}

function optionalReason(t, note, prefix, key) {
  if (note === prefix) return t(key);
  if (note.startsWith(`${prefix}: `)) {
    // The suffix is the user-entered reason and must stay verbatim.
    return `${t(key)}: ${note.slice(prefix.length + 2)}`;
  }
  return null;
}

export function localizeJourneyNote(t, note) {
  if (!note || typeof note !== 'string') return note;
  const text = note.trim();

  if (text === "Lot created on the collector's phone and received by the server") {
    return t('serverText.journey.created');
  }
  if (text === 'Offline lot synchronised from the collector\'s phone') {
    return t('serverText.journey.offlineSynced');
  }
  if (text === 'Collector changed the recycler') {
    return t('serverText.journey.recyclerChanged');
  }
  if (text === 'Collector edited the lot details') {
    return t('serverText.journey.lotEdited');
  }
  if (text === 'Collector confirmed receiving the recorded payment. This is a receipt statement, not a bank verification.') {
    return t('serverText.journey.paymentConfirmed');
  }

  let match = text.match(/^Collector confirmed the material: (.+)$/);
  if (match) {
    return t('serverText.journey.materialConfirmed', {
      material: localizeMaterialName(t, match[1]),
    });
  }

  match = text.match(/^Collector corrected the material from (.+) to (.+)$/);
  if (match) {
    return t('serverText.journey.materialCorrected', {
      from: localizeMaterialName(t, match[1]),
      to: localizeMaterialName(t, match[2]),
    });
  }

  match = text.match(/^Collector selected (.+)$/);
  if (match) {
    // Recycler business name is user/business-entered; keep it verbatim.
    return t('serverText.journey.recyclerSelected', { recycler: match[1] });
  }

  match = text.match(/^Recycler accepted the lot at Rs (.+) per kg$/);
  if (match) {
    return t('serverText.journey.recyclerAccepted', { price: match[1] });
  }

  match = optionalReason(t, text, 'Recycler could not take this lot',
    'serverText.journey.recyclerRejected');
  if (match) return match;

  match = text.match(/^Recycler offered Rs (.+) per kg$/);
  if (match) {
    return t('serverText.journey.recyclerOffered', { price: match[1] });
  }

  match = text.match(/^Recycler submitted (.+) kg at Rs (.+) per kg \(Rs (.+)\)\. Waiting for the collector to confirm\.$/);
  if (match) {
    return t('serverText.journey.recyclerSubmitted', {
      weight: match[1],
      price: match[2],
      total: match[3],
    });
  }

  match = text.match(/^Collector confirmed (.+) kg at Rs (.+) per kg \(Rs (.+)\)$/);
  if (match) {
    return t('serverText.journey.collectorConfirmed', {
      weight: match[1],
      price: match[2],
      total: match[3],
    });
  }

  match = optionalReason(t, text, 'Collector rejected the final weight or price',
    'serverText.journey.collectorRejected');
  if (match) return match;

  match = text.match(/^Recycler recorded a ([A-Z_]+) payment of Rs (.+) by ([A-Z_]+) \(not yet confirmed by the collector\)$/);
  if (match) {
    return t('serverText.journey.paymentRecorded', {
      status: t(`status.${match[1]}`, match[1]),
      amount: match[2],
      mode: t(`recycler.payment.${match[3]}`, match[3]),
    });
  }

  // Unknown server text or free text: leave it exactly as received.
  return note;
}

function weightText(value) {
  const number = Number(value);
  return Number.isFinite(number) ? String(number) : String(value);
}

export function localizePriceEstimate(t, estimate, materialValue) {
  if (!estimate) return '';
  const material = localizeMaterialName(t, materialValue || estimate.materialName);

  if (estimate.sourceType === 'VERIFIED_TRANSACTIONS') {
    if (estimate.verifiedSampleCount == null) return estimate.explanation || '';
    let text = t('serverText.price.verifiedBase', {
      count: estimate.verifiedSampleCount,
      material,
    });
    text += ` ${t('serverText.price.verifiedReason')}`;
    if (estimate.lotWeightKg != null && Number(estimate.lotWeightKg) > 0) {
      text += ` ${t('serverText.price.weightNote', { weight: weightText(estimate.lotWeightKg) })}`;
    }
    text += ` ${t('serverText.price.simulatedNote')}`;
    return text;
  }

  if (estimate.sourceType === 'SOURCED_MARKET') {
    if (estimate.sourcedSampleCount == null || estimate.sourcedWindowDays == null) {
      return estimate.explanation || '';
    }
    let text = t('serverText.price.sourcedBase', {
      count: estimate.sourcedSampleCount,
      material,
      days: estimate.sourcedWindowDays,
    });
    text += ` ${t('serverText.price.sourcedReason')}`;
    if (estimate.lotWeightKg != null && Number(estimate.lotWeightKg) > 0) {
      text += ` ${t('serverText.price.weightNote', { weight: weightText(estimate.lotWeightKg) })}`;
    }
    text += ` ${t('serverText.price.simulatedNote')}`;
    return text;
  }

  if (estimate.sourceType === 'INSUFFICIENT_DATA') {
    return t('serverText.price.insufficient', { material });
  }

  return estimate.explanation || '';
}

export function localizePriceStatsMessage(t, stats, materialValue) {
  if (!stats) return '';
  const material = localizeMaterialName(t, materialValue || stats.materialName);
  const days = stats.windowDays;
  if (!stats.available) {
    return t('serverText.priceStats.unavailable', { material, days });
  }
  const where = stats.location || t('serverText.priceStats.allLocations');
  if (!stats.reliable) {
    const key = stats.sampleCount === 1
      ? 'serverText.priceStats.indicativeOne'
      : 'serverText.priceStats.indicativeMany';
    return t(key, { count: stats.sampleCount, where, days });
  }
  return t('serverText.priceStats.based', {
    count: stats.sampleCount,
    where,
    days,
  });
}

export function localizeMatchExplanation(t, match, best = false) {
  if (!match) return '';
  if (match.netReturn == null || match.transportCost == null
      || match.distanceKm == null || match.pricePerKg == null
      || match.reliability == null) {
    return match.explanation || '';
  }
  let text = best ? t('serverText.match.bestPrefix') : '';
  text += t('serverText.match.body', {
    net: match.netReturn,
    transport: match.transportCost,
    distance: match.distanceKm,
    price: match.pricePerKg,
    reliability: Math.round(Number(match.reliability) * 100),
  });
  if (match.poolingSuitable) {
    text += t('serverText.match.pooling', { minQty: match.minQuantityKg });
  }
  return `${text}.`;
}
