# SETI Flight Control — Mars & Deep Space Probe Mission Control Center

Central de controle de missões e telemetria para sondas em Marte e no espaço profundo, construída com **Java 21**, **Spring Boot 3**, **RabbitMQ**, **Redis**, **PostgreSQL** e **WebSockets**.

O sistema simula os desafios reais da comunicação interplanetária assíncrona: **alta latência**, **perda temporária de sinal (sondas offline)**, **mensagens duplicadas** e **telemetria entregue fora de ordem**.

---

## 1. Visão Geral do Domínio

Cada sonda espacial monitorada pela central possui:
- **Identificador único e localização espacial** (coordenadas planetárias / trajetória orbital).
- **Nível de bateria** e consumo energético por operação.
- **Sensores científicos e de navegação** (temperatura, radiação, espectrômetro, velocidade, altitude).
- **Estado operacional** (`NOMINAL`, `LOW_POWER`, `OFFLINE`, `EXECUTING_COMMAND`, `SAFE_MODE`).
- **Fila de comandos assíncronos** (enfileirados quando a sonda está sem janela de comunicação).
- **Histórico auditável de comunicação e eventos da missão**.

---

## 2. Arquitetura do Sistema (Clean Architecture & SOLID)

O código está organizado em **Clean Architecture**, garantindo que a regra de negócio das sondas e missões seja 100% independente de frameworks e bancos de dados. As dependências apontam estritamente para dentro (`presentation` / `infrastructure` -> `application` -> `domain`):

```text
src/main/java/com/seti/flightcontrol/
├── domain/          # Entidades puras, Value Objects, Máquina de Estados e Interfaces (Portas)
│   ├── exception/   # DomainValidationException, InvalidProbeStateTransitionException
│   └── model/       # Probe (Aggregate Root), ProbeCommand, TelemetryPacket, SpatialCoordinates, SensorReading
├── application/     # Casos de Uso (Envio de Comandos, Reconciliação de Telemetria, Idempotência)
├── infrastructure/  # Adaptadores: PostgreSQL (JPA/Flyway), Redis, RabbitMQ e Configurações Spring
└── presentation/    # Controladores REST, Canais WebSocket em Tempo Real e Painel Flight Control
```

### Regras de Negócio da Camada `domain`
- **`Probe` (Aggregate Root):** encapsula o estado operacional da sonda, a fila de comandos (`commandQueue`), o histórico auditável (`communicationHistory`) e a janela deslizante de pacotes processados (`MAX_TRACKED_PACKET_IDS = 1000`).
- **Reconciliação de Telemetria (`applyTelemetry`):**
  - `APPLIED_IN_ORDER`: pacote com `sequenceNumber > lastTelemetrySequence` atualiza coordenadas, sensores, bateria e estado ao vivo.
  - `RECORDED_OUT_OF_ORDER_STALE`: pacote atrasado (`sequenceNumber <= lastTelemetrySequence`) é preservado no histórico com `outOfOrder = true` sem regredir o estado atual da sonda.
  - `IGNORED_DUPLICATE`: pacote com `packetId` já processado é descartado sem efeitos colaterais e registrado no histórico com `duplicate = true`.
- **Proteção Energética Automática:**
  - Bateria `<= 20%` transiciona automaticamente a sonda para `LOW_POWER`.
  - Bateria `<= 5%` aciona imediatamente o `SAFE_MODE`, bloqueando comandos de alto consumo até que `RECHARGE_SOLAR_ARRAYS` seja executado.

---

## 3. Stack Tecnológica e Papel de Cada Componente

| Tecnologia | Papel na Arquitetura |
| :--- | :--- |
| **Java 21 + Spring Boot 3.4** | Núcleo de gerenciamento de missões, injeção de dependência e orquestração de casos de uso. |
| **Spring WebSocket** | Transmissão em tempo real da telemetria consolidada para o painel *Flight Control*. |
| **RabbitMQ** | Filas assíncronas de comandos para as sondas, filas de telemetria, retentativas e *Dead Letter Queues (DLQ)*. |
| **PostgreSQL + Flyway** | Persistência relacional durável de missões, cadastro de sondas e histórico completo de comunicação. |
| **Redis** | Armazenamento rápido do estado operacional atual das sondas e chaves de **idempotência** (`TTL`) para descarte de pacotes duplicados. |
| **Docker & Docker Compose** | Provisionamento da infraestrutura local e build multi-stage pronto para produção (usuário não-root e healthchecks). |

---

## 4. Desafios Técnicos Endereçados

1. **Idempotência e Mensagens Duplicadas:** Retransmissões de sinal espacial podem entregar o mesmo pacote duas vezes. O sistema utiliza chaves de idempotência atômicas no Redis e restrições únicas no banco para processar cada comando/telemetria exatamente uma vez.
2. **Ordenação de Eventos Fora de Ordem:** Pacotes de telemetria emitidos pela sonda no instante $T_2$ podem chegar à Terra antes do pacote $T_1$. O sistema compara o timestamp/sequência da sonda antes de sobrescrever o estado operacional atual, registrando pacotes antigos apenas no histórico sem regredir o estado ao vivo.
3. **Sondas Offline e Retentativas:** Comandos enviados para sondas temporariamente sem sinal aguardam em fila com política de *backoff* e retentativa até que a janela de comunicação seja restabelecida.

---

## 5. Como Executar o Projeto

### Pré-requisitos
- **Java 21+** instalado (`java -version`).
- **Docker** e **Docker Compose** instalados (`docker --version`).

### Passo 1: Subir a infraestrutura (PostgreSQL, Redis e RabbitMQ)
```bash
docker compose up -d postgres redis rabbitmq
```
- **PostgreSQL:** `localhost:5432`
- **Redis:** `localhost:6379`
- **RabbitMQ AMQP:** `localhost:5672`
- **RabbitMQ Management UI:** `http://localhost:15672`

### Passo 2: Rodar os testes automatizados
```bash
./mvnw test
```
*(No Windows PowerShell: `.\mvnw.cmd test`)*

### Passo 3: Iniciar a aplicação Spring Boot
```bash
./mvnw spring-boot:run
```
- **Healthcheck da Aplicação:** `http://localhost:8080/actuator/health`

### Opcional: Rodar toda a stack (Infra + App) em Containers de Produção
```bash
docker compose --profile full up --build -d
```
