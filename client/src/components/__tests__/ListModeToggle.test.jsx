import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { ListModeToggle } from '../ListModeToggle';

describe('ListModeToggle', () => {
  it('marks the current mode and switches to the other', () => {
    const onChange = vi.fn();
    render(<ListModeToggle mode="edit" onChange={onChange} />);

    expect(screen.getByRole('button', { name: 'Edit' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: 'Build' })).toHaveAttribute('aria-pressed', 'false');
    fireEvent.click(screen.getByRole('button', { name: 'Build' }));
    expect(onChange).toHaveBeenCalledWith('build');
  });
});
