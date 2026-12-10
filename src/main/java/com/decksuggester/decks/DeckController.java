package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.CurrentUserService;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.folders.FolderService;
import com.decksuggester.spellbook.RecommendationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/decks")
public class DeckController {

    private final DeckRepository deckRepository;
    private final DeckImportService importService;
    private final DeckEditService editService;
    private final DeckHistoryService historyService;
    private final RecommendationService recommendationService;
    private final FolderService folderService;
    private final CurrentUserService currentUser;
    private final ImportProgressTracker importTracker;
    private final BracketAnalysisService bracketAnalysisService;
    private final DeckCatalogService catalogService;

    public DeckController(DeckRepository deckRepository, DeckImportService importService,
                          DeckEditService editService, DeckHistoryService historyService,
                          RecommendationService recommendationService,
                          FolderService folderService, CurrentUserService currentUser,
                          ImportProgressTracker importTracker,
                          BracketAnalysisService bracketAnalysisService,
                          DeckCatalogService catalogService) {
        this.bracketAnalysisService = bracketAnalysisService;
        this.catalogService = catalogService;
        this.deckRepository = deckRepository;
        this.importService = importService;
        this.editService = editService;
        this.historyService = historyService;
        this.recommendationService = recommendationService;
        this.folderService = folderService;
        this.currentUser = currentUser;
        this.importTracker = importTracker;
    }

    @GetMapping({ "", "/" })
    public List<Deck> decks() {
        UserIdentity owner = currentUser.require();
        return deckRepository.findAllByOwnerIdAndLibraryIdOrderByNameAsc(
                owner.ownerId(), owner.libraryId());
    }

    /** Imports a deck (or Archidekt folder of decks) from a pasted URL. */
    @PostMapping({ "", "/" })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
    public DeckImportService.ImportResult importDeck(@RequestBody ImportRequest request) {
        if (request == null || request.url() == null || request.url().isBlank()) {
            throw new InvalidRequestException("A JSON body containing a url is required");
        }
        UserIdentity owner = currentUser.require();
        // A client-supplied importId lets the UI poll /imports/{importId} while this request runs.
        ImportProgress progress = request.importId() == null || request.importId().isBlank()
                ? new ImportProgress() : importTracker.start(owner, request.importId());
        return importService.importByUrl(request.url(), owner, progress);
    }

    /** Live progress of an import started with the given importId. */
    @GetMapping("/imports/{importId}")
    public ImportProgress.Snapshot importProgress(@PathVariable String importId) {
        return importTracker.find(currentUser.require(), importId)
                .map(ImportProgress::snapshot)
                .orElseThrow(() -> new DeckNotFoundException(importId));
    }

    /** Creates a deck from a pasted card list plus a required signature card. */
    @PostMapping({ "/manual", "/manual/" })
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
    public Deck importManualDeck(@RequestBody DeckImportService.ManualImportRequest request) {
        return importService.importManualDeck(request, currentUser.require());
    }

    @PutMapping("/{id}")
    public Deck update(@PathVariable String id, @RequestBody DeckUpdateRequest request) {
        UserIdentity owner = currentUser.require();
        Deck deck = deckRepository.findByIdAndOwnerIdAndLibraryId(
                        id, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(id));
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new InvalidRequestException("Deck name cannot be blank");
        }
        deck.setName(request.name().trim());
        if (request.description() != null) {
            deck.setDescription(request.description());
        }
        return deckRepository.save(deck);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        UserIdentity owner = currentUser.require();
        if (deckRepository.deleteByIdAndOwnerIdAndLibraryId(
                id, owner.ownerId(), owner.libraryId()) == 0) {
            throw new DeckNotFoundException(id);
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping({ "", "/" })
    public ResponseEntity<Void> deleteAll() {
        UserIdentity owner = currentUser.require();
        deckRepository.deleteAllByOwnerIdAndLibraryId(owner.ownerId(), owner.libraryId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/bracket")
    public Deck setBracket(@PathVariable String id, @RequestBody BracketRequest request) {
        UserIdentity owner = currentUser.require();
        Deck deck = deckRepository.findByIdAndOwnerIdAndLibraryId(
                        id, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(id));
        Integer bracket = request == null ? null : request.bracket();
        if (bracket != null && (bracket < 1 || bracket > 5)) {
            throw new InvalidRequestException("Bracket must be between 1 and 5");
        }
        deck.setBracket(bracket);
        return deckRepository.save(deck);
    }

    @GetMapping("/{id}/bracket-analysis")
    public BracketAnalysisService.BracketAnalysis bracketAnalysis(@PathVariable String id) {
        UserIdentity owner = currentUser.require();
        Deck deck = deckRepository.findByIdAndOwnerIdAndLibraryId(
                        id, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(id));
        return bracketAnalysisService.analyze(deck);
    }

    @GetMapping("/{id}")
    public Deck deck(@PathVariable String id) {
        UserIdentity owner = currentUser.require();
        return deckRepository.findByIdAndOwnerIdAndLibraryId(
                        id, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(id));
    }

    @GetMapping("/card-search")
    public List<DeckEditService.CardSuggestion> searchCards(
            @org.springframework.web.bind.annotation.RequestParam("q") String query) {
        currentUser.require();
        return editService.searchCards(query);
    }

    /** Every catalog card matching the deck editor's filters, for building the deck. */
    @GetMapping("/{id}/catalog")
    public DeckCatalogService.CatalogPage catalog(
            @PathVariable String id,
            @org.springframework.web.bind.annotation.RequestParam(value = "q", required = false) String query,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "manaValue", required = false) List<String> manaValues,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "type", required = false) List<String> types,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "subtype", required = false) List<String> subtypes,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "includeLands", defaultValue = "false") boolean includeLands,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "offset", defaultValue = "0") int offset,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "limit", defaultValue = "100") int limit) {
        return catalogService.browse(currentUser.require(), id, query, manaValues, types, subtypes,
                includeLands, offset, limit);
    }

    /** How many catalog cards each mana value, card type and subtype has, under the deck editor's filters. */
    @GetMapping("/{id}/catalog/stats")
    public DeckCatalogService.CatalogStats catalogStats(
            @PathVariable String id,
            @org.springframework.web.bind.annotation.RequestParam(value = "q", required = false) String query,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "manaValue", required = false) List<String> manaValues,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "type", required = false) List<String> types,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "subtype", required = false) List<String> subtypes,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "includeLands", defaultValue = "false") boolean includeLands,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "subtypeOf", required = false) String subtypeOf) {
        return catalogService.stats(currentUser.require(), id, query, manaValues, types, subtypes,
                includeLands, subtypeOf);
    }

    /** The names of the deck's cards matching a card search, such as {@code o:flying}. */
    @GetMapping("/{id}/search")
    public DeckCatalogService.DeckSearch searchDeck(
            @PathVariable String id,
            @org.springframework.web.bind.annotation.RequestParam(value = "q", required = false) String query) {
        return catalogService.searchDeck(currentUser.require(), id, query);
    }

    @PostMapping("/{id}/cards")
    public Deck addCard(@PathVariable String id, @RequestBody CardMutationRequest request) {
        UserIdentity owner = currentUser.require();
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new InvalidRequestException("A card name is required");
        }
        return editService.addCard(owner, id, request.name());
    }

    @DeleteMapping("/{id}/cards")
    public Deck removeCard(@PathVariable String id, @RequestBody CardMutationRequest request) {
        UserIdentity owner = currentUser.require();
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new InvalidRequestException("A card identifier is required");
        }
        return editService.removeCard(owner, id, request.name());
    }

    /** Moves a deck into a folder, or to the library root when {@code folderId} is blank. */
    @PutMapping("/{id}/signature-cards")
    public Deck setSignatureCards(@PathVariable String id, @RequestBody SignatureCardsRequest request) {
        return editService.setSignatureCards(currentUser.require(), id,
                request == null ? null : request.commanders(),
                request == null ? null : request.companion());
    }

    @PutMapping("/{id}/cards/printing")
    public Deck changePrinting(@PathVariable String id, @RequestBody ChangePrintingRequest request) {
        return editService.changePrinting(currentUser.require(), id,
                request == null ? null : request.currentScryfallId(),
                request == null ? null : request.printingScryfallId());
    }

    @PutMapping("/{id}/folder")
    public Deck moveDeckToFolder(@PathVariable String id,
                                 @RequestBody MoveDeckFolderRequest request) {
        return folderService.moveDeck(currentUser.require(), id,
                request == null ? null : request.folderId());
    }

    @GetMapping("/{id}/recommendations")
    public List<RecommendationService.Recommendation> recommendations(
            @PathVariable String id,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "filter", defaultValue = "legal") String filter,
            @org.springframework.web.bind.annotation.RequestParam(
                    value = "format", defaultValue = "commander") String format) {
        UserIdentity owner = currentUser.require();
        Deck deck = deckRepository.findByIdAndOwnerIdAndLibraryId(
                        id, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(id));
        RecommendationService.FilterMode mode = RecommendationService.FilterMode.fromQuery(filter);
        return recommendationService.recommend(deck, 50, mode, format);
    }

    @GetMapping("/history")
    public List<DeckHistory> history() {
        UserIdentity owner = currentUser.require();
        return historyService.recentForOwner(owner);
    }

    public record CardMutationRequest(String name) {
    }

    public record ImportRequest(String url, String importId) {
    }

    public record MoveDeckFolderRequest(String folderId) {
    }

    public record SignatureCardsRequest(List<String> commanders, String companion) {
    }

    public record ChangePrintingRequest(String currentScryfallId, String printingScryfallId) {
    }

    public record BracketRequest(Integer bracket) {
    }

    public record DeckUpdateRequest(String name, String description) {
    }
}
