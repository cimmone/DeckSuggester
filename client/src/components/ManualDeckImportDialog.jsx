import { useEffect, useState } from 'react';
import { API_BASE } from '../lib/api';
import { navigate } from '../lib/router';
import { AddCardBox } from './AddCardBox';

// One signature card slot: a card-name autocomplete until a card is chosen,
// then the card as a chip that can be removed to choose again.
function SignatureCardPicker({ securedFetch, label, value, onChange, placeholder }) {
  if (value) {
    return (
      <ul className="signature-chips" aria-label={label}>
        <li>
          {value}
          <button type="button" aria-label={`Remove ${value}`} onClick={() => onChange('')}>&times;</button>
        </li>
      </ul>
    );
  }
  return (
    <AddCardBox securedFetch={securedFetch} onAddCard={onChange} label={label} placeholder={placeholder}
      buttonLabel="Choose" />
  );
}

/** Popup for creating a deck from a name and signature card, with an optional pasted card list. */
export function ManualDeckImportDialog({ session, securedFetch, folders, onClose }) {
  const [name, setName] = useState('');
  const [signatureName, setSignatureName] = useState('');
  const [partnerName, setPartnerName] = useState('');
  const [cardList, setCardList] = useState('');
  const [folderId, setFolderId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    function onKey(event) { if (event.key === 'Escape') onClose(); }
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onClose]);

  async function save(event) {
    event.preventDefault();
    setError(null);
    if (!name.trim()) { setError('A deck name is required.'); return; }
    if (!signatureName.trim()) { setError('Choose a signature card (commander).'); return; }
    setBusy(true);
    try {
      const response = await securedFetch(`${API_BASE}/decks/manual`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          name: name.trim(),
          signatureCardName: signatureName.trim(),
          partnerCardName: partnerName.trim() || null,
          cardList,
          folderId: folderId || null,
        }),
      });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || 'Could not save the deck');
      onClose();
      navigate(`/ui/decks/${encodeURIComponent(body.id)}`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" onClick={onClose}>
      <div className="modal manual-import" onClick={(event) => event.stopPropagation()}>
        <div className="modal-heading">
          <div>
            <p className="eyebrow">Create a deck</p>
            <h2>Start a new deck</h2>
          </div>
          <button className="close-button" onClick={onClose} aria-label="Close">&times;</button>
        </div>

        <form className="manual-import-form" onSubmit={save}>
          <label>
            Deck name
            <input value={name} required maxLength="120"
              onChange={(event) => setName(event.target.value)}
              placeholder="My new deck" autoFocus />
          </label>
          <div className="manual-import-field">
            <span>Signature card (commander) &mdash; required</span>
            <SignatureCardPicker securedFetch={securedFetch} label="Signature card" value={signatureName}
              onChange={setSignatureName} placeholder="Search for a card, e.g. Atraxa" />
          </div>
          <div className="manual-import-field">
            <span>Second signature card (optional) &mdash; for a commander with Partner or the like</span>
            <SignatureCardPicker securedFetch={securedFetch} label="Second signature card" value={partnerName}
              onChange={setPartnerName} placeholder="Search for a card" />
          </div>
          <label>
            Save to folder
            <select value={folderId} onChange={(event) => setFolderId(event.target.value)}>
              <option value="">Library root</option>
              {folders.map((folder) => (
                <option key={folder.id} value={folder.id}>{folder.name}</option>
              ))}
            </select>
          </label>
          <label>
            Card list (optional) &mdash; one card per line, with an optional leading quantity
            <textarea value={cardList} rows="14"
              onChange={(event) => setCardList(event.target.value)}
              placeholder={`1 Sol Ring\n1 Arcane Signet\n2 Forest\n...`} />
          </label>
          {error && <div className="notice error"><span>{error}</span></div>}
          <div className="manual-import-actions">
            <button type="button" className="small-button" onClick={onClose}>Cancel</button>
            <button type="submit" className="primary-button" disabled={busy}>
              {busy ? 'Saving\u2026' : 'Save and edit'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
