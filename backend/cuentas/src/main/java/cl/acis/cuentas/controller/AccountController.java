package cl.acis.cuentas.controller;

import cl.acis.cuentas.dto.AccountDtos.Access;
import cl.acis.cuentas.dto.AccountDtos.Credentials;
import cl.acis.cuentas.dto.AccountDtos.Profile;
import cl.acis.cuentas.dto.AccountDtos.Registration;
import cl.acis.cuentas.dto.AccountDtos.Session;
import cl.acis.cuentas.service.AccountService;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/accounts")
public class AccountController {
    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/register")
    public Registration register(@RequestBody Credentials credentials) {
        return accounts.register(credentials);
    }

    @PostMapping("/login")
    public Session login(@RequestBody Credentials credentials) {
        return accounts.login(credentials);
    }

    @GetMapping("/me")
    public Profile me(@RequestHeader("Authorization") String authorization) {
        return accounts.me(authorization);
    }

    @PatchMapping("/me")
    public Profile edit(@RequestHeader("Authorization") String authorization, @RequestBody Credentials credentials) {
        return accounts.edit(authorization, credentials);
    }

    @PostMapping("/recover")
    public Registration recover(@RequestBody Credentials credentials) {
        return accounts.recover(credentials);
    }

    @PostMapping("/logout")
    public void logout(@RequestHeader("Authorization") String authorization) {
        accounts.logout(authorization);
    }

    @GetMapping
    public List<Profile> users(@RequestHeader("Authorization") String authorization) {
        return accounts.users(authorization);
    }

    @PutMapping("/{id}/access")
    public void access(@RequestHeader("Authorization") String authorization, @PathVariable UUID id, @RequestBody Access access) {
        accounts.access(authorization, id, access);
    }
}
