import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { CardSearchBox } from '../CardSearchBox';

describe('CardSearchBox', () => {
  it('reports what is typed and explains the syntax', () => {
    const onChange = vi.fn();
    render(<CardSearchBox value="" onChange={onChange} />);

    const input = screen.getByRole('searchbox', { name: 'Search cards' });
    expect(input).toHaveAttribute('placeholder', 'Search by name');
    expect(screen.getByText('o:flying')).toBeInTheDocument();
    fireEvent.change(input, { target: { value: 'o:draw' } });
    expect(onChange).toHaveBeenCalledWith('o:draw');
  });

  it('shows the server’s explanation of a bad search', () => {
    render(<CardSearchBox value="o:(" onChange={() => {}} error="Search: a '(' is missing its ')'" />);

    expect(screen.getByRole('alert')).toHaveTextContent("a '(' is missing its ')'");
    expect(screen.getByRole('searchbox')).toHaveAttribute('aria-invalid', 'true');
  });
});
