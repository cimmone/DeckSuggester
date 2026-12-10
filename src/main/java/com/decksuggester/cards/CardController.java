package com.decksuggester.cards;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
public class CardController {

    private final CardRepository cardRepository;
    private final ScryfallImageService imageService;

    public CardController(CardRepository cardRepository, ScryfallImageService imageService) {
        this.cardRepository = cardRepository;
        this.imageService = imageService;
    }

    @GetMapping("/cards/count")
    public long count() {
        return cardRepository.count();
    }

    @GetMapping("/cards/printings")
    public List<CardPrinting> printings(@RequestParam String name) {
        return cardRepository.findPrintings(name).stream()
                .map(card -> new CardPrinting(card.getScryfallId(), card.getLang(), card.getSetCode(),
                        card.getSetName(), card.getCollectorNumber(), card.getReleasedAt()))
                .toList();
    }

    @GetMapping("/cards/{scryfallId}/image")
    public ResponseEntity<byte[]> image(@PathVariable String scryfallId,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "face", required = false) String face,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "size", required = false) String size) {
        ScryfallImageService.ProxiedImage image = imageService.fetch(scryfallId, face, size);
        return ResponseEntity.ok()
                .contentType(image.contentType())
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(image.bytes());
    }

    public record CardPrinting(String scryfallId, String lang, String setCode, String setName,
                               String collectorNumber, String releasedAt) {
    }
}
