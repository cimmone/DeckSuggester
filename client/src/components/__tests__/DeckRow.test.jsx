import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { DeckRow } from '../DeckRow';

const deck = {
  id: 'deck 1', name: 'Atraxa Superfriends', folderName: 'Commander',
  source: 'moxfield', sourceUrl: 'https://moxfield.com/decks/abc', cards: [],
};

describe('DeckRow', () => {
  it('links the deck name to the in-app editor in the same tab', () => {
    render(<DeckRow deck={deck} />);
    const link = screen.getByRole('link', { name: 'Atraxa Superfriends' });
    expect(link).toHaveAttribute('href', '/ui/decks/deck%201');
    expect(link).not.toHaveAttribute('target');
  });

  it('links the source label to the source URL in a new tab', () => {
    render(<DeckRow deck={deck} />);
    const link = screen.getByRole('link', { name: 'moxfield' });
    expect(link).toHaveAttribute('href', 'https://moxfield.com/decks/abc');
    expect(link).toHaveAttribute('target', '_blank');
  });

  it('shows the chosen bracket and nothing when none is chosen', () => {
    const { rerender } = render(<DeckRow deck={{ ...deck, bracket: 3 }} />);
    expect(screen.getByText(/Bracket 3: Upgraded/)).toBeInTheDocument();

    rerender(<DeckRow deck={{ ...deck, bracket: null }} />);
    expect(screen.queryByText(/Bracket/)).not.toBeInTheDocument();
  });

  it('shows the source as plain text when the deck has no source URL', () => {
    render(<DeckRow deck={{ ...deck, source: 'manual', sourceUrl: null }} />);
    expect(screen.getByText(/manual/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'manual' })).not.toBeInTheDocument();
  });
});
