package cl.acis.cuentas;

import cl.acis.cuentas.service.AccountService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CuentasApplication {
    public static void main(String[] args) {
        SpringApplication.run(CuentasApplication.class, args);
    }

    @Bean
    ApplicationRunner bootstrap(AccountService accounts) {
        return args -> accounts.bootstrap(System.getenv("ACIS_ADMIN_EMAIL"), System.getenv("ACIS_ADMIN_PASSWORD"));
    }
}
