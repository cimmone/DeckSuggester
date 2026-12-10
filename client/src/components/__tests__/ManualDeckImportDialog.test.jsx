import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ManualDeckImportDialog } from '../ManualDeckImportDialog';

vi.mock('../../lib/router', () => ({ navigate: vi.fn() }));

function json(body, ok = true) {
  return Promise.resolve({ ok, status: ok ? 200 : 400, json: () => Promise.resolve(body) });
}

const SUGGESTIONS = {
  thras: [{ scryfallId: 't', name: 'Thrasios, Triton Hero', typeLine: 'Legendary Creature — Merfolk Wizard' }],
  tymna: [{ scryfallId: 'y', name: 'Tymna the Weaver', typeLine: 'Legendary Creature — Human Cleric' }],
};

function fakeFetch() {
  return vi.fn((url, options) => {
    if (url.includes('/card-search')) return json(SUGGESTIONS[new URL(url, 'http://x').searchParams.get('q')] || []);
    if (options?.method === 'POST') return json({ id: 'new-deck' });
    return json({});
  });
}

async function choose(label, query, name) {
  fireEvent.change(screen.getByRole('combobox', { name: label }), { target: { value: query } });
  fireEvent.click(await screen.findByRole('button', { name: new RegExp(name) }));
  await screen.findByRole('button', { name: `Remove ${name}` });
}

describe('ManualDeckImportDialog', () => {
  it('chooses both signature cards from autocomplete and sends them', async () => {
    const securedFetch = fakeFetch();
    render(<ManualDeckImportDialog securedFetch={securedFetch} folders={[]} onClose={vi.fn()} />);

    fireEvent.change(screen.getByPlaceholderText('My new deck'), { target: { value: 'Partners' } });
    await choose('Signature card', 'thras', 'Thrasios, Triton Hero');
    await choose('Second signature card', 'tymna', 'Tymna the Weaver');
    fireEvent.click(screen.getByRole('button', { name: 'Save and edit' }));

    await waitFor(() => expect(securedFetch).toHaveBeenCalledWith(expect.stringContaining('/decks/manual'),
      expect.anything()));
    const sent = JSON.parse(securedFetch.mock.calls.find(([url]) => url.includes('/decks/manual'))[1].body);
    expect(sent).toMatchObject({
      name: 'Partners', signatureCardName: 'Thrasios, Triton Hero', partnerCardName: 'Tymna the Weaver',
    });
  });

  it('leaves the second signature card out unless one is chosen, and can swap the first', async () => {
    const securedFetch = fakeFetch();
    render(<ManualDeckImportDialog securedFetch={securedFetch} folders={[]} onClose={vi.fn()} />);

    fireEvent.change(screen.getByPlaceholderText('My new deck'), { target: { value: 'Solo' } });
    await choose('Signature card', 'tymna', 'Tymna the Weaver');
    fireEvent.click(screen.getByRole('button', { name: 'Remove Tymna the Weaver' }));
    await choose('Signature card', 'thras', 'Thrasios, Triton Hero');
    fireEvent.click(screen.getByRole('button', { name: 'Save and edit' }));

    await waitFor(() => expect(securedFetch.mock.calls.some(([url]) => url.includes('/decks/manual'))).toBe(true));
    const sent = JSON.parse(securedFetch.mock.calls.find(([url]) => url.includes('/decks/manual'))[1].body);
    expect(sent.signatureCardName).toBe('Thrasios, Triton Hero');
    expect(sent.partnerCardName).toBeNull();
  });

  it('asks for a signature card before saving', async () => {
    const securedFetch = fakeFetch();
    render(<ManualDeckImportDialog securedFetch={securedFetch} folders={[]} onClose={vi.fn()} />);

    fireEvent.change(screen.getByPlaceholderText('My new deck'), { target: { value: 'Nothing yet' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save and edit' }));

    expect(await screen.findByText('Choose a signature card (commander).')).toBeInTheDocument();
    expect(securedFetch.mock.calls.some(([url]) => url.includes('/decks/manual'))).toBe(false);
  });
});
