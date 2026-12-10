package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.CurrentUserService;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.folders.FolderService;
import com.decksuggester.spellbook.RecommendationService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeckControllerTests {

    private final DeckRepository deckRepository = mock(DeckRepository.class);
    private final DeckImportService importService = mock(DeckImportService.class);
    private final DeckEditService editService = mock(DeckEditService.class);
    private final DeckHistoryService historyService = mock(DeckHistoryService.class);
    private final RecommendationService recommendationService = mock(RecommendationService.class);
    private final FolderService folderService = mock(FolderService.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final BracketAnalysisService bracketAnalysisService = mock(BracketAnalysisService.class);
    private final DeckController controller =
            new DeckController(deckRepository, importService, editService, historyService,
                    recommendationService, folderService, currentUser,
                    new ImportProgressTracker(), bracketAnalysisService,
                    mock(DeckCatalogService.class));
    private final UserIdentity alice = new UserIdentity("alice-id", "alice", "alice-library");

    @Test
    void savesAndClearsTheChosenBracket() {
        Deck deck = new Deck();
        when(currentUser.require()).thenReturn(alice);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("deck-1", "alice-id", "alice-library"))
                .thenReturn(Optional.of(deck));
        when(deckRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(controller.setBracket("deck-1", new DeckController.BracketRequest(3)).getBracket())
                .isEqualTo(3);
        assertThat(controller.setBracket("deck-1", new DeckController.BracketRequest(null)).getBracket())
                .isNull();
    }

    @Test
    void rejectsABracketOutsideOneToFive() {
        when(currentUser.require()).thenReturn(alice);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("deck-1", "alice-id", "alice-library"))
                .thenReturn(Optional.of(new Deck()));

        for (int bracket : new int[] {0, 6}) {
            assertThatThrownBy(() -> controller.setBracket("deck-1",
                    new DeckController.BracketRequest(bracket)))
                    .isInstanceOf(InvalidRequestException.class);
        }
        verify(deckRepository, never()).save(any());
    }

    @Test
    void bracketRoutesAreScopedToTheOwnersLibrary() {
        when(currentUser.require()).thenReturn(alice);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("someone-elses-deck",
                "alice-id", "alice-library")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.setBracket("someone-elses-deck",
                new DeckController.BracketRequest(2))).isInstanceOf(DeckNotFoundException.class);
        assertThatThrownBy(() -> controller.bracketAnalysis("someone-elses-deck"))
                .isInstanceOf(DeckNotFoundException.class);
    }

    @Test
    void scopesReadsImportsUpdatesAndDeletesToTheAuthenticatedOwnersLibrary() {
        when(currentUser.require()).thenReturn(alice);
        when(deckRepository.findAllByOwnerIdAndLibraryIdOrderByNameAsc("alice-id", "alice-library"))
                .thenReturn(List.of());
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("deck-1", "alice-id", "alice-library"))
                .thenReturn(Optional.of(new Deck()));
        when(deckRepository.save(org.mockito.ArgumentMatchers.any())).thenAnswer(i -> i.getArgument(0));
        when(deckRepository.deleteByIdAndOwnerIdAndLibraryId("deck-2", "alice-id", "alice-library"))
                .thenReturn(1L);

        controller.decks();
        controller.importDeck(new DeckController.ImportRequest(
                "https://archidekt.com/folders/95630", null));
        controller.update("deck-1", new DeckController.DeckUpdateRequest("Renamed", null));
        controller.delete("deck-2");
        controller.deleteAll();

        verify(deckRepository).findAllByOwnerIdAndLibraryIdOrderByNameAsc("alice-id", "alice-library");
        verify(importService).importByUrl(eq("https://archidekt.com/folders/95630"), eq(alice),
                any(ImportProgress.class));
        verify(deckRepository).deleteByIdAndOwnerIdAndLibraryId("deck-2", "alice-id", "alice-library");
        verify(deckRepository).deleteAllByOwnerIdAndLibraryId("alice-id", "alice-library");
    }

    @Test
    void updatingAnotherOwnersDeckIsReportedAsNotFound() {
        when(currentUser.require()).thenReturn(alice);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("someone-elses-deck",
                "alice-id", "alice-library")).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.update(
                        "someone-elses-deck", new DeckController.DeckUpdateRequest("x", null)))
                .isInstanceOf(DeckNotFoundException.class);
    }
}
