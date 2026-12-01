package com.seti.flightcontrol;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SetiFlightControlApplicationTests {

    @Test
    @DisplayName("Deve carregar o contexto da aplicação Seti Flight Control com sucesso")
    void shouldLoadApplicationContext() {
        // Verifica se a configuração base do Spring Boot inicializa sem erros
    }
}
