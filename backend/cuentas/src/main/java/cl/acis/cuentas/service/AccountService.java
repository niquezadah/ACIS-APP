package cl.acis.cuentas.service;

import cl.acis.cuentas.dto.AccountDtos.Access;
import cl.acis.cuentas.dto.AccountDtos.Credentials;
import cl.acis.cuentas.dto.AccountDtos.Profile;
import cl.acis.cuentas.dto.AccountDtos.Registration;
import cl.acis.cuentas.dto.AccountDtos.Session;
import cl.acis.cuentas.repository.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class AccountService {
    private static final Set<String> ROLES = Set.of("Cliente", "Técnico", "Jefatura", "Administrador");
    private static final String BEARER = "Bearer ";
    private final AccountRepository accounts;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final SecureRandom random = new SecureRandom();

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public void bootstrap(String email, String password) {
        if (email != null && password != null && accounts.isEmpty()) {
            create(new Credentials(email, password, "Administración", ""), "Administrador");
        }
    }

    public Registration register(Credentials credentials) {
        return create(credentials, "Cliente");
    }

    @Transactional
    public Session login(Credentials credentials) {
        String address = email(credentials.email());
        var hash = accounts.passwordHash(address);
        if (credentials.password() == null || hash.isEmpty() || !passwords.matches(credentials.password(), hash.get())) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }
        Profile profile = accounts.profileByEmail(address);
        String token = secret();
        long now = System.currentTimeMillis();
        long expires = now + Duration.ofDays(7).toMillis();
        accounts.saveSession(digest(token), profile.id(), expires, now);
        return new Session(token, expires, profile);
    }

    public Profile me(String authorization) {
        if (!authorization.startsWith(BEARER)) throw new ResponseStatusException(UNAUTHORIZED);
        return accounts.activeSession(digest(authorization.substring(BEARER.length())), System.currentTimeMillis())
            .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
    }

    public Profile edit(String authorization, Credentials credentials) {
        String displayName = name(credentials.name());
        accounts.updateName(me(authorization).id(), displayName);
        return me(authorization);
    }

    @Transactional
    public Registration recover(Credentials credentials) {
        String address = email(credentials.email());
        String recovery = secret();
        if (credentials.recovery() == null || !accounts.replaceCredentials(
            address, digest(credentials.recovery().trim()), digest(recovery), passwords.encode(password(credentials.password()))
        )) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }
        accounts.deleteSessionsByEmail(address);
        return new Registration(recovery);
    }

    public void logout(String authorization) {
        me(authorization);
        accounts.deleteSession(digest(authorization.substring(BEARER.length())));
    }

    public List<Profile> users(String authorization) {
        admin(authorization);
        return accounts.list();
    }

    @Transactional
    public void access(String authorization, UUID id, Access access) {
        if (admin(authorization).id().equals(id) || access.role() == null || !ROLES.contains(access.role())) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        String scope = access.scope() == null ? "" : access.scope().trim();
        if (!scope.isEmpty()) {
            try {
                UUID.fromString(scope);
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(BAD_REQUEST);
            }
        }
        if (!accounts.updateAccess(id, access.role(), scope)) throw new ResponseStatusException(NOT_FOUND);
        accounts.deleteSessions(id);
    }

    private Registration create(Credentials credentials, String role) {
        String recovery = secret();
        try {
            accounts.insert(UUID.randomUUID(), email(credentials.email()), name(credentials.name()),
                passwords.encode(password(credentials.password())), digest(recovery), role);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT);
        }
        return new Registration(recovery);
    }

    private Profile admin(String authorization) {
        Profile profile = me(authorization);
        if (!profile.role().equals("Administrador")) throw new ResponseStatusException(FORBIDDEN);
        return profile;
    }

    private String secret() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String email(String value) {
        if (value == null || value.length() > 254 || !value.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String name(String value) {
        if (value == null || value.trim().length() < 2 || value.trim().length() > 120) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        return value.trim();
    }

    private static String password(String value) {
        if (value == null || value.length() < 10 || value.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        return value;
    }
}
