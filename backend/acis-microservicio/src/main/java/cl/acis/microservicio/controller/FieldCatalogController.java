package cl.acis.microservicio.controller;

import cl.acis.microservicio.dto.FieldDtos.CatalogEntry;
import cl.acis.microservicio.dto.FieldDtos.Equipment;
import cl.acis.microservicio.service.FieldCatalogService;
import cl.acis.microservicio.service.Identity;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/field")
public class FieldCatalogController {
    private final Identity identity;
    private final FieldCatalogService catalog;

    public FieldCatalogController(Identity identity, FieldCatalogService catalog) {
        this.identity = identity;
        this.catalog = catalog;
    }

    @GetMapping("/catalog")
    public List<CatalogEntry> list(@RequestHeader("Authorization") String authorization) {
        return catalog.list(identity.require(authorization));
    }

    @PutMapping("/catalog/{id}")
    public void save(@RequestHeader("Authorization") String authorization, @PathVariable UUID id, @RequestBody CatalogEntry entry) {
        catalog.save(identity.require(authorization), id, entry);
    }

    @GetMapping("/equipment")
    public List<Equipment> equipment(@RequestHeader("Authorization") String authorization, @RequestParam UUID site) {
        return catalog.equipment(identity.require(authorization), site);
    }

    @PutMapping("/equipment/{id}")
    public void saveEquipment(@RequestHeader("Authorization") String authorization, @PathVariable UUID id, @RequestBody Equipment equipment) {
        catalog.saveEquipment(identity.require(authorization), id, equipment);
    }
}
