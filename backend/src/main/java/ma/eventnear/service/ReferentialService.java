package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.dto.referential.CategoryResponse;
import ma.eventnear.dto.referential.CityResponse;
import ma.eventnear.dto.referential.EventTypeResponse;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.EventTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReferentialService {

    private final CityRepository cityRepository;
    private final CategoryRepository categoryRepository;
    private final EventTypeRepository eventTypeRepository;

    public List<CityResponse> getActiveCities() {
        List<CityResponse> responses = new ArrayList<>();
        for (City city : cityRepository.findByActiveTrueOrderByNameAsc()) {
            responses.add(CityResponse.from(city));
        }
        return responses;
    }

    public List<CategoryResponse> getActiveCategories() {
        List<CategoryResponse> responses = new ArrayList<>();
        for (Category category : categoryRepository.findByActiveTrueOrderByNameAsc()) {
            responses.add(CategoryResponse.from(category));
        }
        return responses;
    }

    public List<EventTypeResponse> getActiveEventTypes() {
        List<EventTypeResponse> responses = new ArrayList<>();
        for (EventType eventType : eventTypeRepository.findByActiveTrueOrderByNameAsc()) {
            responses.add(EventTypeResponse.from(eventType));
        }
        return responses;
    }
}
