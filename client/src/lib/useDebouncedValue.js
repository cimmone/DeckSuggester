import { useEffect, useState } from 'react';

// `value`, once it has stopped changing for `delay` milliseconds. An empty
// value comes through at once, so clearing a search takes effect immediately.
export function useDebouncedValue(value, delay) {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    if (!value) {
      setDebounced(value);
      return undefined;
    }
    const handle = setTimeout(() => setDebounced(value), delay);
    return () => clearTimeout(handle);
  }, [value, delay]);
  return debounced;
}
