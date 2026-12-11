package cl.acis.microservicio.controller;

import cl.acis.microservicio.dto.FieldDtos.Event;
import cl.acis.microservicio.dto.FieldDtos.Correction;
import cl.acis.microservicio.dto.FieldDtos.Visit;
import cl.acis.microservicio.dto.FieldDtos.Write;
import cl.acis.microservicio.service.FieldOrderService;
import cl.acis.microservicio.service.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/field/orders")
public class FieldOrderController {
    private final Identity identity;
    private final FieldOrderService orders;

    public FieldOrderController(Identity identity, FieldOrderService orders) {
        this.identity = identity;
        this.orders = orders;
    }

    @GetMapping
    public List<Visit> list(@RequestHeader("Authorization") String authorization) {
        return orders.list(identity.require(authorization));
    }

    @PostMapping
    public Visit create(@RequestHeader("Authorization") String authorization, @Valid @RequestBody Write write) {
        return orders.create(identity.require(authorization), write);
    }

    @PutMapping("/{id}")
    public Visit update(@RequestHeader("Authorization") String authorization, @PathVariable long id, @Valid @RequestBody Write write) {
        return orders.update(identity.require(authorization), id, write);
    }

    @DeleteMapping("/{id}")
    public void delete(@RequestHeader("Authorization") String authorization, @PathVariable long id, @RequestParam long revision) {
        orders.delete(identity.require(authorization), id, revision);
    }

    @PostMapping("/{id}/return")
    public Visit returnForCorrection(@RequestHeader("Authorization") String authorization, @PathVariable long id,
                                     @Valid @RequestBody Correction correction) {
        return orders.returnForCorrection(identity.require(authorization), id, correction);
    }

    @PutMapping("/{id}/photos/{hash}")
    public void upload(@RequestHeader("Authorization") String authorization, @PathVariable long id, @PathVariable String hash,
                       HttpServletRequest request) throws IOException, NoSuchAlgorithmException {
        orders.upload(identity.require(authorization), id, hash, request.getInputStream());
    }

    @GetMapping("/{id}/history")
    public List<Event> history(@RequestHeader("Authorization") String authorization, @PathVariable long id) {
        return orders.history(identity.require(authorization), id);
    }

    @GetMapping(value = "/{id}/photos/{hash}", produces = "application/octet-stream")
    public byte[] photo(@RequestHeader("Authorization") String authorization, @PathVariable long id, @PathVariable String hash) {
        return orders.photo(identity.require(authorization), id, hash);
    }
}
