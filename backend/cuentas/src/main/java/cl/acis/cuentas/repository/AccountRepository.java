package cl.acis.cuentas.repository;

import cl.acis.cuentas.dto.AccountDtos.Profile;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    private final JdbcTemplate db;

    public AccountRepository(JdbcTemplate db) {
        this.db = db;
    }

    public boolean isEmpty() {
        return db.queryForObject("select count(*) from accounts", Integer.class) == 0;
    }

    public void insert(UUID id, String email, String name, String passwordHash, String recoveryHash, String role) {
        db.update("""
            insert into accounts(id,email,display_name,password_hash,recovery_hash,role)
            values(?,?,?,?,?,?)
            """, id, email, name, passwordHash, recoveryHash, role);
    }

    public Optional<String> passwordHash(String email) {
        return db.queryForList("select password_hash from accounts where email=?", String.class, email)
            .stream().findFirst();
    }

    public Profile profileByEmail(String email) {
        return db.queryForObject("select * from accounts where email=?", this::profile, email);
    }

    public Optional<Profile> activeSession(String digest, long now) {
        return db.query("""
            select a.* from accounts a join sessions s on s.account_id=a.id
            where s.digest=? and s.expires_at>?
            """, this::profile, digest, now).stream().findFirst();
    }

    public void saveSession(String digest, UUID accountId, long expires, long now) {
        db.update("delete from sessions where expires_at<=?", now);
        db.update("insert into sessions values(?,?,?)", digest, accountId, expires);
    }

    public void deleteSession(String digest) {
        db.update("delete from sessions where digest=?", digest);
    }

    public void deleteSessions(UUID accountId) {
        db.update("delete from sessions where account_id=?", accountId);
    }

    public void deleteSessionsByEmail(String email) {
        db.update("delete from sessions where account_id=(select id from accounts where email=?)", email);
    }

    public void updateName(UUID id, String name) {
        db.update("update accounts set display_name=? where id=?", name, id);
    }

    public boolean replaceCredentials(String email, String oldRecoveryHash, String newRecoveryHash, String passwordHash) {
        return db.update("""
            update accounts set recovery_hash=?,password_hash=? where email=? and recovery_hash=?
            """, newRecoveryHash, passwordHash, email, oldRecoveryHash) == 1;
    }

    public boolean updateAccess(UUID id, String role, String scope) {
        return db.update("update accounts set role=?,scope=? where id=?", role, scope, id) == 1;
    }

    public List<Profile> list() {
        return db.query("select * from accounts order by email", this::profile);
    }

    private Profile profile(ResultSet row, int index) throws SQLException {
        return new Profile(row.getObject("id", UUID.class), row.getString("email"),
            row.getString("display_name"), row.getString("role"), row.getString("scope"));
    }
}
