package cl.acis.microservicio.repository;

import cl.acis.microservicio.dto.FieldDtos.CatalogEntry;
import cl.acis.microservicio.dto.FieldDtos.Equipment;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FieldCatalogRepository {
    private final JdbcTemplate db;

    public FieldCatalogRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<CatalogEntry> active(UUID id, String kind) {
        return db.query("select * from catalog_entries where id=? and kind=? and active=true",
            this::entry, id, kind).stream().findFirst();
    }

    public List<CatalogEntry> list() {
        return db.query("select * from catalog_entries order by name", this::entry);
    }

    public void save(CatalogEntry entry, String key) {
        int updated = db.update("""
            update catalog_entries set name=?,address=?,client=?,email=?,active=?,business_key=?
            where id=? and kind=?
            """, entry.name(), entry.address(), entry.client(), entry.email(), entry.active(), key, entry.id(), entry.kind());
        if (updated == 0) {
            db.update("""
                insert into catalog_entries(id,kind,name,address,client,email,active,business_key)
                values(?,?,?,?,?,?,?,?)
                """, entry.id(), entry.kind(), entry.name(), entry.address(), entry.client(), entry.email(), entry.active(), key);
        }
    }

    public boolean activeEquipment(UUID site, String name) {
        return db.queryForObject("select count(*) from equipment where site=? and name=? and active=true",
            Integer.class, site, name) > 0;
    }

    public List<Equipment> equipment(UUID site) {
        return db.query("""
            select e.*, (select max(o.departure) from ordenes o join assignments a on a.order_id=o.id
            where a.site=e.site and o.equipment=e.name and o.stage='CLOSED') last_service
            from equipment e where e.site=? order by e.name
            """, (row, index) -> new Equipment(row.getObject("id", UUID.class), row.getObject("site", UUID.class),
            row.getString("name"), row.getString("location"), row.getBoolean("active"), row.getLong("last_service")), site);
    }

    public void saveEquipment(Equipment equipment) {
        int updated = db.update("update equipment set location=?,active=? where id=? and site=? and name=?",
            equipment.location(), equipment.active(), equipment.id(), equipment.site(), equipment.name());
        if (updated == 0) {
            db.update("insert into equipment values(?,?,?,?,?)", equipment.id(), equipment.site(), equipment.name(),
                equipment.location(), equipment.active());
        }
    }

    private CatalogEntry entry(ResultSet row, int index) throws SQLException {
        return new CatalogEntry(row.getObject("id", UUID.class), row.getString("kind"), row.getString("name"),
            row.getString("address"), row.getString("client"), row.getString("email"), row.getBoolean("active"));
    }
}
