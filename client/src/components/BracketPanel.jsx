import { useEffect, useState } from 'react';
import { API_BASE } from '../lib/api';
import { BRACKETS, BRACKET_SOURCE_URL, bracketLabel } from '../lib/brackets';

function CardGroup({ label, names }) {
  return (
    <div className="bracket-finding">
      <dt>{label} ({names.length})</dt>
      <dd>{names.length ? names.join(', ') : 'None found'}</dd>
    </div>
  );
}

function estimateText(estimate) {
  return estimate >= 4
    ? `${bracketLabel(4)} or higher`
    : `At least ${bracketLabel(estimate)}`;
}

function BracketAnalysisSummary({ analysis }) {
  const unavailable = [
    !analysis.extraTurnCheckAvailable && 'extra turns',
    !analysis.massLandDenialCheckAvailable && 'mass land denial',
  ].filter(Boolean);
  return (
    <div className="bracket-analysis">
      <p className="eyebrow">Estimate from this deck's cards</p>
      <p className="bracket-estimate">{estimateText(analysis.estimatedBracket)}</p>
      {analysis.notes.length > 0 && (
        <ul className="bracket-notes">
          {analysis.notes.map((note) => (
            <li key={note.message} className={note.severity === 'CONFLICT' ? 'conflict' : 'review'}>
              {note.message}
            </li>
          ))}
        </ul>
      )}
      <dl className="bracket-findings">
        <CardGroup label="Game Changers" names={analysis.gameChangers} />
        <CardGroup label="Two-card combos" names={analysis.twoCardCombos.map(
          (combo) => `${combo.cards.join(' + ')} (Bracket ${combo.bracket})`)} />
        {analysis.extraTurnCheckAvailable && (
          <CardGroup label="Extra-turn cards" names={analysis.extraTurnCards} />
        )}
        {analysis.massLandDenialCheckAvailable && (
          <CardGroup label="Tagged mass land denial" names={analysis.massLandDenialCards} />
        )}
      </dl>
      {unavailable.length > 0 && (
        <p className="bracket-unavailable">
          Could not check {unavailable.join(' or ')}, because the Scryfall tags have not been imported.
        </p>
      )}
      <p className="bracket-disclaimer">
        This only reads the cards. Intent decides a deck's bracket, so use it as a starting point for your pregame conversation.
      </p>
    </div>
  );
}

/** Lets the owner choose a deck's Commander Bracket and compares its cards with that choice. */
export function BracketPanel({ deck, securedFetch, onDeckChange }) {
  const [analysis, setAnalysis] = useState(null);
  const [analysisError, setAnalysisError] = useState(null);
  const [saveError, setSaveError] = useState(null);
  const [saving, setSaving] = useState(false);

  // Keyed on the whole deck so that card edits and bracket changes both refresh it.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const response = await securedFetch(
          `${API_BASE}/decks/${encodeURIComponent(deck.id)}/bracket-analysis`);
        if (!response.ok) throw new Error();
        const body = await response.json();
        if (!cancelled) {
          setAnalysis(body);
          setAnalysisError(null);
        }
      } catch {
        if (!cancelled) setAnalysisError('Could not check this deck against the brackets.');
      }
    })();
    return () => { cancelled = true; };
  }, [deck, securedFetch]);

  async function choose(bracket) {
    setSaving(true);
    try {
      const response = await securedFetch(`${API_BASE}/decks/${encodeURIComponent(deck.id)}/bracket`, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ bracket }),
      });
      if (!response.ok) throw new Error();
      onDeckChange(await response.json());
      setSaveError(null);
    } catch {
      setSaveError('Could not save the bracket.');
    } finally {
      setSaving(false);
    }
  }

  const selected = BRACKETS.find((bracket) => bracket.number === deck.bracket);

  return (
    <section className="bracket-section">
      <div className="library-heading">
        <div><p className="eyebrow">Commander Brackets</p><h2>Deck bracket</h2></div>
      </div>
      <div className="bracket-choices" role="group" aria-label="Deck bracket">
        {BRACKETS.map((bracket) => (
          <button key={bracket.number} type="button" disabled={saving}
            className={`bracket-choice${deck.bracket === bracket.number ? ' selected' : ''}`}
            aria-pressed={deck.bracket === bracket.number}
            onClick={() => choose(deck.bracket === bracket.number ? null : bracket.number)}>
            <strong>{bracket.number}</strong>
            <span>{bracket.name}</span>
          </button>
        ))}
      </div>
      {saveError && <p className="bracket-error" role="alert">{saveError}</p>}
      {analysisError && <p className="bracket-error" role="alert">{analysisError}</p>}
      <div className="bracket-body">
        <div className="bracket-guide">
          {selected ? (
            <>
              <p className="bracket-philosophy">{selected.philosophy}</p>
              <dl className="bracket-limits">
                <dt>Game length</dt><dd>{selected.turns}</dd>
                <dt>Game Changers</dt><dd>{selected.gameChangers}</dd>
                <dt>Two-card combos</dt><dd>{selected.combos}</dd>
                <dt>Extra turns</dt><dd>{selected.extraTurns}</dd>
                <dt>Mass land denial</dt><dd>{selected.landDenial}</dd>
              </dl>
            </>
          ) : (
            <p className="bracket-philosophy">Choose the bracket that matches how you intend this deck to play.</p>
          )}
          <a href={BRACKET_SOURCE_URL} target="_blank" rel="noreferrer">Wizards' Commander Brackets (beta)</a>
        </div>
        {analysis && <BracketAnalysisSummary analysis={analysis} />}
      </div>
    </section>
  );
}
