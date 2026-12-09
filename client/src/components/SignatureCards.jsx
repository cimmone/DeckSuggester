import { useState } from 'react';
import { SignatureCard } from './SignatureCard';

/** A deck's signature cards. Two cards overlap, and hovering, focusing or clicking one brings it to the front. */
export function SignatureCards({ cards }) {
  const [frontIndex, setFrontIndex] = useState(0);

  if (cards.length < 2) {
    return (
      <div className="signature-stack">
        {cards.map((card) => <SignatureCard key={card.scryfallId || card.name} card={card} />)}
      </div>
    );
  }

  return (
    <div className="signature-stack overlapping">
      {cards.map((card, index) => (
        <div key={card.scryfallId || card.name} role="group" tabIndex={0} aria-label={card.name}
          className={`signature-stack-card${index === frontIndex ? ' front' : ''}`}
          onMouseEnter={() => setFrontIndex(index)}
          onFocus={() => setFrontIndex(index)}
          onClick={() => setFrontIndex(index)}>
          <SignatureCard card={card} />
        </div>
      ))}
    </div>
  );
}
