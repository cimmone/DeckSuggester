import { describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { SignatureCardsDialog } from '../SignatureCardsDialog';

const deck = {
  id: 'd1',
  name: 'Test Deck',
  signatureCards: [{ name: 'Atraxa' }],
  companion: null,
  cards: [
    { name: 'Sol Ring', includedInDeck: true },
    { name: 'Lurrus', includedInDeck: true },
    { name: 'Maybe Card', includedInDeck: false },
  ],
};

function renderDialog(props = {}) {
  const securedFetch = props.securedFetch || vi.fn(() => Promise.resolve({
    ok: true, json: () => Promise.resolve({ id: 'd1', saved: true }),
  }));
  const onSaved = vi.fn();
  const onClose = vi.fn();
  render(<SignatureCardsDialog deck={props.deck || deck} securedFetch={securedFetch}
    onSaved={onSaved} onClose={onClose} />);
  return { securedFetch, onSaved, onClose };
}

function save() {
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
}

function savedBody(securedFetch) {
  return JSON.parse(securedFetch.mock.calls[0][1].body);
}

describe('SignatureCardsDialog', () => {
  it('saves a commander promoted from the deck list alongside the existing one', async () => {
    const { securedFetch, onSaved } = renderDialog();

    fireEvent.change(screen.getByLabelText('Commander from this deck'), { target: { value: 'Sol Ring' } });
    save();

    await waitFor(() => expect(onSaved).toHaveBeenCalledWith({ id: 'd1', saved: true }));
    expect(securedFetch.mock.calls[0][0]).toBe('/api/v1/decks/d1/signature-cards');
    expect(securedFetch.mock.calls[0][1].method).toBe('PUT');
    expect(savedBody(securedFetch)).toEqual({ commanders: ['Atraxa', 'Sol Ring'], companion: null });
  });

  it('saves a companion promoted from the deck list', async () => {
    const { securedFetch, onSaved } = renderDialog();

    fireEvent.change(screen.getByLabelText('Companion from this deck'), { target: { value: 'Lurrus' } });
    save();

    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(savedBody(securedFetch)).toEqual({ commanders: ['Atraxa'], companion: 'Lurrus' });
  });

  it('leaves cards that are not in the deck out of the deck list choices', () => {
    renderDialog();

    expect(screen.getByLabelText('Commander from this deck')).not.toHaveTextContent('Maybe Card');
  });

  it('moves a card between slots rather than choosing it twice', async () => {
    const { securedFetch, onSaved } = renderDialog({
      deck: { ...deck, signatureCards: [{ name: 'Atraxa' }, { name: 'Braids' }] },
    });

    fireEvent.change(screen.getByLabelText('Companion from this deck'), { target: { value: 'Lurrus' } });
    fireEvent.click(screen.getByRole('button', { name: 'Remove Braids as commander' }));
    fireEvent.change(screen.getByLabelText('Commander from this deck'), { target: { value: 'Lurrus' } });
    save();

    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(savedBody(securedFetch)).toEqual({ commanders: ['Atraxa', 'Lurrus'], companion: null });
  });

  it('moves a commander to the companion slot', async () => {
    const { securedFetch, onSaved } = renderDialog({
      deck: { ...deck, signatureCards: [{ name: 'Atraxa' }, { name: 'Braids' }] },
    });

    fireEvent.change(screen.getByLabelText('Companion from this deck'), { target: { value: 'Braids' } });
    save();

    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(savedBody(securedFetch)).toEqual({ commanders: ['Atraxa'], companion: 'Braids' });
  });

  it('hides the commander pickers at two commanders', () => {
    renderDialog({ deck: { ...deck, signatureCards: [{ name: 'Atraxa' }, { name: 'Braids' }] } });

    expect(screen.queryByLabelText('Commander from this deck')).toBeNull();
    expect(screen.getByLabelText('Companion from this deck')).toBeInTheDocument();
  });

  it('requires at least one commander to save', () => {
    renderDialog();

    fireEvent.click(screen.getByRole('button', { name: 'Remove Atraxa as commander' }));

    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
  });

  it('removes a companion', async () => {
    const { securedFetch, onSaved } = renderDialog({ deck: { ...deck, companion: { name: 'Lurrus' } } });

    fireEvent.click(screen.getByRole('button', { name: 'Remove Lurrus as companion' }));
    save();

    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(savedBody(securedFetch).companion).toBeNull();
  });

  it('shows the server error and stays open when saving fails', async () => {
    const securedFetch = vi.fn(() => Promise.resolve({
      ok: false, json: () => Promise.resolve({ message: 'Nope' }),
    }));
    const { onSaved } = renderDialog({ securedFetch });

    save();

    expect(await screen.findByRole('alert')).toHaveTextContent('Nope');
    expect(onSaved).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled();
  });

  it('closes on Escape without saving', () => {
    const { securedFetch, onClose } = renderDialog();

    fireEvent.keyDown(document, { key: 'Escape' });

    expect(onClose).toHaveBeenCalled();
    expect(securedFetch).not.toHaveBeenCalled();
  });
});
