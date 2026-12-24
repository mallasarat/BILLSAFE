import { createContext, useContext, useEffect, useState } from 'react';

export type AppLocale = 'en' | 'hi' | 'te';

const LANG_STORAGE_KEY = 'billsafe_lang';

export const LOCALE_LABELS: Record<AppLocale, string> = {
  en: 'English',
  hi: 'हिन्दी (Hindi)',
  te: 'తెలుగు (Telugu)',
};

const DICTIONARY = {
  en: {
    'nav.home': 'Home',
    'nav.vault': 'Vault',
    'nav.add': 'Add bill',
    'nav.claims': 'Claims',
    'nav.broke': 'Something broke',
    'nav.settings': 'Settings',
    'status.active': 'Warranty active',
    'status.expiring': 'Warranty ending soon',
    'status.expired': 'Warranty ended',
    'status.unknown': 'Warranty date missing',
    'home.attention': 'What needs attention',
    'home.addBill': 'Add bill',
    'home.somethingBroke': 'Something broke',
    'broke.title': 'Something broke',
    'broke.subtitle': 'Pick an item to see warranty status, bill, brand contact, and complaint draft on one screen.',
    'broke.selectItem': 'Select an item',
    'broke.warrantyStatus': 'Warranty status',
    'broke.bill': 'Saved bill & receipt',
    'broke.brandContact': 'Brand contact',
    'broke.complaintDraft': 'Complaint draft',
    'broke.copyDraft': 'Copy draft',
    'broke.downloadPdf': 'Download PDF',
    'broke.saveClaim': 'Track as claim',
    'settings.title': 'Settings & Privacy',
    'settings.language': 'Language',
    'settings.appLock': 'PIN App Lock',
    'settings.household': 'Household Sharing',
    'settings.backup': 'Export & Restore',
  },
  hi: {
    'nav.home': 'होम',
    'nav.vault': 'वॉल्ट',
    'nav.add': 'बिल जोड़ें',
    'nav.claims': 'क्लेम',
    'nav.broke': 'कुछ खराब हो गया',
    'nav.settings': 'सेटिंग्स',
    'status.active': 'वारंटी चालू है',
    'status.expiring': 'वारंटी जल्द समाप्त होगी',
    'status.expired': 'वारंटी समाप्त हो गई',
    'status.unknown': 'वारंटी तारीख उपलब्ध नहीं',
    'home.attention': 'जिस पर ध्यान देना ज़रूरी है',
    'home.addBill': 'बिल जोड़ें',
    'home.somethingBroke': 'कुछ खराब हो गया',
    'broke.title': 'कुछ खराब हो गया',
    'broke.subtitle': 'एक ही स्क्रीन पर वारंटी स्थिति, बिल, ब्रांड संपर्क और शिकायत ड्राफ्ट देखने के लिए सामान चुनें।',
    'broke.selectItem': 'सामान चुनें',
    'broke.warrantyStatus': 'वारंटी स्थिति',
    'broke.bill': 'सहेजा गया बिल',
    'broke.brandContact': 'ब्रांड संपर्क',
    'broke.complaintDraft': 'शिकायत ड्राफ्ट',
    'broke.copyDraft': 'ड्राफ्ट कॉपी करें',
    'broke.downloadPdf': 'PDF डाउनलोड करें',
    'broke.saveClaim': 'क्लेम के रूप में ट्रैक करें',
    'settings.title': 'सेटिंग्स और गोपनीयता',
    'settings.language': 'भाषा',
    'settings.appLock': 'PIN ऐप लॉक',
    'settings.household': 'परिवार के साथ साझा करें',
    'settings.backup': 'एक्सपोर्ट और रीस्टोर',
  },
  te: {
    'nav.home': 'హోమ్',
    'nav.vault': 'వాల్ట్',
    'nav.add': 'బిల్లు జోడించండి',
    'nav.claims': 'క్లెయిమ్స్',
    'nav.broke': 'ఏదైనా పాడైంది',
    'nav.settings': 'సెట్టింగ్‌లు',
    'status.active': 'వారంటీ అమలులో ఉంది',
    'status.expiring': 'వారంటీ త్వరలో ముగుస్తుంది',
    'status.expired': 'వారంటీ ముగిసింది',
    'status.unknown': 'వారంటీ తేదీ లేదు',
    'home.attention': 'గమనించవలసినవి',
    'home.addBill': 'బిల్లు జోడించండి',
    'home.somethingBroke': 'ఏదైనా పాడైంది',
    'broke.title': 'ఏదైనా పాడైంది',
    'broke.subtitle': 'ఒకే స్క్రీన్‌పై వారంటీ స్థితి, బిల్లు, బ్రాండ్ సంప్రదింపు మరియు ఫిర్యాదు డ్రాఫ్ట్ చూడటానికి వస్తువును ఎంచుకోండి.',
    'broke.selectItem': 'వస్తువును ఎంచుకోండి',
    'broke.warrantyStatus': 'వారంటీ స్థితి',
    'broke.bill': 'సేవ్ చేసిన బిల్లు',
    'broke.brandContact': 'బ్రాండ్ సంప్రదింపు',
    'broke.complaintDraft': 'ఫిర్యాదు డ్రాఫ్ట్',
    'broke.copyDraft': 'డ్రాఫ్ట్ కాపీ చేయండి',
    'broke.downloadPdf': 'PDF డౌన్‌లోడ్ చేయండి',
    'broke.saveClaim': 'క్లెయిమ్‌గా ట్రాక్ చేయండి',
    'settings.title': 'సెట్టింగ్‌లు & గోప్యత',
    'settings.language': 'భాష',
    'settings.appLock': 'PIN యాప్ లాక్',
    'settings.household': 'కుటుంబంతో షేరింగ్',
    'settings.backup': 'ఎగుమతి & పునరుద్ధరణ',
  },
} as const;

export type TranslationKey = keyof typeof DICTIONARY.en;

interface I18nContextValue {
  locale: AppLocale;
  setLocale: (next: AppLocale) => void;
  t: (key: TranslationKey) => string;
}

const I18nContext = createContext<I18nContextValue>({
  locale: 'en',
  setLocale: () => {},
  t: (key) => DICTIONARY.en[key],
});

function loadInitialLocale(): AppLocale {
  try {
    const raw = localStorage.getItem(LANG_STORAGE_KEY);
    if (raw === 'hi' || raw === 'te' || raw === 'en') return raw;
  } catch {
    // ignore storage errors
  }
  return 'en';
}

export function I18nProvider({ children }: { children: React.ReactNode }) {
  const [locale, setLocaleState] = useState<AppLocale>(() => loadInitialLocale());

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  const setLocale = (next: AppLocale) => {
    setLocaleState(next);
    try {
      localStorage.setItem(LANG_STORAGE_KEY, next);
    } catch {
      // ignore storage errors
    }
  };

  const t = (key: TranslationKey): string => DICTIONARY[locale][key] ?? DICTIONARY.en[key];

  return (
    <I18nContext.Provider value={{ locale, setLocale, t }}>
      {children}
    </I18nContext.Provider>
  );
}

export function useI18n(): I18nContextValue {
  return useContext(I18nContext);
}
