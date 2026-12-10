import { describe, expect, it, vi } from 'vitest';
import { act, renderHook, waitFor } from '@testing-library/react';
import { useCatalog, useCatalogStats, useDeckSearch } from '../useCatalog';

function json(body) {
  return Promise.resolve({ ok: true, json: () => Promise.resolve(body) });
}

const filters = { manaValues: new Set(['2']), cardTypes: new Set(['Creature', 'Instant']), includeLands: false };

describe('useCatalog', () => {
  it('does nothing until enabled', () => {
    const fetch = vi.fn();
    renderHook(() => useCatalog(fetch, 'd1', filters, false, ''));
    expect(fetch).not.toHaveBeenCalled();
  });

  it('asks for the filtered catalog, then appends the next page', async () => {
    const fetch = vi.fn()
      .mockReturnValueOnce(json({ cards: [{ name: 'A' }], total: 2, ready: true }))
      .mockReturnValueOnce(json({ cards: [{ name: 'B' }], total: 2, ready: true }));
    const { result } = renderHook(() => useCatalog(fetch, 'd1', filters, true, ''));

    await waitFor(() => expect(result.current.cards).toEqual([{ name: 'A' }]));
    const url = new URL(fetch.mock.calls[0][0], 'http://x');
    expect(url.pathname).toMatch(/\/decks\/d1\/catalog$/);
    expect(url.searchParams.getAll('manaValue')).toEqual(['2']);
    expect(url.searchParams.getAll('type')).toEqual(['Creature', 'Instant']);
    expect(url.searchParams.get('includeLands')).toBe('false');
    expect(url.searchParams.get('offset')).toBe('0');

    await act(() => result.current.loadMore());
    expect(new URL(fetch.mock.calls[1][0], 'http://x').searchParams.get('offset')).toBe('1');
    expect(result.current.cards).toEqual([{ name: 'A' }, { name: 'B' }]);
  });

  it('reports a server error', async () => {
    const fetch = vi.fn(() => Promise.resolve({ ok: false, json: () => Promise.resolve({ message: 'Nope' }) }));
    const { result } = renderHook(() => useCatalog(fetch, 'd1', filters, true, ''));
    await waitFor(() => expect(result.current.error).toBe('Nope'));
  });

  it('names the status when the server gives no reason', async () => {
    const fetch = vi.fn(() => Promise.resolve({ ok: false, status: 404, json: () => Promise.reject(new Error()) }));
    const { result } = renderHook(() => useCatalog(fetch, 'd1', filters, true, ''));
    await waitFor(() => expect(result.current.error).toBe('Could not search the card catalog (error 404).'));
  });
});

describe('useCatalogStats', () => {
  it('asks for the counts under the filters', async () => {
    const stats = { manaValues: { 2: 10 }, types: { Creature: 4 }, ready: true };
    const fetch = vi.fn(() => json(stats));
    const { result } = renderHook(() => useCatalogStats(fetch, 'd1', filters, true, ''));

    await waitFor(() => expect(result.current.stats).toEqual(stats));
    const url = new URL(fetch.mock.calls[0][0], 'http://x');
    expect(url.pathname).toMatch(/\/decks\/d1\/catalog\/stats$/);
    expect(url.searchParams.getAll('type')).toEqual(['Creature', 'Instant']);
  });

  it('does nothing until enabled', () => {
    const fetch = vi.fn();
    renderHook(() => useCatalogStats(fetch, 'd1', filters, false, ''));
    expect(fetch).not.toHaveBeenCalled();
  });
});

describe('catalog requests', () => {
  it('send the search, when there is one', async () => {
    const fetch = vi.fn(() => json({ cards: [], total: 0, ready: true }));
    renderHook(() => useCatalog(fetch, 'd1', { ...filters, query: ' o:"draw a card" ' }, true, ''));

    await waitFor(() => expect(fetch).toHaveBeenCalled());
    expect(new URL(fetch.mock.calls[0][0], 'http://x').searchParams.get('q')).toBe('o:"draw a card"');
  });
});

describe('useDeckSearch', () => {
  it('has no names while there is no search', () => {
    const fetch = vi.fn();
    const { result } = renderHook(() => useDeckSearch(fetch, 'd1', '  ', true, ''));
    expect(result.current.names).toBeNull();
    expect(fetch).not.toHaveBeenCalled();
  });

  it('asks which deck cards match, and keeps them when a later search fails', async () => {
    const fetch = vi.fn()
      .mockReturnValueOnce(json({ names: ['Lightning Bolt'], ready: true }))
      .mockReturnValueOnce(Promise.resolve({ ok: false, status: 400,
        json: () => Promise.resolve({ message: "Search: a '(' is missing its ')'" }) }));
    const { result, rerender } = renderHook(({ query }) => useDeckSearch(fetch, 'd1', query, true, ''),
      { initialProps: { query: 'o:damage' } });

    await waitFor(() => expect(result.current.names).toEqual(new Set(['Lightning Bolt'])));
    const url = new URL(fetch.mock.calls[0][0], 'http://x');
    expect(url.pathname).toMatch(/\/decks\/d1\/search$/);
    expect(url.searchParams.get('q')).toBe('o:damage');

    rerender({ query: 'o:(' });
    await waitFor(() => expect(result.current.error).toBe("Search: a '(' is missing its ')'"));
    expect(result.current.names).toEqual(new Set(['Lightning Bolt']));
  });
});
