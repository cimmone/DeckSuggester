import { describe, it, expect } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { SignatureCards } from '../SignatureCards';

const atraxa = { scryfallId: 'a', name: 'Atraxa' };
const braids = { scryfallId: 'b', name: 'Braids' };

function frontCard() {
  return document.querySelector('.signature-stack-card.front').getAttribute('aria-label');
}

describe('SignatureCards', () => {
  it('shows one card without overlap controls', () => {
    const { container } = render(<SignatureCards cards={[atraxa]} />);

    expect(screen.getByAltText('Atraxa')).toBeInTheDocument();
    expect(container.querySelector('.overlapping')).toBeNull();
    expect(screen.queryByRole('group')).toBeNull();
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
});
