import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CardSearchBox } from '../components/CardSearchBox';
import { AppFooter } from '../components/AppFooter';
import { BracketPanel } from '../components/BracketPanel';
import { CardTable } from '../components/CardTable';
import { CardTypeChart } from '../components/CardTypeChart';
import { SubtypeChart } from '../components/SubtypeChart';
import { DeckFilterBar } from '../components/DeckFilterBar';
import { DeckHistoryPanel } from '../components/DeckHistoryPanel';
import { ListModeToggle } from '../components/ListModeToggle';
import { ManaCurveChart } from '../components/ManaCurveChart';
import { PrintingPicker } from '../components/PrintingPicker';
import { RecommendationsDialog } from '../components/RecommendationsDialog';
import { SignatureCards } from '../components/SignatureCards';
import { SignatureCardsDialog } from '../components/SignatureCardsDialog';
import { Toasts } from '../components/Toasts';
import { API_BASE, createSecuredFetch } from '../lib/api';
import { breakdownFromCounts, cardTypeBreakdown, filterByCardTypes } from '../lib/cardTypeBreakdown';
import { curveFromCounts, filterByManaValues, manaCurve } from '../lib/manaCurve';
import { navigate } from '../lib/router';
import { filterBySubtypes, subtypeBreakdown, subtypeSlicesFromCounts } from '../lib/subtypeBreakdown';
import { CATALOG_PAGE_SIZE, useCatalog, useCatalogStats, useDeckSearch } from '../lib/useCatalog';
import { useDebouncedValue } from '../lib/useDebouncedValue';

// What the build-mode list is showing: progress, errors, how much of the
// catalog has loaded, and a button for the next page.
function CatalogStatus({ catalog, shown, filtered, hasCommander }) {
  // Errors, such as a search that doesn't parse, show under the search box.
  if (catalog.error) return null;
  if (!catalog.ready) {
    return <p className="deck-filter-empty">The card catalog is still loading. Try again in a moment.</p>;
  }
  if (catalog.loading && !shown) return <p className="deck-filter-empty">Searching the card catalog…</p>;
  if (!catalog.total) {
    return <p className="deck-filter-empty">No cards {filtered ? 'match the current filters' : 'found'}.</p>;
  }
  return (
    <div className="catalog-status">
      <span>
        Showing {shown.toLocaleString()} of {catalog.total.toLocaleString()} cards
        {hasCommander ? ' legal in Commander and in your commander’s colors' : ''}.
        {shown < catalog.total ? ' Sorting applies to the cards shown.' : ''}
      </span>
      {shown < catalog.total && (
        <button type="button" className="small-button" disabled={catalog.loading} onClick={catalog.loadMore}>
          {catalog.loading ? 'Loading…' : `Show ${Math.min(CATALOG_PAGE_SIZE, catalog.total - shown)} more`}
        </button>
      )}
    </div>
  );
}

export function DeckEditor({ session, deckId, onSignOut, onUnauthenticated }) {
  const [deck, setDeck] = useState(null);
  const [notice, setNotice] = useState(null);
  const [busy, setBusy] = useState(true);
  const [showRecommendations, setShowRecommendations] = useState(false);
  const [showHistory, setShowHistory] = useState(false);
  const [historyKey, setHistoryKey] = useState(0);
  const [printingCard, setPrintingCard] = useState(null);
  const [editingSignatureCards, setEditingSignatureCards] = useState(false);
  const [toasts, setToasts] = useState([]);
  const [curveIncludesLands, setCurveIncludesLands] = useState(false);
  const [selectedManaValues, setSelectedManaValues] = useState(() => new Set());
  const [selectedCardTypes, setSelectedCardTypes] = useState(() => new Set());
  const [selectedSubtypes, setSelectedSubtypes] = useState(() => new Set());
  const [subtypeCardType, setSubtypeCardType] = useState('Creature');
  const [listMode, setListMode] = useState('edit');
  const [searchText, setSearchText] = useState('');
  const searchQuery = useDebouncedValue(searchText.trim(), 300);
  const toastId = useRef(0);

  const dismissToast = useCallback((id) => {
    setToasts((current) => current.filter((toast) => toast.id !== id));
  }, []);

  const pushToast = useCallback((text, type = 'error') => {
    const id = ++toastId.current;
    setToasts((current) => [...current, { id, text, type }]);
    setTimeout(() => dismissToast(id), 6000);
  }, [dismissToast]);

  const securedFetch = useMemo(() => createSecuredFetch(session, onUnauthenticated),
    [onUnauthenticated, session]);

  const loadDeck = useCallback(async () => {
    const response = await securedFetch(`${API_BASE}/decks/${encodeURIComponent(deckId)}`);
    if (response.status === 404) throw new Error('That deck could not be found.');
    if (!response.ok) throw new Error('Could not load the deck.');
    setDeck(await response.json());
  }, [deckId, securedFetch]);

  useEffect(() => {
    loadDeck().catch((error) => setNotice({ type: 'error', text: error.message }))
      .finally(() => setBusy(false));
  }, [loadDeck]);

  // Runs a card mutation against an arbitrary deck. Returns the updated deck on
  // success, or throws with the server's message on failure. When the mutation
  // targets the deck currently open, its state is refreshed in place.
  const mutateDeck = useCallback(async (targetDeckId, method, name) => {
    const response = await securedFetch(`${API_BASE}/decks/${encodeURIComponent(targetDeckId)}/cards`, {
      method, headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    });
    const body = await response.json();
    if (!response.ok) throw new Error(body.message || 'The change could not be saved.');
    if (targetDeckId === deckId) setDeck(body);
    return body;
  }, [deckId, securedFetch]);

  async function mutate(method, name, successText) {
    try {
      await mutateDeck(deckId, method, name);
      setNotice({ type: 'success', text: successText });
      setHistoryKey((key) => key + 1);
    } catch (error) {
      setNotice({ type: 'error', text: error.message });
    }
  }

  const addCard = (name) => mutate('POST', name, `Added ${name}.`);
  const removeCard = (card) => mutate('DELETE', card.scryfallId || card.name,
    `Removed one ${card.name}.`);

  // Reverses a recorded edit. Undoing an add removes one copy; undoing a remove
  // adds one back. If the card can no longer be removed (it is no longer in the
  // deck), the failure is surfaced as a corner toast.
  const undoEntry = useCallback(async (entry) => {
    try {
      if (entry.action === 'ADD_CARD') {
        await mutateDeck(entry.deckId, 'DELETE', entry.scryfallId || entry.cardName);
        pushToast(`Undid adding ${entry.cardName}.`, 'success');
      } else if (entry.action === 'REMOVE_CARD') {
        await mutateDeck(entry.deckId, 'POST', entry.cardName);
        pushToast(`Restored ${entry.cardName}.`, 'success');
      }
      setHistoryKey((key) => key + 1);
    } catch (error) {
      pushToast(`Couldn't undo "${entry.cardName}": ${error.message}`, 'error');
    }
  }, [mutateDeck, pushToast]);

  async function choosePrinting(printing) {
    const card = printingCard;
    setPrintingCard(null);
    if (printing.scryfallId === card.scryfallId) return;
    try {
      const response = await securedFetch(`${API_BASE}/decks/${encodeURIComponent(deckId)}/cards/printing`, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ currentScryfallId: card.scryfallId, printingScryfallId: printing.scryfallId }),
      });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || 'The printing could not be changed.');
      setDeck(body);
      setHistoryKey((key) => key + 1);
      pushToast(`Changed ${card.name} to ${printing.setName}.`, 'success');
    } catch (error) {
      pushToast(error.message);
    }
  }

  const toggleIn = (setSelected) => (value) => setSelected((current) => {
    const next = new Set(current);
    if (next.has(value)) next.delete(value); else next.add(value);
    return next;
  });
  const toggleManaValue = useCallback(toggleIn(setSelectedManaValues), []);
  const toggleCardType = useCallback(toggleIn(setSelectedCardTypes), []);
  const toggleSubtype = useCallback(toggleIn(setSelectedSubtypes), []);

  const deckCurve = useMemo(() => manaCurve(deck?.cards, curveIncludesLands),
    [deck?.cards, curveIncludesLands]);
  const deckTypeBreakdown = useMemo(() => cardTypeBreakdown(deck?.cards), [deck?.cards]);
  const deckSubtypeSlices = useMemo(() => subtypeBreakdown(deck?.cards, subtypeCardType),
    [deck?.cards, subtypeCardType]);
  // In edit mode the server says which of the deck's cards a search matches,
  // as it has their rules text. It searches again when the deck's cards change.
  const deckNamesKey = (deck?.cards || []).map((card) => card.name).join('\n');
  const deckSearch = useDeckSearch(securedFetch, deckId, searchQuery, listMode === 'edit' && Boolean(deck),
    deckNamesKey);
  const listedCards = useMemo(() => {
    const searched = searchQuery && deckSearch.names
      ? (deck?.cards || []).filter((card) => deckSearch.names.has(card.name)) : deck?.cards;
    return filterBySubtypes(filterByCardTypes(
      filterByManaValues(searched, selectedManaValues, curveIncludesLands), selectedCardTypes),
    selectedSubtypes);
  }, [deck?.cards, searchQuery, deckSearch.names, selectedManaValues, curveIncludesLands,
    selectedCardTypes, selectedSubtypes]);

  // In build mode the list is the whole catalog, narrowed by the same filters.
  // The server also limits it to the commander's identity, so it starts over
  // when the commanders change.
  const commanderKey = JSON.stringify([
    (deck?.signatureCards || []).filter((card) => card.includedInDeck !== false).map((card) => card.name),
    deck?.colorIdentity || [],
  ]);
  const building = listMode === 'build';
  const listFilters = {
    query: searchQuery, manaValues: selectedManaValues, cardTypes: selectedCardTypes, subtypes: selectedSubtypes,
    includeLands: curveIncludesLands,
  };
  const catalog = useCatalog(securedFetch, deckId, listFilters, building && Boolean(deck), commanderKey);

  // The charts count the deck in edit mode, and the catalog in build mode.
  const catalogStats = useCatalogStats(securedFetch, deckId, { ...listFilters, subtypeOf: subtypeCardType },
    building && Boolean(deck), commanderKey);
  const catalogCurve = useMemo(() => curveFromCounts(catalogStats.stats?.manaValues),
    [catalogStats.stats]);
  const catalogTypeBreakdown = useMemo(() => breakdownFromCounts(catalogStats.stats?.types),
    [catalogStats.stats]);
  const catalogSubtypeSlices = useMemo(() => subtypeSlicesFromCounts(catalogStats.stats?.subtypes),
    [catalogStats.stats]);
  const curve = building ? catalogCurve : deckCurve;
  const typeBreakdown = building ? catalogTypeBreakdown : deckTypeBreakdown;
  const subtypeSlices = building ? catalogSubtypeSlices : deckSubtypeSlices;
  const searchError = building ? catalog.error || catalogStats.error : deckSearch.error;
  let chartEmptyText = 'No cards to chart';
  if (building) {
    if (catalogStats.error) chartEmptyText = 'Couldn’t count the card catalog';
    else if (!catalogStats.ready) chartEmptyText = 'The card catalog is still loading';
    else if (!catalogStats.stats) chartEmptyText = 'Counting the card catalog…';
    else chartEmptyText = 'No catalog cards match the other filters';
  }
  const copiesInDeck = useMemo(() => {
    const copies = new Map();
    (deck?.cards || []).filter((card) => card.includedInDeck !== false).forEach((card) => {
      copies.set(card.name, (copies.get(card.name) || 0) + card.quantity);
    });
    return copies;
  }, [deck?.cards]);
  const catalogCards = useMemo(() => catalog.cards.map((card) => ({
    ...card, quantity: copiesInDeck.get(card.name) || 0, matchedScryfallCard: true,
  })), [catalog.cards, copiesInDeck]);

  // Every filter currently narrowing the deck list. New filters add an entry
  // here and a line to resetFilters.
  const activeFilters = [];
  if (searchQuery) {
    activeFilters.push({ key: 'search', label: `Search ${searchQuery}`, onClear: () => setSearchText('') });
  }
  if (selectedManaValues.size) {
    const values = [...selectedManaValues].sort((a, b) => Number(a) - Number(b)).join(', ');
    activeFilters.push({
      key: 'manaValue',
      label: `Mana value ${values}${curveIncludesLands ? '' : ' (no lands)'}`,
      onClear: () => setSelectedManaValues(new Set()),
    });
  }
  if (selectedCardTypes.size) {
    activeFilters.push({
      key: 'cardType',
      label: `Type ${[...selectedCardTypes].join(' or ')}`,
      onClear: () => setSelectedCardTypes(new Set()),
    });
  }
  if (selectedSubtypes.size) {
    activeFilters.push({
      key: 'subtype',
      label: `Subtype ${[...selectedSubtypes].join(' or ')}`,
      onClear: () => setSelectedSubtypes(new Set()),
    });
  }
  const resetFilters = () => {
    setSearchText('');
    setSelectedManaValues(new Set());
    setSelectedCardTypes(new Set());
    setSelectedSubtypes(new Set());
  };

  const signatureCards = deck?.signatureCards || [];
  const cardCount = (deck?.cards || [])
    .filter((card) => card.includedInDeck !== false)
    .reduce((total, card) => total + card.quantity, 0)
    + signatureCards.filter((c) => c.includedInDeck !== false)
      .reduce((total, c) => total + c.quantity, 0);
  return (
    <div className="app-shell">
      <header className="topbar">
        <a className="brand" href="/ui/" onClick={(event) => { event.preventDefault(); navigate('/ui/'); }}>
          <span className="brand-mark">DS</span>
          <span>DeckSuggester <small>Deck editor</small></span>
        </a>
        <div className="account-status">
          <button onClick={() => navigate('/ui/')}>← Back to library</button>
          <span>{session.username} · {session.libraryId}</span>
          <button onClick={onSignOut}>Sign out</button>
        </div>
      </header>

      <main>
        {notice && <div className={`notice ${notice.type}`}>
          <span>{notice.text}</span><button onClick={() => setNotice(null)}>×</button>
        </div>}

        {busy && !deck ? <div className="empty-state">Loading deck…</div> : deck && (
          <>
            <section className="editor-heading">
              <div>
                <p className="eyebrow">{deck.folderName}</p>
                <h1>{deck.name}</h1>
                <span>{cardCount} cards · {(deck.colorIdentity || []).join(', ') || 'Colorless'}</span>
              </div>
              <div className="editor-actions">
                <button onClick={() => setShowHistory(true)}>Edit history</button>
                <button className="primary-button" onClick={() => setShowRecommendations(true)}>
                  Suggest combos
                </button>
              </div>
            </section>

            <div className="deck-overview">
              <section className="signature-section">
                <div className="signature-heading">
                  <div><p className="eyebrow">Commander</p><h2>Signature cards</h2></div>
                  <button type="button" className="small-button" onClick={() => setEditingSignatureCards(true)}>
                    Change
                  </button>
                </div>
                {signatureCards.length > 0 ? (
                  <SignatureCards cards={signatureCards} companion={deck.companion} onChoosePrinting={setPrintingCard} />
                ) : (
                  <p className="signature-empty">No commander chosen yet.</p>
                )}
              </section>
              <BracketPanel deck={deck} securedFetch={securedFetch} onDeckChange={setDeck} />
            </div>

            <section className="editor-add">
              <div className="editor-add-heading">
                <p className="eyebrow">Search cards</p>
                <ListModeToggle mode={listMode} onChange={setListMode} />
              </div>
              <CardSearchBox value={searchText} onChange={setSearchText} error={searchError} />
            </section>

            <section className="library-section">
              <div className="library-heading">
                <div>
                  <p className="eyebrow">{listMode === 'build' ? 'Card catalog' : 'Deck list'}</p>
                  <h2>{listMode === 'build' ? 'Find cards' : 'Cards'}</h2>
                </div>
                <DeckFilterBar filters={activeFilters} onReset={resetFilters} />
              </div>
              <div className="card-list editor-card-list">
                {listMode === 'build' ? (
                  <>
                    <CardTable cards={catalogCards} addOnly thumbnails onAddCard={addCard} />
                    <CatalogStatus catalog={catalog} shown={catalogCards.length}
                      filtered={activeFilters.length > 0}
                      hasCommander={signatureCards.some((card) => card.includedInDeck !== false)} />
                  </>
                ) : (
                  <>
                    <CardTable cards={listedCards} editable
                      onAddCard={addCard} onRemove={removeCard} onChoosePrinting={setPrintingCard} />
                    {activeFilters.length > 0 && !listedCards.length && (
                      <p className="deck-filter-empty">No cards match the current filters.</p>
                    )}
                  </>
                )}
              </div>
            </section>

            <div className="deck-stats">
              <section className="chart-panel mana-curve-panel">
                <div className="chart-panel-heading">
                  <div>
                    <p className="eyebrow">{building ? 'Catalog stats' : 'Deck stats'}</p><h2>Mana curve</h2>
                    <span>
                      {building
                        ? 'Catalog cards matching the type filter. Click a bar to filter by mana value.'
                        : 'Click a bar to filter the deck list to that mana value.'}
                    </span>
                  </div>
                  <label className="mana-curve-toggle">
                    <input type="checkbox" checked={curveIncludesLands}
                      onChange={(event) => setCurveIncludesLands(event.target.checked)} />
                    Include lands
                  </label>
                </div>
                <ManaCurveChart curve={curve} selected={selectedManaValues} onToggle={toggleManaValue}
                  emptyText={chartEmptyText} />
              </section>
              <section className="chart-panel card-type-panel">
                <div className="chart-panel-heading">
                  <div>
                    <p className="eyebrow">{building ? 'Catalog stats' : 'Deck stats'}</p><h2>Card types</h2>
                    <span>
                      {building
                        ? 'Catalog cards matching the mana value filter. Click a slice to filter by type.'
                        : 'Click a slice to filter the deck list to that type.'}
                    </span>
                  </div>
                </div>
                <CardTypeChart breakdown={typeBreakdown} selected={selectedCardTypes} onToggle={toggleCardType}
                  emptyText={chartEmptyText} />
              </section>
              <section className="chart-panel subtype-panel">
                <div className="chart-panel-heading">
                  <div>
                    <p className="eyebrow">{building ? 'Catalog stats' : 'Deck stats'}</p><h2>Subtypes</h2>
                    <span>
                      {building
                        ? 'The 100 most common subtypes among catalog cards matching the other filters. Click one to filter by it.'
                        : 'The most common subtypes in the deck. Click one to filter the deck list by it.'}
                    </span>
                  </div>
                </div>
                <SubtypeChart cardType={subtypeCardType} onCardTypeChange={setSubtypeCardType}
                  slices={subtypeSlices} selected={selectedSubtypes} onToggle={toggleSubtype}
                  emptyText={building && chartEmptyText !== 'No catalog cards match the other filters'
                    ? chartEmptyText : `No ${subtypeCardType.toLowerCase()} subtypes to chart`} />
              </section>
            </div>
          </>
        )}
      </main>

      {showRecommendations && deck && (
        <RecommendationsDialog deck={deck} securedFetch={securedFetch}
          onAddCard={addCard} onClose={() => setShowRecommendations(false)} />
      )}
      {editingSignatureCards && deck && (
        <SignatureCardsDialog deck={deck} securedFetch={securedFetch}
          onSaved={(updated) => {
            setDeck(updated);
            setHistoryKey((key) => key + 1);
            setEditingSignatureCards(false);
            pushToast('Updated the signature cards.', 'success');
          }}
          onClose={() => setEditingSignatureCards(false)} />
      )}
      {printingCard && (
        <PrintingPicker card={printingCard} securedFetch={securedFetch}
          onChoose={choosePrinting} onClose={() => setPrintingCard(null)} />
      )}
      {showHistory && (
        <DeckHistoryPanel securedFetch={securedFetch} refreshKey={historyKey}
          onUndo={undoEntry} onClose={() => setShowHistory(false)} />
      )}
      <Toasts toasts={toasts} onDismiss={dismissToast} />
      <AppFooter />
    </div>
  );
}
