import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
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

  describe('thumbnails', () => {
    afterEach(() => vi.unstubAllGlobals());

    // Stands in for the browser's IntersectionObserver, so the test decides
    // when each thumbnail reaches the screen.
    function stubObserver() {
      const observers = [];
      vi.stubGlobal('IntersectionObserver', class {
        constructor(callback, options) {
          this.callback = callback;
          this.options = options;
          this.elements = [];
          this.disconnect = vi.fn();
          observers.push(this);
        }

        observe(element) { this.elements.push(element); }
      });
      return observers;
    }

    const matched = [{ ...cards[0], scryfallId: 'sol-1' }, { ...cards[1], scryfallId: 'sig-1' }];

    it('fetch a picture only once it scrolls near the screen', () => {
      const observers = stubObserver();
      const { container } = render(<CardTable cards={matched} addOnly thumbnails onAddCard={() => {}} />);

      expect(container.querySelectorAll('.card-thumb img')).toHaveLength(0);
      expect(observers).toHaveLength(2);
      expect(observers[0].options.rootMargin).toBe('100px');

      const solRing = observers.find((observer) => observer.elements[0].closest('tr').textContent.includes('Sol Ring'));
      act(() => solRing.callback([{ isIntersecting: true }]));
      const images = container.querySelectorAll('.card-thumb img');
      expect(images).toHaveLength(1);
      expect(images[0].getAttribute('src')).toBe('/api/v1/cards/sol-1/image?size=small');
      expect(solRing.disconnect).toHaveBeenCalled();
    });

    it('open the full-size preview while hovered', () => {
      const { container } = render(<CardTable cards={matched} addOnly thumbnails onAddCard={() => {}} />);
      const thumbnail = container.querySelector('.card-thumb');

      fireEvent.mouseEnter(thumbnail);
      const preview = screen.getByRole('tooltip');
      expect(preview.querySelector('img').getAttribute('src')).toMatch(/\/cards\/(sol|sig)-1\/image$/);
      fireEvent.mouseLeave(thumbnail);
      expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });
  });
});
