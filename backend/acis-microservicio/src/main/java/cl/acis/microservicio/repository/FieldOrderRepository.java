package cl.acis.microservicio.repository;

import cl.acis.microservicio.dto.FieldDtos.Event;
import cl.acis.microservicio.dto.FieldDtos.Plan;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FieldOrderRepository {
    public record Assignment(long id, Plan plan, long revision, long created, String correctionReason) {}

    private final JdbcTemplate db;

    public FieldOrderRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<Assignment> find(long id, boolean lock) {
        return db.query("select * from assignments where order_id=?" + (lock ? " for update" : ""),
            this::assignment, id).stream().findFirst();
    }

    public List<Assignment> list() {
        return db.query("select * from assignments order by order_id desc", this::assignment);
    }

    public void insert(long id, Plan plan, long created) {
        db.update("""
            insert into assignments(order_id,technician,site,revision,scheduled,latitude,longitude,sla_hours,created_at)
            values(?,?,?,?,?,?,?,?,?)
            """, id, plan.technician(), plan.site(),
            1, plan.scheduled(), plan.latitude(), plan.longitude(), plan.slaHours(), created);
    }

    public void update(long id, Plan plan, String correctionReason) {
        db.update("""
            update assignments set technician=?,site=?,scheduled=?,latitude=?,longitude=?,sla_hours=?,
              revision=revision+1,correction_reason=? where order_id=?
            """, plan.technician(), plan.site(), plan.scheduled(), plan.latitude(), plan.longitude(),
            plan.slaHours(), correctionReason, id);
    }

    public void delete(long id) {
        db.update("delete from assignments where order_id=?", id);
    }

    public List<String> photos(long id) {
        return db.queryForList("select digest from order_photos where order_id=? order by position_no", String.class, id);
    }

    public void replacePhotos(long id, List<String> digests) {
        db.update("delete from order_photos where order_id=?", id);
        int position = 0;
        for (String digest : digests) {
            db.update("insert into order_photos values(?,?,?)", id, position++, digest);
        }
    }

    public boolean hasPhoto(long id, String digest) {
        return db.queryForObject("select count(*) from photo_files where order_id=? and digest=?",
            Integer.class, id, digest) > 0;
    }

    public void savePhoto(long id, String digest, byte[] image) {
        db.update("insert into photo_files values(?,?,?)", id, digest, image);
    }

    public Optional<byte[]> photo(long id, String digest) {
        return db.query("""
            select f.image from photo_files f join order_photos p on p.order_id=f.order_id and p.digest=f.digest
            where p.order_id=? and p.digest=?
            """, (row, index) -> row.getBytes(1), id, digest).stream().findFirst();
    }

    public Optional<Long> orderForOperation(UUID operation, UUID accountId) {
        return db.queryForList("select order_id from changes where operation=? and account=?",
            Long.class, operation, accountId).stream().findFirst();
    }

    public void log(UUID operation, UUID accountId, long orderId, long revision, String action, long time, String name, String reason) {
        db.update("""
            insert into changes(operation,account,order_id,revision,action,recorded_at,actor_name,reason)
            values(?,?,?,?,?,?,?,?)
            """, operation, accountId, orderId, revision, action, time, name, reason);
    }

    public List<Event> history(long id) {
        return db.query("select actor_name,action,recorded_at,reason from changes where order_id=? order by revision",
            (row, index) -> new Event(row.getString(1), row.getString(2), row.getLong(3), row.getString(4)), id);
    }

    private Assignment assignment(ResultSet row, int index) throws SQLException {
        var plan = new Plan(row.getObject("site", UUID.class), row.getObject("technician", UUID.class),
            row.getString("scheduled"), row.getObject("latitude", Double.class),
            row.getObject("longitude", Double.class), row.getInt("sla_hours"));
        return new Assignment(row.getLong("order_id"), plan, row.getLong("revision"), row.getLong("created_at"),
            row.getString("correction_reason"));
    }
}
