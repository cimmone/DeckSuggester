import { useEffect, useMemo, useState } from 'react';
import { API_BASE } from '../lib/api';
import { CardImage } from './CardImage';

const LANGUAGE_NAMES = {
  en: 'English', es: 'Spanish', fr: 'French', de: 'German', it: 'Italian', pt: 'Portuguese',
  ja: 'Japanese', ko: 'Korean', ru: 'Russian', zhs: 'Simplified Chinese', zht: 'Traditional Chinese',
  he: 'Hebrew', la: 'Latin', grc: 'Ancient Greek', ar: 'Arabic', sa: 'Sanskrit', ph: 'Phyrexian',
  qya: 'Quenya',
};
const ALL_LANGUAGES = 'all';

function languageName(code) {
  return LANGUAGE_NAMES[code] || (code || 'Unknown').toUpperCase();
}

/** A dialog for choosing which printing of a card to use, showing English printings first. */
export function PrintingPicker({ card, securedFetch, onChoose, onClose }) {
  const [state, setState] = useState({ busy: true, error: null, printings: [] });
  const [language, setLanguage] = useState(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const response = await securedFetch(
          `${API_BASE}/cards/printings?name=${encodeURIComponent(card.name)}`);
        if (!response.ok) throw new Error();
        const printings = await response.json();
        if (!cancelled) setState({ busy: false, error: null, printings });
      } catch {
        if (!cancelled) setState({ busy: false, error: 'Could not load the printings of this card.', printings: [] });
      }
    })();
    return () => { cancelled = true; };
  }, [card.name, securedFetch]);

  useEffect(() => {
    function onKeyDown(event) {
      if (event.key === 'Escape') onClose();
    }
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [onClose]);

  const languages = useMemo(
    () => [...new Set(state.printings.map((printing) => printing.lang))]
      .sort((a, b) => (a === 'en' ? -1 : b === 'en' ? 1 : languageName(a).localeCompare(languageName(b)))),
    [state.printings],
  );
  const selectedLanguage = language || (languages.includes('en') ? 'en' : ALL_LANGUAGES);
  const shown = state.printings.filter(
    (printing) => selectedLanguage === ALL_LANGUAGES || printing.lang === selectedLanguage);

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true"
      aria-label={`Choose a printing of ${card.name}`} onClick={onClose}>
      <div className="modal printing-picker" onClick={(event) => event.stopPropagation()}>
        <div className="modal-heading">
          <div>
            <p className="eyebrow">Choose a printing</p>
            <h2>{card.name}</h2>
          </div>
          <button className="close-button" onClick={onClose} aria-label="Close" autoFocus>&times;</button>
        </div>
        {state.busy && (
          <div className="empty-state loading-state" role="status" aria-live="polite">
            <span className="spinner" aria-hidden="true" />
            <span>Loading printings…</span>
          </div>
        )}
        {state.error && <div className="notice error"><span>{state.error}</span></div>}
        {!state.busy && !state.error && (
          <>
            <label className="printing-language">
              <span>Language</span>
              <select value={selectedLanguage} onChange={(event) => setLanguage(event.target.value)}>
                {languages.map((code) => <option key={code} value={code}>{languageName(code)}</option>)}
                <option value={ALL_LANGUAGES}>All languages</option>
              </select>
              <small>{shown.length} {shown.length === 1 ? 'printing' : 'printings'}</small>
            </label>
            <div className="printing-grid">
              {shown.map((printing) => {
                const current = printing.scryfallId === card.scryfallId;
                return (
                  <button key={printing.scryfallId} type="button" aria-pressed={current}
                    className={`printing-option${current ? ' current' : ''}`}
                    onClick={() => onChoose(printing)}>
                    <CardImage src={`${API_BASE}/cards/${encodeURIComponent(printing.scryfallId)}/image`}
                      alt={`${card.name}, ${printing.setName}`} />
                    <strong>{printing.setName}</strong>
                    <small>
                      {(printing.setCode || '').toUpperCase()} #{printing.collectorNumber} · {languageName(printing.lang)}
                      {current && ' · Current'}
                    </small>
                  </button>
                );
              })}
            </div>
          </>
        )}
      </div>
    </div>
  );
}
