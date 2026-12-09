import { describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { PrintingPicker } from '../PrintingPicker';

const card = { name: 'Extus', scryfallId: 'zhs-1' };
const english = { scryfallId: 'en-1', lang: 'en', setCode: 'stx', setName: 'Strixhaven', collectorNumber: '149' };
const showcase = { scryfallId: 'en-2', lang: 'en', setCode: 'stx', setName: 'Strixhaven Showcase', collectorNumber: '323' };
const chinese = { scryfallId: 'zhs-1', lang: 'zhs', setCode: 'stx', setName: 'Strixhaven CN', collectorNumber: '149' };

function securedFetch(printings, ok = true) {
  return vi.fn(() => Promise.resolve({ ok, json: () => Promise.resolve(printings) }));
}

function renderPicker(printings, props = {}) {
  const fetcher = securedFetch(printings);
  render(<PrintingPicker card={card} securedFetch={fetcher} onChoose={() => {}} onClose={() => {}} {...props} />);
  return fetcher;
}

describe('PrintingPicker', () => {
  it('looks up printings by the encoded card name', async () => {
    const fetcher = renderPicker([english], { card: { name: 'A // B', scryfallId: 'x' } });

    await screen.findByText('Strixhaven');
    expect(fetcher).toHaveBeenCalledWith('/api/v1/cards/printings?name=A%20%2F%2F%20B');
  });

  it('shows English printings by default, even when the current one is another language', async () => {
    renderPicker([english, showcase, chinese]);

    expect(await screen.findByText('Strixhaven')).toBeInTheDocument();
    expect(screen.getByText('Strixhaven Showcase')).toBeInTheDocument();
    expect(screen.queryByText('Strixhaven CN')).toBeNull();
    expect(screen.getByText('2 printings')).toBeInTheDocument();
  });

  it('filters by language and marks the current printing', async () => {
    renderPicker([english, chinese]);
    await screen.findByText('Strixhaven');

    fireEvent.change(screen.getByLabelText(/Language/), { target: { value: 'zhs' } });

    expect(screen.queryByText('Strixhaven')).toBeNull();
    expect(screen.getByRole('button', { name: /Strixhaven CN/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByText(/Simplified Chinese · Current/)).toBeInTheDocument();
  });

  it('shows every language when a card has no English printing', async () => {
    renderPicker([chinese]);

    expect(await screen.findByText('Strixhaven CN')).toBeInTheDocument();
    expect(screen.getByLabelText(/Language/)).toHaveValue('all');
  });

  it('passes the chosen printing up', async () => {
    const onChoose = vi.fn();
    renderPicker([english], { onChoose });

    fireEvent.click(await screen.findByRole('button', { name: /Strixhaven/ }));

    expect(onChoose).toHaveBeenCalledWith(english);
  });

  it('closes on Escape and on the backdrop, but not from inside the dialog', async () => {
    const onClose = vi.fn();
    renderPicker([english], { onClose });
    const heading = await screen.findByRole('heading', { name: 'Extus' });

    fireEvent.click(heading);
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('dialog'));
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('shows an error when printings cannot be loaded', async () => {
    render(<PrintingPicker card={card} securedFetch={securedFetch([], false)}
      onChoose={() => {}} onClose={() => {}} />);

    expect(await screen.findByText('Could not load the printings of this card.')).toBeInTheDocument();
  });
});
