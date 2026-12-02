package dev.caixadev.tools.plbsanitaire.api;

import dev.caixadev.application.dto.response.ApiErrorResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Erreurs de saisie du moteur (valeur hors domaine, reseau incoherent, aucun
 * tube ne convient...) : 400 avec le message du moteur, redige pour
 * l'utilisateur et sans detail interne. Limite aux controleurs de
 * {@code plb-sanitaire}.
 */
@RestControllerAdvice(assignableTypes = PlbSanitaireController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PlbSanitaireExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidInput(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.of("CALCULATION_INPUT_ERROR", ex.getMessage()));
    }
}
