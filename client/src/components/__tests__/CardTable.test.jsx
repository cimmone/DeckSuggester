import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { CardTable } from '../CardTable';

const cards = [
  { name: 'Sol Ring', typeLine: 'Artifact', manaValue: 1, quantity: 1, matchedScryfallCard: true },
  { name: 'Arcane Signet', typeLine: 'Artifact', manaValue: 2, quantity: 0, matchedScryfallCard: true },
];

describe('CardTable', () => {
  it('offers only an add button, and copies in the deck, when add-only', () => {
    const onAddCard = vi.fn();
    render(<CardTable cards={cards} addOnly onAddCard={onAddCard} />);

    expect(screen.getByRole('columnheader', { name: 'In deck' })).toBeInTheDocument();
    expect(screen.queryByTitle(/Remove one/)).not.toBeInTheDocument();
    expect(screen.getByText('1×')).toBeInTheDocument();
    expect(screen.getByText('—', { selector: '.quantity' })).toBeInTheDocument();
    fireEvent.click(screen.getByTitle('Add Arcane Signet to the deck'));
    expect(onAddCard).toHaveBeenCalledWith('Arcane Signet');
  });

  it('shows a small thumbnail beside each name only when asked', () => {
    const { container, rerender } = render(<CardTable cards={cards} addOnly onAddCard={() => {}} />);
    expect(container.querySelectorAll('.card-thumb')).toHaveLength(0);

    rerender(<CardTable cards={[{ ...cards[0], scryfallId: 'sol-1' }, { name: 'Homebrew', quantity: 1 }]}
      addOnly thumbnails onAddCard={() => {}} />);
    const images = container.querySelectorAll('.card-thumb img');
    expect(images).toHaveLength(1);
    expect(images[0].getAttribute('src')).toBe('/api/v1/cards/sol-1/image?size=small');
    expect(images[0]).toHaveAttribute('alt', '');
    expect(images[0]).toHaveAttribute('loading', 'lazy');
    expect(container.querySelectorAll('.card-thumb.is-empty')).toHaveLength(1);
  });
});
