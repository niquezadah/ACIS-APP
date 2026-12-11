package cl.acis.microservicio.service;

import cl.acis.microservicio.dto.FieldDtos.Event;
import cl.acis.microservicio.dto.FieldDtos.Correction;
import cl.acis.microservicio.dto.FieldDtos.Plan;
import cl.acis.microservicio.dto.FieldDtos.Visit;
import cl.acis.microservicio.dto.FieldDtos.Write;
import cl.acis.microservicio.dto.OrderRequest;
import cl.acis.microservicio.model.Stage;
import cl.acis.microservicio.repository.FieldOrderRepository;
import cl.acis.microservicio.repository.FieldOrderRepository.Assignment;
import cl.acis.microservicio.repository.WorkOrderRepository;
import cl.acis.microservicio.service.Identity.User;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.http.HttpStatus.*;

@Service
public class FieldOrderService {
    private static final int MAX_PHOTO_BYTES = 16 * 1024 * 1024;

    private final FieldOrderRepository fieldOrders;
    private final OrderService orders;
    private final WorkOrderRepository workOrders;
    private final FieldCatalogService catalog;
    private final ObjectMapper json;

    public FieldOrderService(FieldOrderRepository fieldOrders, OrderService orders,
                             WorkOrderRepository workOrders, FieldCatalogService catalog, ObjectMapper json) {
        this.fieldOrders = fieldOrders;
        this.orders = orders;
        this.workOrders = workOrders;
        this.catalog = catalog;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<Visit> list(User user) {
        return fieldOrders.list().stream()
            .filter(assignment -> user.sees(assignment.plan().technician(), assignment.plan().site()))
            .map(this::visit)
            .toList();
    }

    @Transactional
    public Visit create(User user, Write write) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        var prior = fieldOrders.orderForOperation(write.operation(), user.id());
        if (prior.isPresent()) return visit(access(user, prior.get(), false));

        Plan plan = write.plan();
        OrderRequest order = write.order();
        select(plan, order);
        if (write.revision() != 0 || !write.photos().isEmpty() || order.getArrival() != 0 || order.getDeparture() != 0) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        long id = orders.create(order).id();
        fieldOrders.insert(id, plan, System.currentTimeMillis());
        log(write.operation(), user, id, 1, "Creación");
        return visit(access(user, id, false));
    }

    @Transactional
    public Visit update(User user, long id, Write write) {
        Assignment current = access(user, id, true);
        var prior = fieldOrders.orderForOperation(write.operation(), user.id());
        if (prior.isPresent() && prior.get() == id) return visit(current);
        if (current.revision() != write.revision()) throw new ResponseStatusException(CONFLICT);

        Visit old = visit(current);
        checkUpdate(user.role(), old, write);
        if (current.correctionReason() != null) write.order().setDeparture(old.order().departure());
        if (write.photos().size() != write.order().getEvidenceCount()) throw new ResponseStatusException(BAD_REQUEST);
        for (String digest : write.photos()) {
            if (!fieldOrders.hasPhoto(id, digest)) throw new ResponseStatusException(BAD_REQUEST);
        }
        Plan plan = write.plan();
        if (user.manager() && old.order().stage() == Stage.ASSIGNED) select(plan, write.order());
        orders.update(id, write.order());
        boolean resubmitted = current.correctionReason() != null && write.order().getStage() == Stage.DONE;
        fieldOrders.update(id, plan, resubmitted ? null : current.correctionReason());
        fieldOrders.replacePhotos(id, write.photos());
        log(write.operation(), user, id, current.revision() + 1,
            resubmitted ? "Reenvío a revisión" : write.order().getStage().name());
        return visit(access(user, id, false));
    }

    @Transactional
    public Visit returnForCorrection(User user, long id, Correction correction) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        Assignment current = access(user, id, true);
        if (current.revision() != correction.revision() || orders.findById(id).stage() != Stage.DONE) {
            throw new ResponseStatusException(CONFLICT);
        }
        String reason = correction.reason().strip();
        if (reason.isEmpty()) throw new ResponseStatusException(BAD_REQUEST);
        orders.reopenForCorrection(id);
        fieldOrders.update(id, current.plan(), reason);
        fieldOrders.log(UUID.randomUUID(), user.id(), id, current.revision() + 1,
            "Devolución para corregir", System.currentTimeMillis(), user.name(), reason);
        return visit(access(user, id, false));
    }

    @Transactional
    public void delete(User user, long id, long revision) {
        if (!user.manager()) throw new ResponseStatusException(FORBIDDEN);
        if (access(user, id, true).revision() != revision) throw new ResponseStatusException(CONFLICT);
        fieldOrders.delete(id);
        workOrders.deleteById(id);
        log(UUID.randomUUID(), user, id, revision + 1, "Eliminación");
    }

    @Transactional
    public void upload(User user, long id, String hash, InputStream photo) throws IOException, NoSuchAlgorithmException {
        access(user, id, true);
        if (!"Técnico".equals(user.role())) throw new ResponseStatusException(FORBIDDEN);
        if (fieldOrders.hasPhoto(id, hash)) return;
        if (orders.findById(id).stage() != Stage.ACTIVE) throw new ResponseStatusException(FORBIDDEN);

        byte[] data = photo.readNBytes(MAX_PHOTO_BYTES + 1);
        if (data.length == 0 || data.length > MAX_PHOTO_BYTES ||
            !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)).equals(hash)
        ) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        if (!fieldOrders.hasPhoto(id, hash)) fieldOrders.savePhoto(id, hash, data);
    }

    public List<Event> history(User user, long id) {
        access(user, id, false);
        return fieldOrders.history(id);
    }

    public byte[] photo(User user, long id, String hash) {
        access(user, id, false);
        return fieldOrders.photo(id, hash).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private Assignment access(User user, long id, boolean lock) {
        return fieldOrders.find(id, lock)
            .filter(assignment -> user.sees(assignment.plan().technician(), assignment.plan().site()))
            .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private Visit visit(Assignment assignment) {
        return new Visit(orders.findById(assignment.id()), assignment.plan(), assignment.revision(),
            assignment.created(), fieldOrders.photos(assignment.id()), assignment.correctionReason());
    }

    private void log(UUID operation, User user, long id, long revision, String action) {
        fieldOrders.log(operation, user.id(), id, revision, action, System.currentTimeMillis(), user.name(), null);
    }

    private void select(Plan plan, OrderRequest order) {
        try {
            LocalDate.parse(plan.scheduled());
        } catch (RuntimeException e) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        if (plan.slaHours() < 1 || plan.slaHours() > 8760 ||
            (plan.latitude() == null) != (plan.longitude() == null) ||
            (plan.latitude() != null && (Math.abs(plan.latitude()) > 90 || Math.abs(plan.longitude()) > 180))
        ) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        var site = catalog.active(plan.site(), "sites");
        var technician = catalog.active(plan.technician(), "technicians");
        if (!catalog.activeEquipment(plan.site(), order.getEquipment().trim())) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        order.setSite(site.name());
        order.setAddress(site.address());
        order.setTechnician(technician.name());
    }

    private void checkUpdate(String role, Visit old, Write write) {
        var before = json.valueToTree(old.order());
        var after = json.valueToTree(write.order());
        Stage stage = old.order().stage();
        Stage next = write.order().getStage();
        Set<String> fields;
        if ("Técnico".equals(role) && (stage == Stage.ASSIGNED || stage == Stage.ACCEPTED || stage == Stage.ACTIVE)) {
            fields = switch (stage) {
                case ASSIGNED -> Set.of("stage");
                case ACCEPTED -> Set.of("stage", "arrival");
                default -> Set.of("stage", "diagnosis", "work", "materials", "location", "departure", "evidenceCount");
            };
            if ((next == Stage.ACTIVE && write.order().getArrival() <= 0) ||
                (next == Stage.DONE && write.order().getDeparture() < write.order().getArrival())) {
                throw new ResponseStatusException(BAD_REQUEST);
            }
        } else if ("Cliente".equals(role) && stage == Stage.DONE && next == stage &&
            !old.order().customerConfirmed() && write.order().isCustomerConfirmed()) {
            fields = Set.of("customer", "feedback", "customerConfirmed");
        } else if ("Jefatura".equals(role) && stage == Stage.DONE && next == Stage.CLOSED) {
            fields = Set.of("stage");
        } else if ("Jefatura".equals(role) && stage == Stage.ASSIGNED && next == stage) {
            fields = Set.of("technician", "site", "address", "priority", "type", "problem", "equipment");
        } else {
            throw new ResponseStatusException(FORBIDDEN);
        }
        for (String key : before.propertyNames()) {
            if (!key.equals("id") && !fields.contains(key) && !Objects.equals(before.get(key), after.get(key))) {
                throw new ResponseStatusException(FORBIDDEN);
            }
        }
        if (!("Jefatura".equals(role) && stage == Stage.ASSIGNED) && !old.plan().equals(write.plan())) {
            throw new ResponseStatusException(FORBIDDEN);
        }
        if (!("Técnico".equals(role) && stage == Stage.ACTIVE) && !old.photos().equals(write.photos())) {
            throw new ResponseStatusException(FORBIDDEN);
        }
    }
}
