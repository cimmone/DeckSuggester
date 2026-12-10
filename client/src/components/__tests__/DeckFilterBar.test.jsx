import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { DeckFilterBar } from '../DeckFilterBar';

describe('DeckFilterBar', () => {
  it('renders nothing while the deck list is unfiltered', () => {
    const { container } = render(<DeckFilterBar filters={[]} onReset={() => {}} />);
    expect(container).toBeEmptyDOMElement();
  });

  it('clears one filter from its chip, or every filter from the reset button', () => {
    const onClear = vi.fn();
    const onReset = vi.fn();
    render(<DeckFilterBar filters={[{ key: 'manaValue', label: 'Mana value 2, 3', onClear }]}
      onReset={onReset} />);

    fireEvent.click(screen.getByRole('button', { name: 'Clear filter: Mana value 2, 3' }));
    expect(onClear).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole('button', { name: 'Reset filters' }));
    expect(onReset).toHaveBeenCalledOnce();
  });
});
