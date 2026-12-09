import { describe, it, expect } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { CardImage } from '../CardImage';

describe('CardImage', () => {
  it('shows the loading state until the image loads', () => {
    const { container } = render(<CardImage src="/a.jpg" alt="Sol Ring" />);
    expect(container.querySelector('.card-image')).toHaveClass('is-loading');
    fireEvent.load(screen.getByAltText('Sol Ring'));
    expect(container.querySelector('.card-image')).toHaveClass('is-loaded');
  });

  it('falls back to the card name when the image fails', () => {
    const { container } = render(<CardImage src="/a.jpg" alt="Sol Ring" />);
    fireEvent.error(screen.getByAltText('Sol Ring'));
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(container.querySelector('.card-image')).toHaveClass('is-error');
    expect(screen.getByText('Sol Ring')).toBeInTheDocument();
  });

  it('goes back to loading when the source changes', () => {
    const { container, rerender } = render(<CardImage src="/a.jpg" alt="Sol Ring" />);
    fireEvent.load(screen.getByAltText('Sol Ring'));
    rerender(<CardImage src="/b.jpg" alt="Sol Ring" />);
    expect(container.querySelector('.card-image')).toHaveClass('is-loading');
  });
});
