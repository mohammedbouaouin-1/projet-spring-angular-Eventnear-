package ma.eventnear.controller;

import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.professional.ProfessionalCardResponse;
import ma.eventnear.service.FavoriteService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    public List<ProfessionalCardResponse> listFavorites(Authentication auth) {
        return favoriteService.listFavorites(auth.getName());
    }

    @PostMapping("/{professionalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addFavorite(Authentication auth, @PathVariable Long professionalId) {
        favoriteService.addFavorite(auth.getName(), professionalId);
    }

    @DeleteMapping("/{professionalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFavorite(Authentication auth, @PathVariable Long professionalId) {
        favoriteService.removeFavorite(auth.getName(), professionalId);
    }
}
