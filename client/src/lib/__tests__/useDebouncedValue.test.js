import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import { useDebouncedValue } from '../useDebouncedValue';

describe('useDebouncedValue', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('waits for the value to settle, but clears at once', () => {
    const { result, rerender } = renderHook(({ value }) => useDebouncedValue(value, 300),
      { initialProps: { value: '' } });

    rerender({ value: 'o:dr' });
    rerender({ value: 'o:draw' });
    expect(result.current).toBe('');
    act(() => vi.advanceTimersByTime(300));
    expect(result.current).toBe('o:draw');

    rerender({ value: '' });
    expect(result.current).toBe('');
  });
});
