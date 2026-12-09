import { useEffect, useMemo, useState } from 'react';
import { API_BASE } from '../lib/api';
import { AddCardBox } from './AddCardBox';

const MAX_COMMANDERS = 2;

function sameName(first, second) {
  return first.toLowerCase() === second.toLowerCase();
}

function DeckCardSelect({ label, names, onChoose }) {
  return (
    <select aria-label={label} value="" onChange={(event) => onChoose(event.target.value)}>
      <option value="">Choose from this deck…</option>
      {names.map((name) => <option key={name} value={name}>{name}</option>)}
    </select>
  );
}

/** Reselects a deck's commanders and companion, saving every change together. */
export function SignatureCardsDialog({ deck, securedFetch, onSaved, onClose }) {
  const [commanders, setCommanders] = useState((deck.signatureCards || []).map((card) => card.name));
  const [companion, setCompanion] = useState(deck.companion?.name || null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    function onKeyDown(event) {
      if (event.key === 'Escape') onClose();
    }
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [onClose]);

  // Includes the chosen cards, so that picking one for the other slot moves it there.
  const deckNames = useMemo(() => {
    const names = [...(deck.signatureCards || []), ...(deck.companion ? [deck.companion] : []),
      ...(deck.cards || []).filter((card) => card.includedInDeck !== false)]
      .map((card) => card.name);
    return [...new Set(names)].sort((a, b) => a.localeCompare(b));
  }, [deck]);
  const commanderChoices = deckNames.filter((name) => !commanders.some((chosen) => sameName(chosen, name)));
  const companionChoices = deckNames.filter((name) => !(companion && sameName(companion, name)));

  function addCommander(name) {
    if (!name || commanders.some((chosen) => sameName(chosen, name)) || commanders.length >= MAX_COMMANDERS) return;
    setCommanders([...commanders, name]);
    if (companion && sameName(companion, name)) setCompanion(null);
  }

  function chooseCompanion(name) {
    if (!name) return;
    setCompanion(name);
    setCommanders(commanders.filter((chosen) => !sameName(chosen, name)));
  }

  async function save() {
    setSaving(true);
    setError(null);
    try {
      const response = await securedFetch(`${API_BASE}/decks/${encodeURIComponent(deck.id)}/signature-cards`, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ commanders, companion }),
      });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || 'The signature cards could not be saved.');
      onSaved(body);
    } catch (saveError) {
      setError(saveError.message);
      setSaving(false);
    }
  }

  return (
    <div className="modal-backdrop signature-dialog-backdrop" role="dialog" aria-modal="true"
      aria-label="Change signature cards" onClick={onClose}>
      <div className="modal signature-dialog" onClick={(event) => event.stopPropagation()}>
        <div className="modal-heading">
          <div><p className="eyebrow">{deck.name}</p><h2>Signature cards</h2></div>
          <button className="close-button" onClick={onClose} aria-label="Close" autoFocus>&times;</button>
        </div>

        <section className="signature-slot">
          <h3>Commanders</h3>
          <p>Choose one or two. A commander you replace goes back into the deck list.</p>
          <ul className="signature-chips" aria-label="Chosen commanders">
            {commanders.map((name) => (
              <li key={name}>
                {name}
                <button type="button" aria-label={`Remove ${name} as commander`}
                  onClick={() => setCommanders(commanders.filter((chosen) => chosen !== name))}>&times;</button>
              </li>
            ))}
          </ul>
          {commanders.length < MAX_COMMANDERS && (
            <div className="signature-pickers">
              <DeckCardSelect label="Commander from this deck" names={commanderChoices} onChoose={addCommander} />
              <AddCardBox securedFetch={securedFetch} onAddCard={addCommander}
                placeholder="Or search all cards…" label="Search for a commander" />
            </div>
          )}
        </section>

        <section className="signature-slot">
          <h3>Companion</h3>
          <p>Optional. It sits outside the deck list, so removing one takes it out of the deck.</p>
          {companion && (
            <ul className="signature-chips" aria-label="Chosen companion">
              <li>
                {companion}
                <button type="button" aria-label={`Remove ${companion} as companion`}
                  onClick={() => setCompanion(null)}>&times;</button>
              </li>
            </ul>
          )}
          <div className="signature-pickers">
            <DeckCardSelect label="Companion from this deck" names={companionChoices} onChoose={chooseCompanion} />
            <AddCardBox securedFetch={securedFetch} onAddCard={chooseCompanion}
              placeholder="Or search all cards…" label="Search for a companion" />
          </div>
        </section>

        <div className="signature-actions">
          {error && <div className="notice error" role="alert"><span>{error}</span></div>}
          <button type="button" className="small-button" onClick={onClose}>Cancel</button>
          <button type="button" className="small-button primary" disabled={saving || commanders.length === 0}
            onClick={save}>Save</button>
        </div>
      </div>
    </div>
  );
}
