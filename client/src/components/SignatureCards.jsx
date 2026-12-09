import { useRef, useState } from 'react';
import { SignatureCard } from './SignatureCard';

/**
 * A deck's signature cards. Two cards overlap, and hovering, focusing or clicking
 * one brings it to the front. Clicking a card already in front chooses its printing.
 */
export function SignatureCards({ cards: commanders, companion, onChoosePrinting }) {
  const cards = companion ? [...commanders, companion] : commanders;
  const [frontIndex, setFrontIndex] = useState(0);
  // A touch focuses a card before its click arrives, so whether it was already
  // in front has to be read when the press starts.
  const pressedFrontCard = useRef(null);
  const overlapping = cards.length > 1;

  function canChoosePrinting(card) {
    return Boolean(onChoosePrinting && card.scryfallId);
  }

  function onClick(card, index) {
    const wasFront = pressedFrontCard.current ?? index === frontIndex;
    pressedFrontCard.current = null;
    setFrontIndex(index);
    if (wasFront && canChoosePrinting(card)) onChoosePrinting(card);
  }

  function onKeyDown(event, card) {
    if (event.target === event.currentTarget && (event.key === 'Enter' || event.key === ' ')
      && canChoosePrinting(card)) {
      event.preventDefault();
      onChoosePrinting(card);
    }
  }

  return (
    <div className={`signature-stack${overlapping ? ' overlapping' : ''}`}>
      {cards.map((card, index) => {
        const focusable = overlapping || canChoosePrinting(card);
        return (
          <div key={card.scryfallId || card.name}
            role={focusable ? 'group' : undefined}
            tabIndex={focusable ? 0 : undefined}
            aria-label={focusable ? card.name : undefined}
            title={canChoosePrinting(card) ? 'Choose a printing' : undefined}
            className={`signature-stack-card${index === frontIndex ? ' front' : ''}${canChoosePrinting(card) ? ' choosable' : ''}`}
            onMouseEnter={() => setFrontIndex(index)}
            onFocus={() => setFrontIndex(index)}
            onPointerDown={() => { pressedFrontCard.current = index === frontIndex; }}
            onClick={() => onClick(card, index)}
            onKeyDown={(event) => onKeyDown(event, card)}>
            <SignatureCard card={card} />
            {card === companion && <span className="companion-badge">Companion</span>}
          </div>
        );
      })}
    </div>
  );
}
