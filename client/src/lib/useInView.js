import { useEffect, useState } from 'react';

// Whether the element `ref` points at has come within `rootMargin` of the
// screen. Once true it stays true, so whatever it reveals loads only once.
// Without IntersectionObserver (old browsers, the test DOM) it is true at once.
export function useInView(ref, rootMargin = '0px') {
  const [inView, setInView] = useState(() => typeof IntersectionObserver === 'undefined');

  useEffect(() => {
    const element = ref.current;
    if (inView || !element) return undefined;
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        setInView(true);
        observer.disconnect();
      }
    }, { rootMargin });
    observer.observe(element);
    return () => observer.disconnect();
  }, [ref, rootMargin, inView]);

  return inView;
}
