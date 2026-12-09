import { useLayoutEffect, useRef, useState } from 'react';

/**
 * A card image that reserves the card's shape while loading, shows a shimmer
 * placeholder, then fades in. Falls back to the card's name if it fails to load.
 */
export function CardImage({ src, alt }) {
  const imageRef = useRef(null);
  // Remembering which src settled resets the state when src changes.
  const [settled, setSettled] = useState({ src: null, status: 'loading' });
  const status = settled.src === src ? settled.status : 'loading';

  // A cached image can already be complete. Settling before the first paint
  // stops it from flashing the placeholder each time a hover preview reopens.
  useLayoutEffect(() => {
    const image = imageRef.current;
    if (image?.complete && image.naturalWidth > 0) setSettled({ src, status: 'loaded' });
  }, [src]);

  if (status === 'error') return <span className="card-image is-error">{alt}</span>;

  return (
    <span className={`card-image is-${status}`}>
      <img ref={imageRef} src={src} alt={alt} loading="lazy"
        onLoad={() => setSettled({ src, status: 'loaded' })}
        onError={() => setSettled({ src, status: 'error' })} />
    </span>
  );
}
