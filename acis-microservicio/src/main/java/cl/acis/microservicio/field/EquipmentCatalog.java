package cl.acis.microservicio.field;

import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/field/equipment")
public class EquipmentCatalog {
    public record Equipment(UUID id,UUID site,String name,String location,boolean active,long lastService) {}
    private final Identity identity;
    private final FieldCatalog catalog;
    private final JdbcTemplate db;
    EquipmentCatalog(Identity identity,FieldCatalog catalog,JdbcTemplate db) {this.identity=identity;this.catalog=catalog;this.db=db;}
    @GetMapping public List<Equipment> list(@RequestHeader("Authorization") String h,@RequestParam UUID site){
        if(!identity.require(h).manager()) throw new ResponseStatusException(FORBIDDEN);
        return db.query("""
            select e.*, (select max(o.departure) from ordenes o join assignments a on a.order_id=o.id
            where a.site=e.site and o.stage='CLOSED'
              and exists (select 1 from equipment_names n where n.equipment_id=e.id and n.name=o.equipment)) last_service
            from equipment e where e.site=? order by e.name
            """,(r,n)->new Equipment(r.getObject("id",UUID.class),r.getObject("site",UUID.class),r.getString("name"),r.getString("location"),r.getBoolean("active"),r.getLong("last_service")),site);
    }
    @PutMapping("/{id}") @Transactional public void save(@RequestHeader("Authorization") String h,@PathVariable UUID id,@RequestBody Equipment e){
        if(!identity.require(h).manager()) throw new ResponseStatusException(FORBIDDEN);
        if(!id.equals(e.id())) throw new ResponseStatusException(BAD_REQUEST);
        catalog.active(e.site(),"sites");
        if(e.name()==null || e.name().isBlank() || e.name().length()>140 || e.location()==null || e.location().isBlank() || e.location().length()>180) throw new ResponseStatusException(BAD_REQUEST);
        try{
            String previous=db.query("select name from equipment where id=? and site=?",rs->rs.next()?rs.getString(1):null,id,e.site());
            int updated=db.update("update equipment set name=?,location=?,active=? where id=? and site=?",e.name().trim(),e.location().trim(),e.active(),id,e.site());
            if(updated>0) {
                if(previous!=null) rememberName(id,previous);
                rememberName(id,e.name().trim());
            } else if(db.queryForObject("select count(*) from equipment where id=?",Integer.class,id)>0) {
                throw new ResponseStatusException(CONFLICT);
            } else {
                db.update("insert into equipment values(?,?,?,?,?)",id,e.site(),e.name().trim(),e.location().trim(),e.active());
                rememberName(id,e.name().trim());
            }
        } catch(DuplicateKeyException x){throw new ResponseStatusException(CONFLICT);}
    }
    private void rememberName(UUID id,String name) {
        db.update("insert into equipment_names(equipment_id,name) select ?,? where not exists (select 1 from equipment_names where equipment_id=? and name=?)",id,name,id,name);
    }
}
