package ma.eventnear.controller;

import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.referential.CategoryResponse;
import ma.eventnear.dto.referential.CityResponse;
import ma.eventnear.dto.referential.EventTypeResponse;
import ma.eventnear.service.ReferentialService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/referentials")
@RequiredArgsConstructor
public class ReferentialController {

    private final ReferentialService referentialService;

    @GetMapping("/cities")
    public List<CityResponse> getCities() {
        return referentialService.getActiveCities();
    }

    @GetMapping("/categories")
    public List<CategoryResponse> getCategories() {
        return referentialService.getActiveCategories();
    }

    @GetMapping("/event-types")
    public List<EventTypeResponse> getEventTypes() {
        return referentialService.getActiveEventTypes();
    }
}
