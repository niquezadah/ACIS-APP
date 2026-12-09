package cl.acis.microservicio.service;

import cl.acis.microservicio.dto.FieldDtos.CatalogEntry;
import cl.acis.microservicio.dto.FieldDtos.Equipment;
import cl.acis.microservicio.repository.FieldCatalogRepository;
import cl.acis.microservicio.service.Identity.User;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class FieldCatalogService {
    private final FieldCatalogRepository catalog;

    public FieldCatalogService(FieldCatalogRepository catalog) {
        this.catalog = catalog;
    }

    public List<CatalogEntry> list(User user) {
        return user.manager() || user.admin() ? catalog.list() : List.of();
    }

    public void save(User user, UUID id, CatalogEntry entry) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        boolean technician = "technicians".equals(entry.kind());
        if ((!technician && !"sites".equals(entry.kind())) || entry.name() == null || entry.name().trim().length() < 2) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        String name = entry.name().trim();
        String email = Objects.toString(entry.email(), "").trim().toLowerCase(Locale.ROOT);
        String address = Objects.toString(entry.address(), "").trim();
        String client = Objects.toString(entry.client(), "").trim();
        if ((technician && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) ||
            (!technician && (address.length() < 5 || client.length() < 2)) ||
            entry.name().length() > 140 || address.length() > 255 || client.length() > 140 || email.length() > 254
        ) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        String key = technician ? email : (name + "|" + address).toLowerCase(Locale.ROOT);
        try {
            catalog.save(new CatalogEntry(id, entry.kind(), name, address, client, email, entry.active()), key);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT);
        }
    }

    public List<Equipment> equipment(User user, UUID site) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        return catalog.equipment(site);
    }

    public void saveEquipment(User user, UUID id, Equipment equipment) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        active(equipment.site(), "sites");
        if (equipment.name() == null || equipment.name().isBlank() || equipment.name().length() > 140 ||
            equipment.location() == null || equipment.location().isBlank() || equipment.location().length() > 180
        ) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        try {
            catalog.saveEquipment(new Equipment(id, equipment.site(), equipment.name().trim(),
                equipment.location().trim(), equipment.active(), equipment.lastService()));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT);
        }
    }

    CatalogEntry active(UUID id, String kind) {
        return catalog.active(id, kind).orElseThrow(() -> new ResponseStatusException(BAD_REQUEST));
    }

    boolean activeEquipment(UUID site, String name) {
        return catalog.activeEquipment(site, name);
    }
}
