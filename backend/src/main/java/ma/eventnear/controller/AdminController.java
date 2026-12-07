package ma.eventnear.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.admin.AdminDtos.*;
import ma.eventnear.dto.auth.UserResponse;
import ma.eventnear.dto.review.ReviewResponse;
import ma.eventnear.service.AdminService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/stats")
    public GlobalStatsResponse getStats() {
        return adminService.getGlobalStats();
    }

    @GetMapping("/users")
    public List<UserResponse> listUsers() {
        return adminService.listUsers();
    }

    @PatchMapping("/users/{userId}/toggle-active")
    public UserResponse toggleUser(Authentication auth, @PathVariable Long userId) {
        return adminService.toggleUserActive(auth.getName(), userId);
    }

    @GetMapping("/professionals")
    public List<AdminProfessionalItem> listProfessionals() {
        return adminService.listProfessionals();
    }

    @PatchMapping("/professionals/{professionalId}/verify")
    public AdminProfessionalItem verifyProfessional(
            Authentication auth,
            @PathVariable Long professionalId,
            @Valid @RequestBody VerifyProfessionalRequest request
    ) {
        return adminService.verifyProfessional(auth.getName(), professionalId, request.status());
    }

    @GetMapping("/reviews")
    public List<ReviewResponse> listReviews() {
        return adminService.listAllReviews();
    }

    @PatchMapping("/reviews/{reviewId}/moderate")
    public ReviewResponse moderateReview(
            @PathVariable Long reviewId,
            @Valid @RequestBody ModerateReviewRequest request
    ) {
        return adminService.moderateReview(reviewId, request);
    }

    @GetMapping("/cities")
    public List<AdminCityItem> listCities() {
        return adminService.listCities();
    }

    @PostMapping("/cities")
    public ResponseEntity<AdminCityItem> createCity(@Valid @RequestBody CreateCityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createCity(request));
    }

    @PatchMapping("/cities/{cityId}/toggle")
    public AdminCityItem toggleCity(@PathVariable Long cityId) {
        return adminService.toggleCity(cityId);
    }

    @GetMapping("/categories")
    public List<AdminCategoryItem> listCategories() {
        return adminService.listCategories();
    }

    @PostMapping("/categories")
    public ResponseEntity<AdminCategoryItem> createCategory(@Valid @RequestBody CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createCategory(request));
    }

    @PatchMapping("/categories/{categoryId}/toggle")
    public AdminCategoryItem toggleCategory(@PathVariable Long categoryId) {
        return adminService.toggleCategory(categoryId);
    }

    @GetMapping("/event-types")
    public List<AdminEventTypeItem> listEventTypes() {
        return adminService.listEventTypes();
    }

    @PostMapping("/event-types")
    public ResponseEntity<AdminEventTypeItem> createEventType(@Valid @RequestBody CreateEventTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createEventType(request));
    }

    @PatchMapping("/event-types/{eventTypeId}/toggle")
    public AdminEventTypeItem toggleEventType(@PathVariable Long eventTypeId) {
        return adminService.toggleEventType(eventTypeId);
    }
}
