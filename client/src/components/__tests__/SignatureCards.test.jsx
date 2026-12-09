import { describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { SignatureCards } from '../SignatureCards';

const atraxa = { scryfallId: 'a', name: 'Atraxa' };
const braids = { scryfallId: 'b', name: 'Braids' };

function frontCard() {
  return document.querySelector('.signature-stack-card.front').getAttribute('aria-label');
}

describe('SignatureCards', () => {
  it('shows one card without overlapping it', () => {
    const { container } = render(<SignatureCards cards={[atraxa]} />);

    expect(screen.getByAltText('Atraxa')).toBeInTheDocument();
    expect(container.querySelector('.overlapping')).toBeNull();
  });

  it('starts two cards overlapping with the first in front', () => {
    render(<SignatureCards cards={[atraxa, braids]} />);

    expect(screen.getAllByRole('group')).toHaveLength(2);
    expect(frontCard()).toBe('Atraxa');
  });

  it.each([
    ['hover', fireEvent.mouseEnter],
    ['click', fireEvent.click],
    ['keyboard focus', fireEvent.focus],
  ])('brings a card to the front on %s', (_name, bringForward) => {
    render(<SignatureCards cards={[atraxa, braids]} />);

    bringForward(screen.getByRole('group', { name: 'Braids' }));
    expect(frontCard()).toBe('Braids');

    bringForward(screen.getByRole('group', { name: 'Atraxa' }));
    expect(frontCard()).toBe('Atraxa');
  });

  it('chooses a printing when clicking a single card', () => {
    const onChoosePrinting = vi.fn();
    render(<SignatureCards cards={[atraxa]} onChoosePrinting={onChoosePrinting} />);

    fireEvent.click(screen.getByRole('group', { name: 'Atraxa' }));

    expect(onChoosePrinting).toHaveBeenCalledWith(atraxa);
  });

  it('chooses a printing when clicking a card brought forward by hovering', () => {
    const onChoosePrinting = vi.fn();
    render(<SignatureCards cards={[atraxa, braids]} onChoosePrinting={onChoosePrinting} />);
    const card = screen.getByRole('group', { name: 'Braids' });

    fireEvent.mouseEnter(card);
    fireEvent.pointerDown(card);
    fireEvent.focus(card);
    fireEvent.click(card);

    expect(onChoosePrinting).toHaveBeenCalledWith(braids);
  });

  it('only brings a card forward on a first tap, then chooses a printing on the second', () => {
    const onChoosePrinting = vi.fn();
    render(<SignatureCards cards={[atraxa, braids]} onChoosePrinting={onChoosePrinting} />);
    const card = screen.getByRole('group', { name: 'Braids' });

    const tap = () => {
      fireEvent.pointerDown(card);
      fireEvent.mouseEnter(card);
      fireEvent.focus(card);
      fireEvent.click(card);
    };
    tap();
    expect(frontCard()).toBe('Braids');
    expect(onChoosePrinting).not.toHaveBeenCalled();

    tap();
    expect(onChoosePrinting).toHaveBeenCalledWith(braids);
  });

  it('shows a companion in the stack with a label, and it can choose a printing', () => {
    const onChoosePrinting = vi.fn();
    const lurrus = { scryfallId: 'l', name: 'Lurrus' };
    render(<SignatureCards cards={[atraxa]} companion={lurrus} onChoosePrinting={onChoosePrinting} />);
    const card = screen.getByRole('group', { name: 'Lurrus' });

    expect(screen.getAllByRole('group')).toHaveLength(2);
    expect(screen.getByText('Companion')).toBeInTheDocument();
    fireEvent.mouseEnter(card);
    fireEvent.click(card);
    expect(onChoosePrinting).toHaveBeenCalledWith(lurrus);
  });

  it('chooses a printing with Enter', () => {
    const onChoosePrinting = vi.fn();
    render(<SignatureCards cards={[atraxa]} onChoosePrinting={onChoosePrinting} />);

    fireEvent.keyDown(screen.getByRole('group', { name: 'Atraxa' }), { key: 'Enter' });

    expect(onChoosePrinting).toHaveBeenCalledWith(atraxa);
  });

  it('does not offer printings for a card with no Scryfall match', () => {
    const onChoosePrinting = vi.fn();
    const { container } = render(<SignatureCards cards={[{ name: 'Unknown' }]} onChoosePrinting={onChoosePrinting} />);

    fireEvent.click(container.querySelector('.signature-stack-card'));

    expect(onChoosePrinting).not.toHaveBeenCalled();
  });

  it('does not choose a printing when flipping a double-faced card', () => {
    const onChoosePrinting = vi.fn();
    render(<SignatureCards cards={[{ scryfallId: 'd', name: 'Dual', backImageUrl: 'https://img/back' }]}
      onChoosePrinting={onChoosePrinting} />);

    fireEvent.click(screen.getByRole('button', { name: /Show back face/ }));

    expect(onChoosePrinting).not.toHaveBeenCalled();
  });
});
