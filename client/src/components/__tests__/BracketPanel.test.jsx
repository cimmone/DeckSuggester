import { describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { BracketPanel } from '../BracketPanel';

const emptyAnalysis = {
  estimatedBracket: 1, gameChangers: [], extraTurnCards: [], massLandDenialCards: [],
  twoCardCombos: [], extraTurnCheckAvailable: true, massLandDenialCheckAvailable: true, notes: [],
};

function json(body, ok = true) {
  return Promise.resolve({ ok, json: () => Promise.resolve(body) });
}

function fetchWith(analysis, onPut = (body) => ({ id: 'd1', bracket: body.bracket })) {
  return vi.fn((url, options) => {
    if (options?.method === 'PUT') return json(onPut(JSON.parse(options.body)));
    return json(analysis);
  });
}

describe('BracketPanel', () => {
  it('asks the owner to choose when no bracket is set', async () => {
    render(<BracketPanel deck={{ id: 'd1', bracket: null }} securedFetch={fetchWith(emptyAnalysis)}
      onDeckChange={() => {}} />);

    expect(screen.getByText(/Choose the bracket/)).toBeInTheDocument();
    expect(await screen.findByText('At least Bracket 1: Exhibition')).toBeInTheDocument();
  });

  it('shows the philosophy and limits of the chosen bracket', async () => {
    render(<BracketPanel deck={{ id: 'd1', bracket: 3 }} securedFetch={fetchWith(emptyAnalysis)}
      onDeckChange={() => {}} />);

    expect(screen.getByRole('button', { name: /Upgraded/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByText(/strong synergy/)).toBeInTheDocument();
    expect(screen.getByText('Up to 3')).toBeInTheDocument();
    expect(screen.getByText('At least 6 turns')).toBeInTheDocument();
    await screen.findByText('At least Bracket 1: Exhibition');
  });

  it('saves a chosen bracket and passes the updated deck up', async () => {
    const securedFetch = fetchWith(emptyAnalysis);
    const onDeckChange = vi.fn();
    render(<BracketPanel deck={{ id: 'd1', bracket: null }} securedFetch={securedFetch}
      onDeckChange={onDeckChange} />);

    fireEvent.click(screen.getByRole('button', { name: /Core/ }));

    await waitFor(() => expect(onDeckChange).toHaveBeenCalledWith({ id: 'd1', bracket: 2 }));
    expect(securedFetch).toHaveBeenCalledWith('/api/v1/decks/d1/bracket', expect.objectContaining({
      method: 'PUT', body: JSON.stringify({ bracket: 2 }),
    }));
  });

  it('clears the bracket when the chosen one is clicked again', async () => {
    const onDeckChange = vi.fn();
    render(<BracketPanel deck={{ id: 'd1', bracket: 2 }} securedFetch={fetchWith(emptyAnalysis)}
      onDeckChange={onDeckChange} />);

    fireEvent.click(screen.getByRole('button', { name: /Core/ }));

    await waitFor(() => expect(onDeckChange).toHaveBeenCalledWith({ id: 'd1', bracket: null }));
  });

  it('shows findings and notes from the analysis', async () => {
    const analysis = {
      ...emptyAnalysis,
      estimatedBracket: 3,
      gameChangers: ['Sol Ring Test'],
      twoCardCombos: [{ cards: ['Card A', 'Card B'], bracket: 3 }],
      notes: [{ severity: 'REVIEW', message: 'Review for Brackets 1–3: Armageddon is tagged as mass land denial.' }],
    };
    render(<BracketPanel deck={{ id: 'd1', bracket: 3 }} securedFetch={fetchWith(analysis)}
      onDeckChange={() => {}} />);

    expect(await screen.findByText('At least Bracket 3: Upgraded')).toBeInTheDocument();
    expect(screen.getByText('Sol Ring Test')).toBeInTheDocument();
    expect(screen.getByText('Card A + Card B (Bracket 3)')).toBeInTheDocument();
    expect(screen.getByText(/Armageddon is tagged/)).toHaveClass('review');
  });

  it('never estimates Bracket 5, because cards cannot separate 4 from 5', async () => {
    render(<BracketPanel deck={{ id: 'd1', bracket: 5 }}
      securedFetch={fetchWith({ ...emptyAnalysis, estimatedBracket: 4 })} onDeckChange={() => {}} />);

    expect(await screen.findByText('Bracket 4: Optimized or higher')).toBeInTheDocument();
  });

  it('says when the tag checks could not run instead of implying the deck is clean', async () => {
    const analysis = { ...emptyAnalysis, extraTurnCheckAvailable: false, massLandDenialCheckAvailable: false };
    render(<BracketPanel deck={{ id: 'd1', bracket: 2 }} securedFetch={fetchWith(analysis)}
      onDeckChange={() => {}} />);

    expect(await screen.findByText(/Could not check extra turns or mass land denial/)).toBeInTheDocument();
    expect(screen.queryByText(/Tagged mass land denial/)).not.toBeInTheDocument();
  });

  it('shows an error when the analysis fails', async () => {
    render(<BracketPanel deck={{ id: 'd1', bracket: 2 }} securedFetch={() => json({}, false)}
      onDeckChange={() => {}} />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not check this deck');
  });

  it('shows an error when saving fails', async () => {
    const securedFetch = vi.fn((url, options) => (options?.method === 'PUT'
      ? json({}, false) : json(emptyAnalysis)));
    const onDeckChange = vi.fn();
    render(<BracketPanel deck={{ id: 'd1', bracket: null }} securedFetch={securedFetch}
      onDeckChange={onDeckChange} />);

    fireEvent.click(screen.getByRole('button', { name: /Core/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not save the bracket.');
    expect(onDeckChange).not.toHaveBeenCalled();
  });
});
