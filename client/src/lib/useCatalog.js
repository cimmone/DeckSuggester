import { useCallback, useEffect, useRef, useState } from 'react';
import { API_BASE } from './api';

export const CATALOG_PAGE_SIZE = 100;

function catalogUrl(deckId, { manaValues, cardTypes, includeLands }, offset) {
  const params = new URLSearchParams();
  [...manaValues].forEach((value) => params.append('manaValue', value));
  [...cardTypes].forEach((type) => params.append('type', type));
  params.set('includeLands', String(includeLands));
  params.set('offset', String(offset));
  params.set('limit', String(CATALOG_PAGE_SIZE));
  return `${API_BASE}/decks/${encodeURIComponent(deckId)}/catalog?${params}`;
}

// Catalog cards matching the deck editor's filters, a page at a time. Fetches
// only while `enabled`, and starts over whenever the filters (or `refreshKey`,
// for anything else the server filters on, such as the commander) change.
export function useCatalog(securedFetch, deckId, filters, enabled, refreshKey) {
  const [state, setState] = useState({ cards: [], total: 0, ready: true, loading: false, error: null });
  const request = useRef(0);
  const filterKey = JSON.stringify([[...filters.manaValues].sort(), [...filters.cardTypes].sort(),
    filters.includeLands, refreshKey]);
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
