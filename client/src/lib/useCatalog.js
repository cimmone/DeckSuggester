import { useCallback, useEffect, useRef, useState } from 'react';
import { API_BASE } from './api';

export const CATALOG_PAGE_SIZE = 100;

// `query` (the search box), `subtypes` and `subtypeOf` (the card type the
// subtype chart shows) are optional.
function filterParams({ query, manaValues, cardTypes, subtypes, includeLands, subtypeOf }) {
  const params = new URLSearchParams();
  if (query?.trim()) params.set('q', query.trim());
  [...manaValues].forEach((value) => params.append('manaValue', value));
  [...cardTypes].forEach((type) => params.append('type', type));
  [...(subtypes || [])].forEach((subtype) => params.append('subtype', subtype));
  params.set('includeLands', String(includeLands));
  if (subtypeOf) params.set('subtypeOf', subtypeOf);
  return params;
}

function catalogUrl(deckId, filters, offset) {
  const params = filterParams(filters);
  params.set('offset', String(offset));
  params.set('limit', String(CATALOG_PAGE_SIZE));
  return `${API_BASE}/decks/${encodeURIComponent(deckId)}/catalog?${params}`;
}

function filterKeyOf(filters, refreshKey) {
  return JSON.stringify([filters.query?.trim() || '', [...filters.manaValues].sort(), [...filters.cardTypes].sort(),
    [...(filters.subtypes || [])].sort(), filters.includeLands, filters.subtypeOf, refreshKey]);
}

// Catalog cards matching the deck editor's filters, a page at a time. Fetches
// only while `enabled`, and starts over whenever the filters (or `refreshKey`,
// for anything else the server filters on, such as the commander) change.
export function useCatalog(securedFetch, deckId, filters, enabled, refreshKey) {
  const [state, setState] = useState({ cards: [], total: 0, ready: true, loading: false, error: null });
  const request = useRef(0);
  const filterKey = filterKeyOf(filters, refreshKey);
  const filtersRef = useRef(filters);
  filtersRef.current = filters;

  const load = useCallback(async (offset, append) => {
    const id = ++request.current;
    setState((current) => ({ ...current, loading: true, error: null }));
    try {
      const response = await securedFetch(catalogUrl(deckId, filtersRef.current, offset));
      const body = await response.json().catch(() => ({}));
      if (!response.ok) {
        throw new Error(body.message || `Could not search the card catalog (error ${response.status}).`);
      }
      if (id !== request.current) return;
      setState((current) => ({
        cards: append ? [...current.cards, ...body.cards] : body.cards,
        total: body.total, ready: body.ready, loading: false, error: null,
      }));
    } catch (error) {
      if (id === request.current) setState((current) => ({ ...current, loading: false, error: error.message }));
    }
  }, [deckId, securedFetch]);

  useEffect(() => {
    if (!enabled) return undefined;
    setState({ cards: [], total: 0, ready: true, loading: true, error: null });
    const handle = setTimeout(() => load(0, false), 150);
    return () => { clearTimeout(handle); request.current += 1; };
  }, [enabled, filterKey, load]);

  const loadMore = useCallback(() => load(state.cards.length, true), [load, state.cards.length]);
  return { ...state, loadMore };
}

// How many catalog cards each mana value, card type and subtype (of
// `filters.subtypeOf`) has under the filters, for the charts in build mode:
// { manaValues: { '2': n }, types: { Land: n }, subtypes: { Elf: n } }.
// Each chart's counts leave out its own filter (the server's doing), so the
// other bars and slices stay selectable. The last counts stay up while new
// ones load, so the charts don't flash empty on every click.
export function useCatalogStats(securedFetch, deckId, filters, enabled, refreshKey) {
  const [state, setState] = useState({ stats: null, ready: true, loading: false, error: null });
  const filterKey = filterKeyOf(filters, refreshKey);
  const filtersRef = useRef(filters);
  filtersRef.current = filters;

  useEffect(() => {
    if (!enabled) return undefined;
    let cancelled = false;
    setState((current) => ({ ...current, loading: true, error: null }));
    const handle = setTimeout(async () => {
      try {
        const url = `${API_BASE}/decks/${encodeURIComponent(deckId)}/catalog/stats?${filterParams(filtersRef.current)}`;
        const response = await securedFetch(url);
        const body = await response.json().catch(() => ({}));
        if (!response.ok) {
          throw new Error(body.message || `Could not count the card catalog (error ${response.status}).`);
        }
        if (!cancelled) setState({ stats: body, ready: body.ready, loading: false, error: null });
      } catch (error) {
        if (!cancelled) setState((current) => ({ ...current, loading: false, error: error.message }));
      }
    }, 150);
    return () => { cancelled = true; clearTimeout(handle); };
  }, [enabled, filterKey, deckId, securedFetch]);

  return state;
}

// The names of the deck's cards matching a search, for filtering the deck list
// in edit mode; null while there is no search. The server runs the search, as
// it has each card's rules text. The last names stay while a new search runs
// or fails, so a query that is still being typed doesn't empty the list.
export function useDeckSearch(securedFetch, deckId, query, enabled, refreshKey) {
  const [state, setState] = useState({ names: null, ready: true, loading: false, error: null });
  const trimmed = (query || '').trim();

  useEffect(() => {
    if (!enabled || !trimmed) {
      setState({ names: null, ready: true, loading: false, error: null });
      return undefined;
    }
    let cancelled = false;
    setState((current) => ({ ...current, loading: true, error: null }));
    (async () => {
      try {
        const url = `${API_BASE}/decks/${encodeURIComponent(deckId)}/search?q=${encodeURIComponent(trimmed)}`;
        const response = await securedFetch(url);
        const body = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(body.message || `Could not search the deck (error ${response.status}).`);
        if (!cancelled) setState({ names: new Set(body.names), ready: body.ready, loading: false, error: null });
      } catch (error) {
        if (!cancelled) setState((current) => ({ ...current, loading: false, error: error.message }));
      }
    })();
    return () => { cancelled = true; };
  }, [enabled, trimmed, deckId, securedFetch, refreshKey]);

  return state;
}
