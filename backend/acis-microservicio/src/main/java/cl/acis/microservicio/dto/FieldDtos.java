package cl.acis.microservicio.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class FieldDtos {
    private FieldDtos() {}

    public record Plan(
        @NotNull UUID site, @NotNull UUID technician, String scheduled,
        Double latitude, Double longitude, int slaHours
    ) {}

    public record Write(
        @NotNull UUID operation, long revision, @Valid @NotNull Plan plan,
        @Valid @NotNull OrderRequest order, @NotNull @Size(max = 10) List<String> photos
    ) {}

    public record Correction(@Positive long revision, @NotBlank @Size(max = 300) String reason) {}
    public record Visit(OrderResponse order, Plan plan, long revision, long created, List<String> photos,
                        String correctionReason) {}
    public record Event(String name, String action, long at, String reason) {}
    public record CatalogEntry(UUID id, String kind, String name, String address, String client, String email, boolean active) {}
    public record Equipment(UUID id, UUID site, String name, String location, boolean active, long lastService) {}
}
