package cl.acis.cuentas.dto;

import java.util.UUID;

public final class AccountDtos {
    private AccountDtos() {}

    public record Profile(UUID id, String email, String name, String role, String scope) {}
    public record Credentials(String email, String password, String name, String recovery) {}
    public record Access(String role, String scope) {}
    public record Registration(String recovery) {}
    public record Session(String token, long expires, Profile profile) {}
}
