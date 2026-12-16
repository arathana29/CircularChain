// Adds the Phase 7 translation keys. Existing keys are never overwritten.
// Run: node scripts/merge_i18n.mjs
import fs from 'node:fs';
import path from 'node:path';

const root = path.resolve('frontend/src/i18n');

const en = {
  common: {
    pageOf: 'Page {{page}} of {{total}}',
    previous: 'Previous',
    next: 'Next',
    saving: 'Saving…',
  },
  status: {
    PENDING_CONFIRMATION: 'Waiting for collector',
    DISPUTED: 'Under review',
    PAID: 'Paid',
    FAILED: 'Failed',
    QUEUED: 'Waiting to sync',
    DEAD: 'Sync failed',
    SUGGESTED: 'Suggested',
    NEEDS_REVIEW: 'Needs review',
  },
  auth: {
    demoLogins: 'Demo logins (development only)',
    logout: 'Log out',
  },
  changePin: {
    title: 'Account security',
    heading: 'Choose a new PIN',
    required: 'This account uses a temporary PIN. Please choose your own six-digit PIN to continue.',
    subtitle: 'Change your six-digit PIN.',
    current: 'Current PIN',
    new: 'New PIN',
    confirm: 'Confirm new PIN',
    newHint: 'Six digits. Do not share it with anyone.',
    sixDigits: 'PIN must be exactly 6 digits',
    mismatch: 'The two new PINs do not match',
    samePin: 'Please choose a PIN you have not used before',
    save: 'Save new PIN',
  },
  handover: {
    confirmed: 'You confirmed the handover. The earning is now recorded.',
    rejected: 'You rejected the final numbers. The lot is under review.',
    paymentConfirmed: 'Payment receipt confirmed.',
    submittedAt: 'Submitted by recycler',
    deviation: 'The final price differs from the reference price by {{percent}}%. Please check it carefully.',
    pleaseCheck: 'Please check the final weight and amount before you confirm.',
    acceptDeviation: 'I have reviewed the price difference and I accept it.',
    confirmWeightPrice: 'Confirm weight and price',
    reject: 'Reject these numbers',
    rejectHint: 'The handover will not complete. An administrator can review the case.',
    disputed: 'This handover is under review.',
    paymentStatus: 'Payment status',
    confirmReceived: 'I received this payment',
    received: 'Receipt confirmed',
    noPayment: 'No payment has been recorded yet.',
    paymentRecorded: 'Payment details saved.',
    paymentReference: 'Payment reference',
    paymentDisclaimer: 'This is a record only. CircularChain does not transfer money. The collector confirms receipt separately.',
  },
  sync: {
    loginRequired: 'Your session expired. Your saved lots are safe on this phone. Log in to sync them.',
    retryNow: 'Retry now',
  },
  admin: {
    accounts: 'accounts',
    disputesTitle: 'Disputes to review',
    disputesEmpty: 'No disputes.',
  },
  recycler: {
    recordPayment: 'Record payment',
    waitingCollector: 'Waiting for the collector to confirm the weight and amount.',
    collectorRejected: 'The collector rejected these numbers. The case is under review.',
    completedBoth: 'Both parties confirmed this handover.',
    submittedPending: 'Submitted. The collector must confirm before it is complete.',
    submittedAt: 'Submitted at',
    collectorConfirmedAt: 'Collector confirmed at',
    twoSidedHint: 'Both the collector and the recycler must confirm the final weight and amount.',
  },
  privacy: {
    link: 'Privacy notice',
    mustAccept: 'Please accept the privacy notice first.',
    consentPrefix: 'I have read and accept the',
    noticeTitle: 'Privacy notice',
    versionNote: 'Draft version 2026-01 for legal review',
    draftBadge: 'Draft for legal review',
    draftText:
      'This notice is a draft prepared for qualified Indian legal review. It is not a claim of legal compliance. The Digital Personal Data Protection Act 2023, the applicable IT Rules and consumer-protection rules must be reviewed by a lawyer before public launch.',
    whatWeCollectTitle: 'What we collect',
    whatWeCollectText:
      'Your phone number, your PIN (stored only as a secure hash), your name, your village, city and district, the location of a lot you create, lot photographs, lot weight and material, offers, handover records and payment details you record.',
    whyTitle: 'Why we use it',
    whyText:
      'To create your account, to match a lot with a recycler, to record a handover and its payment, to show your earnings, to prevent fraud and to meet legal duties.',
    phoneSharingTitle: 'Phone number sharing',
    phoneSharingText:
      'When you select a recycler, that recycler can see your name and phone number so the two of you can arrange the handover. A recycler cannot see your number before you select them.',
    locationPhotosTitle: 'Location and photos',
    locationPhotosText:
      'Location is used to rank recyclers by distance. Photos are stored privately, are never public, and are visible only to you, the recycler you selected and an administrator when a review is needed.',
    retentionTitle: 'How long we keep it',
    retentionText:
      'Financial records and the ledger stay for as long as the law requires. Audit logs are kept for a limited period. Photographs that are no longer used by a lot are removed under the retention policy.',
    rightsTitle: 'Your rights',
    rightsText:
      'You can ask to see your data, correct it, export it or close your account. You can also complain to the grievance contact below.',
    exportTitle: 'Data export',
    exportText:
      'You can download a JSON copy of your own data at any time. The export never includes another user\u2019s information.',
    closureTitle: 'Account closure and erasure',
    closureText:
      'You can request erasure. Your personal details are replaced with a pseudonym and the account is disabled. Ledger entries, handover amounts and payment records stay because they must remain complete and traceable. We do not claim complete deletion when records must be kept.',
    grievanceTitle: 'Grievance contact',
    grievanceText:
      'Grievance officer: [NAME TO BE SUPPLIED]. Email: [EMAIL TO BE SUPPLIED]. Phone: [PHONE TO BE SUPPLIED]. Address: [ADDRESS TO BE SUPPLIED]. Response time: [TO BE SUPPLIED].',
    legalTitle: 'Legal review status',
    legalText:
      'This notice, the consent text and the Tamil translation must be reviewed by a qualified lawyer and a native Tamil speaker before public use. The English text is the reference version until then.',
    contactText: 'Questions about this notice: use the grievance contact above.',
    yourDataTitle: 'Your data',
    yourDataText: 'Download your own data or request account erasure.',
    exportBtn: 'Download my data',
    exportDone: 'Your data file has been downloaded.',
    erasureBtn: 'Request erasure',
    erasureHint:
      'Your personal details will be pseudonymised and the account disabled. Financial records stay for traceability.',
    erasureDone: 'Your erasure request was recorded.',
  },
};

const ta = {
  common: {
    pageOf: 'பக்கம் {{page}} / {{total}}',
    previous: 'முந்தைய',
    next: 'அடுத்தது',
    saving: 'சேமிக்கிறது…',
  },
  status: {
    PENDING_CONFIRMATION: 'விவசாயி உறுதிப்படுத்த காத்திருக்கிறது',
    DISPUTED: 'பரிசீலனையில்',
    PAID: 'பணம் செலுத்தப்பட்டது',
    FAILED: 'தோல்வி',
    QUEUED: 'ஒத்திசைவுக்கு காத்திருக்கிறது',
    DEAD: 'ஒத்திசைவு தோல்வி',
    SUGGESTED: 'பரிந்துரை',
    NEEDS_REVIEW: 'மீள்பார்வை தேவை',
  },
  auth: {
    demoLogins: 'மாதிரி உள்நுழைவுகள் (உருவாக்க நிலை மட்டும்)',
    logout: 'வெளியேறு',
  },
  changePin: {
    title: 'கணக்கு பாதுகாப்பு',
    heading: 'புதிய PIN தேர்வு செய்யுங்கள்',
    required: 'இந்தக் கணக்கு தற்காலிக PIN பயன்படுத்துகிறது. தொடர உங்கள் சொந்த 6 இலக்க PIN தேர்வு செய்யுங்கள்.',
    subtitle: 'உங்கள் 6 இலக்க PIN மாற்றுங்கள்.',
    current: 'தற்போதைய PIN',
    new: 'புதிய PIN',
    confirm: 'புதிய PIN உறுதிப்படுத்து',
    newHint: '6 இலக்கங்கள். யாரிடமும் சொல்ல வேண்டாம்.',
    sixDigits: 'PIN 6 இலக்கங்களாக இருக்க வேண்டும்',
    mismatch: 'இரண்டு புதிய PIN பொருந்தவில்லை',
    samePin: 'முன்பு பயன்படுத்தாத PIN தேர்வு செய்யுங்கள்',
    save: 'புதிய PIN சேமி',
  },
  handover: {
    confirmed: 'ஒப்படைப்பை உறுதிப்படுத்தினீர்கள். வருவாய் பதிவாகிவிட்டது.',
    rejected: 'இறுதி எண்களை நிராகரித்தீர்கள். பரிசீலனையில் உள்ளது.',
    paymentConfirmed: 'பணம் பெற்றது உறுதிப்படுத்தப்பட்டது.',
    submittedAt: 'மறுசுழற்சியாளர் சமர்ப்பித்தது',
    deviation: 'இறுதி விலை குறிப்பு விலையிலிருந்து {{percent}}% வேறுபடுகிறது. கவனமாக பார்க்கவும்.',
    pleaseCheck: 'உறுதிப்படுத்தும் முன் இறுதி எடை மற்றும் தொகையை பார்க்கவும்.',
    acceptDeviation: 'விலை வேறுபாட்டை பார்த்து ஏற்றுக்கொள்கிறேன்.',
    confirmWeightPrice: 'எடை மற்றும் விலையை உறுதிப்படுத்து',
    reject: 'இந்த எண்களை நிராகரி',
    rejectHint: 'ஒப்படைப்பு முடிவடையாது. நிர்வாகி பரிசீலிக்கலாம்.',
    disputed: 'இந்த ஒப்படைப்பு பரிசீலனையில் உள்ளது.',
    paymentStatus: 'பணம் நிலை',
    confirmReceived: 'இந்தப் பணம் கிடைத்தது',
    received: 'பெறுதல் உறுதி',
    noPayment: 'இன்னும் பணம் பதிவாகவில்லை.',
    paymentRecorded: 'பணம் விவரங்கள் சேமிக்கப்பட்டன.',
    paymentReference: 'பணம் குறிப்பு',
    paymentDisclaimer: 'இது பதிவு மட்டும். CircularChain பணம் அனுப்பாது. விவசாயி தனியாக பெற்றதை உறுதிப்படுத்துவார்.',
  },
  sync: {
    loginRequired: 'உங்கள் அமர்வு முடிந்தது. சேமித்த லாட்டுகள் இந்த ஃபோனில் பாதுகாப்பாக உள்ளன. ஒத்திசைக்க உள்நுழையுங்கள்.',
    retryNow: 'மீண்டும் முயற்சி',
  },
  admin: {
    accounts: 'கணக்குகள்',
    disputesTitle: 'பரிசீலிக்க வேண்டிய பிணக்குகள்',
    disputesEmpty: 'பிணக்குகள் இல்லை.',
  },
  recycler: {
    recordPayment: 'பணம் பதிவு செய்',
    waitingCollector: 'எடை மற்றும் தொகையை விவசாயி உறுதிப்படுத்த காத்திருக்கிறது.',
    collectorRejected: 'விவசாயி இந்த எண்களை நிராகரித்தார். பரிசீலனையில் உள்ளது.',
    completedBoth: 'இரு தரப்பும் இந்த ஒப்படைப்பை உறுதிப்படுத்தினர்.',
    submittedPending: 'சமர்ப்பிக்கப்பட்டது. முடிவதற்கு விவசாயி உறுதிப்படுத்த வேண்டும்.',
    submittedAt: 'சமர்ப்பித்த நேரம்',
    collectorConfirmedAt: 'விவசாயி உறுதிப்படுத்திய நேரம்',
    twoSidedHint: 'இறுதி எடை மற்றும் தொகையை விவசாயி மற்றும் மறுசுழற்சியாளர் இருவரும் உறுதிப்படுத்த வேண்டும்.',
  },
  privacy: {
    link: 'தனியுரிமை அறிவிப்பு',
    mustAccept: 'முதலில் தனியுரிமை அறிவிப்பை ஏற்றுக்கொள்ளுங்கள்.',
    consentPrefix: 'நான் படித்து ஏற்றுக்கொள்கிறேன்:',
    noticeTitle: 'தனியுரிமை அறிவிப்பு',
    versionNote: 'சட்ட மீள்பார்வைக்கான வரைவு 2026-01',
    draftBadge: 'சட்ட மீள்பார்வைக்கான வரைவு',
    draftText:
      'இந்த அறிவிப்பு இந்திய சட்ட நிபுணர் மீள்பார்வைக்காக தயாரிக்கப்பட்ட வரைவு. இது சட்ட இணக்கத்திற்கான உறுதிமொழி அல்ல. DPDP சட்டம் 2023, IT விதிகள் மற்றும் நுகர்வோர் பாதுகாப்பு விதிகளை பொது வெளியீட்டுக்கு முன் வழக்கறிஞர் பரிசீலிக்க வேண்டும்.',
    whatWeCollectTitle: 'நாங்கள் சேமிப்பது',
    whatWeCollectText:
      'உங்கள் ஃபோன் எண், PIN (பாதுகாப்பான ஹாஷ் வடிவில் மட்டும்), பெயர், கிராமம், நகரம், மாவட்டம், நீங்கள் உருவாக்கும் லாட் இடம், லாட் புகைப்படங்கள், எடை மற்றும் பொருள், விலைக் கோரிக்கைகள், ஒப்படைப்பு மற்றும் பணம் விவரங்கள்.',
    whyTitle: 'ஏன் பயன்படுத்துகிறோம்',
    whyText:
      'கணக்கு உருவாக்க, லாட்டை மறுசுழற்சியாளருடன் இணைக்க, ஒப்படைப்பு மற்றும் பணத்தை பதிவு செய்ய, வருவாயை காட்ட, மோசடியை தடுக்க மற்றும் சட்ட கடமைகளை நிறைவேற்ற.',
    phoneSharingTitle: 'ஃபோன் எண் பகிர்வு',
    phoneSharingText:
      'நீங்கள் ஒரு மறுசுழற்சியாளரை தேர்வு செய்தால், ஒப்படைப்பை ஒழுங்கு செய்ய அவர் உங்கள் பெயரையும் ஃபோன் எண்ணையும் பார்க்கலாம். நீங்கள் தேர்வு செய்யும் முன் அவர் எண்ணை பார்க்க முடியாது.',
    locationPhotosTitle: 'இடம் மற்றும் புகைப்படங்கள்',
    locationPhotosText:
      'இடம் தூரத்தின்படி மறுசுழற்சியாளர்களை வரிசைப்படுத்த பயன்படுகிறது. புகைப்படங்கள் தனிப்பட்ட முறையில் சேமிக்கப்படும், பொதுவில் இருக்காது; நீங்கள், நீங்கள் தேர்வு செய்த மறுசுழற்சியாளர் மற்றும் தேவைப்படின் நிர்வாகி மட்டும் பார்க்கலாம்.',
    retentionTitle: 'எவ்வளவு காலம் வைத்திருக்கிறோம்',
    retentionText:
      'நிதி பதிவுகள் மற்றும் லெட்ஜர் சட்டம் கோரும் காலம் வரை இருக்கும். தணிக்கை பதிவுகள் குறிப்பிட்ட காலம் மட்டும். பயன்படுத்தப்படாத புகைப்படங்கள் கொள்கையின்படி நீக்கப்படும்.',
    rightsTitle: 'உங்கள் உரிமைகள்',
    rightsText:
      'உங்கள் தரவை பார்க்க, திருத்த, பதிவிறக்க அல்லது கணக்கை மூட கேட்கலாம். கீழே உள்ள குறைதீர் தொடர்புக்கும் புகார் செய்யலாம்.',
    exportTitle: 'தரவு பதிவிறக்கம்',
    exportText:
      'எப்போது வேண்டுமானாலும் உங்கள் தரவின் JSON நகலை பதிவிறக்கலாம். மற்றவர் தகவல் அதில் இருக்காது.',
    closureTitle: 'கணக்கு மூடுதல் மற்றும் நீக்கம்',
    closureText:
      'நீக்கம் கோரலாம். உங்கள் தனிப்பட்ட விவரங்கள் புனைபெயருடன் மாற்றப்படும், கணக்கு முடக்கப்படும். லெட்ஜர், ஒப்படைப்பு தொகை மற்றும் பணம் பதிவுகள் முழுமையாக இருக்க வேண்டும் என்பதால் இருக்கும். வைத்திருக்க வேண்டிய பதிவுகளை முழுமையாக நீக்கியதாக நாங்கள் கூறமாட்டோம்.',
    grievanceTitle: 'குறைதீர் தொடர்பு',
    grievanceText:
      'குறைதீர் அதிகாரி: [பெயர் நிரப்ப வேண்டும்]. மின்னஞ்சல்: [மின்னஞ்சல் நிரப்ப வேண்டும்]. ஃபோன்: [எண் நிரப்ப வேண்டும்]. முகவரி: [முகவரி நிரப்ப வேண்டும்]. பதில் நேரம்: [நிரப்ப வேண்டும்].',
    legalTitle: 'சட்ட மீள்பார்வை நிலை',
    legalText:
      'இந்த அறிவிப்பு, ஒப்புதல் உரை மற்றும் தமிழ் மொழிபெயர்ப்பு பொது பயன்பாட்டுக்கு முன் தகுதியான வழக்கறிஞர் மற்றும் தமிழ் தாய்மொழி நிபுணரால் பரிசீலிக்கப்பட வேண்டும். அது வரை ஆங்கில உரை முதன்மை.',
    contactText: 'இந்த அறிவிப்பு பற்றி கேள்விகள்: மேலே உள்ள குறைதீர் தொடர்பை பயன்படுத்துங்கள்.',
    yourDataTitle: 'உங்கள் தரவு',
    yourDataText: 'உங்கள் தரவை பதிவிறக்கலாம் அல்லது கணக்கு நீக்கத்தை கோரலாம்.',
    exportBtn: 'என் தரவை பதிவிறக்கு',
    exportDone: 'உங்கள் தரவு கோப்பு பதிவிறக்கப்பட்டது.',
    erasureBtn: 'நீக்கத்தை கோரு',
    erasureHint: 'உங்கள் தனிப்பட்ட விவரங்கள் புனைபெயராக்கப்படும், கணக்கு முடக்கப்படும். நிதி பதிவுகள் இருக்கும்.',
    erasureDone: 'உங்கள் நீக்க கோரிக்கை பதிவாகிவிட்டது.',
  },
};

function setMissing(target, source, pathParts = []) {
  let added = 0;
  for (const [key, value] of Object.entries(source)) {
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      target[key] = target[key] || {};
      added += setMissing(target[key], value, [...pathParts, key]);
    } else if (target[key] === undefined) {
      target[key] = value;
      added += 1;
    }
  }
  return added;
}

function read(file) {
  return JSON.parse(fs.readFileSync(path.join(root, file), 'utf8'));
}

function flatten(obj, prefix = '', out = {}) {
  for (const [key, value] of Object.entries(obj)) {
    const full = prefix ? `${prefix}.${key}` : key;
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      flatten(value, full, out);
    } else {
      out[full] = value;
    }
  }
  return out;
}

const enJson = read('en.json');
const taJson = read('ta.json');

const enAdded = setMissing(enJson, en);
const taAdded = setMissing(taJson, ta);

fs.writeFileSync(path.join(root, 'en.json'), `${JSON.stringify(enJson, null, 2)}\n`);
fs.writeFileSync(path.join(root, 'ta.json'), `${JSON.stringify(taJson, null, 2)}\n`);

const enKeys = Object.keys(flatten(enJson)).sort();
const taKeys = Object.keys(flatten(taJson)).sort();
const missingInTa = enKeys.filter((key) => !taKeys.includes(key));
const extraInTa = taKeys.filter((key) => !enKeys.includes(key));

console.log(`en keys added: ${enAdded}; ta keys added: ${taAdded}`);
console.log(`en total: ${enKeys.length}; ta total: ${taKeys.length}`);
console.log(`missing in ta: ${missingInTa.length}`);
console.log(`extra in ta: ${extraInTa.length}`);
if (missingInTa.length || extraInTa.length) {
  console.log('missing:', missingInTa.slice(0, 20));
  console.log('extra:', extraInTa.slice(0, 20));
  process.exit(1);
}
