# Plano de ImplementaÃ§Ã£o â€” Backend IA Serasa (Java)

## Contexto

RepositÃ³rio atual: apenas [`Serasa---Desafio-T-cnico/ENUNCIADO.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\ENUNCIADO.md). Projeto **greenfield**.

**Stack escolhida:**
- Java 21, Maven, Spring Boot 3.3+
- Spring Web, Spring Data JPA, Validation, Spring Security (extras)
- PostgreSQL 16
- Testcontainers + JUnit 5 + Mockito para testes de integraÃ§Ã£o
- OpenAPI/SpringDoc para documentaÃ§Ã£o da API
- Flyway para migrations

**Artefato do plano:** apÃ³s aprovaÃ§Ã£o, este conteÃºdo serÃ¡ gravado em [`Serasa---Desafio-T-cnico/PLANO_IMPLEMENTACAO.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\PLANO_IMPLEMENTACAO.md).

---

## Arquitetura proposta

```mermaid
flowchart TB
    subgraph devices [Dispositivos]
        ESP32[ESP32_Balanca]
    end

    subgraph api [Spring_Boot_API]
        IngestCtrl[WeighingIngestController]
        AuthFilter[ScaleAuthFilter]
        StabEngine[WeightStabilizationEngine]
        CostSvc[CostAndMarginService]
        ReportCtrl[ReportController]
        CrudCtrl[CadastroControllers]
    end

    subgraph data [Persistencia]
        PG[(PostgreSQL)]
        StateCache[Estado_em_memoria_por_balanca]
    end

    ESP32 -->|POST_fire_and_forget| AuthFilter
    AuthFilter --> IngestCtrl
    IngestCtrl --> StabEngine
    StabEngine --> StateCache
    StabEngine -->|peso_estabilizado| CostSvc
    CostSvc --> PG
    CrudCtrl --> PG
    ReportCtrl --> PG
```

**PrincÃ­pios:**
- Endpoint de ingestÃ£o responde **202 Accepted** em &lt;50ms (fire-and-forget do ESP32).
- Estado de estabilizaÃ§Ã£o fica **em memÃ³ria por balanÃ§a** (`ConcurrentHashMap`), pois leituras chegam a cada 100ms e nÃ£o precisam ser todas persistidas.
- Apenas **1 pesagem estabilizada por sessÃ£o** (placa + balanÃ§a) Ã© gravada; sessÃ£o encerra quando peso cai abaixo do limiar de "balanÃ§a vazia".

---

## Estrutura de pacotes Maven

```
serasa-grain-backend/
â”œâ”€â”€ pom.xml
â”œâ”€â”€ docker-compose.yml          # PostgreSQL local
â”œâ”€â”€ src/main/java/com/serasa/grain/
â”‚   â”œâ”€â”€ GrainBackendApplication.java
â”‚   â”œâ”€â”€ config/                 # Security, OpenAPI, Async
â”‚   â”œâ”€â”€ domain/                 # Entidades JPA + enums
â”‚   â”œâ”€â”€ repository/             # Spring Data repositories
â”‚   â”œâ”€â”€ dto/                    # Request/Response records
â”‚   â”œâ”€â”€ service/                # Regras de negÃ³cio
â”‚   â”‚   â”œâ”€â”€ stabilization/      # Motor de estabilizaÃ§Ã£o
â”‚   â”‚   â””â”€â”€ report/             # AgregaÃ§Ãµes
â”‚   â”œâ”€â”€ controller/             # REST endpoints
â”‚   â”œâ”€â”€ security/               # Auth de balanÃ§as
â”‚   â””â”€â”€ exception/              # Handler global
â”œâ”€â”€ src/main/resources/
â”‚   â”œâ”€â”€ application.yml
â”‚   â””â”€â”€ db/migration/           # Flyway V1..Vn
â””â”€â”€ src/test/java/...           # Testes unitÃ¡rios e integraÃ§Ã£o
```

---

## Etapa 0 â€” Bootstrap do projeto

### O que fazer
1. Gerar projeto Spring Boot via [start.spring.io](https://start.spring.io) ou `pom.xml` manual com dependÃªncias: `spring-boot-starter-web`, `data-jpa`, `validation`, `security`, `postgresql`, `flyway-core`, `springdoc-openapi`, `lombok` (opcional).
2. Criar `docker-compose.yml` com PostgreSQL (`POSTGRES_DB=grain_db`, porta 5432).
3. Configurar `application.yml` com datasource, JPA (`ddl-auto: validate`), Flyway habilitado.
4. Criar `GlobalExceptionHandler` retornando `ProblemDetail` (RFC 7807).
5. Criar [`PROMPTS_IA.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\PROMPTS_IA.md) para documentar prompts usados na construÃ§Ã£o (requisito obrigatÃ³rio do enunciado).

### Testes
| Tipo | O que validar |
|------|---------------|
| `@SpringBootTest` | Contexto sobe sem erros com Testcontainers PostgreSQL |
| Smoke test | `GET /actuator/health` retorna 200 |

---

## Etapa 1 â€” Modelo de domÃ­nio e cadastros (Requisito 1)

### Entidades e relacionamentos

```mermaid
erDiagram
    Branch ||--o{ Scale : possui
    Branch ||--o{ DockStock : estoque
    GrainType ||--o{ DockStock : tipo
    GrainType ||--o{ TransportTransaction : tipo
    Truck ||--o{ TransportTransaction : realiza
    Scale ||--o{ WeighingRecord : registra
    TransportTransaction ||--o| WeighingRecord : finaliza
```

| Entidade | Campos principais | ObservaÃ§Ãµes |
|----------|-------------------|-------------|
| `Branch` (Filial) | id, name, city, state | Raiz organizacional |
| `GrainType` | id, name, purchasePricePerTon (BigDecimal) | PreÃ§o de compra/tonelada |
| `Truck` | id, plate (unique), tareWeightKg (BigDecimal) | Tara do cadastro |
| `Scale` | id, branchId, name, apiKeyHash, active | Auth por apiKey |
| `TransportTransaction` | id, truckId, grainTypeId, branchId, status (OPEN/COMPLETED), startedAt, completedAt | InÃ­cio na saÃ­da; fim na pesagem |
| `DockStock` | branchId, grainTypeId, quantityTons | Estoque na doca para cÃ¡lculo de margem |
| `WeighingRecord` | plate, grossWeightKg, tareKg, netWeightKg, weighedAt, scaleId, grainTypeId, loadCost, transportTransactionId | Persistido sÃ³ apÃ³s estabilizaÃ§Ã£o |

### Endpoints REST (CRUD)

| Recurso | MÃ©todo | Path |
|---------|--------|------|
| Filial | CRUD | `/api/v1/branches` |
| Tipo de grÃ£o | CRUD | `/api/v1/grain-types` |
| CaminhÃ£o | CRUD | `/api/v1/trucks` |
| BalanÃ§a | CRUD | `/api/v1/scales` (+ endpoint para gerar/rotacionar apiKey) |
| TransaÃ§Ã£o | POST/GET/PATCH | `/api/v1/transport-transactions` |
| Estoque doca | GET/PUT | `/api/v1/branches/{id}/dock-stock` |

**Regras de negÃ³cio nos services:**
- Placa Ãºnica e normalizada (uppercase, sem hÃ­fen).
- TransaÃ§Ã£o OPEN: caminhÃ£o nÃ£o pode ter outra transaÃ§Ã£o aberta.
- Ao criar transaÃ§Ã£o: status `OPEN`, `startedAt = now()`.
- BalanÃ§a deve pertencer Ã  mesma filial da transaÃ§Ã£o (validado na pesagem).

### ImplementaÃ§Ã£o
- Entidades JPA com `@Entity`, relacionamentos `@ManyToOne`.
- DTOs como Java `record` + `@Valid` nos controllers.
- Mappers simples (manual ou MapStruct).
- Flyway `V1__init_schema.sql` com constraints e Ã­ndices (`plate`, `scale_id`, `weighed_at`).

### Testes

| Camada | CenÃ¡rios |
|--------|----------|
| **UnitÃ¡rio** (`BranchServiceTest`) | Criar filial vÃ¡lida; rejeitar nome vazio |
| **UnitÃ¡rio** (`TransportTransactionServiceTest`) | Abrir transaÃ§Ã£o; impedir segunda transaÃ§Ã£o OPEN para mesma placa |
| **UnitÃ¡rio** (`TruckServiceTest`) | Tara obrigatÃ³ria e positiva |
| **IntegraÃ§Ã£o** (`BranchControllerIT`) | POST â†’ 201, GET â†’ 200, validaÃ§Ã£o â†’ 400 |
| **IntegraÃ§Ã£o** (`TransportTransactionControllerIT`) | Fluxo completo: criar caminhÃ£o â†’ grÃ£o â†’ filial â†’ abrir transaÃ§Ã£o |
| **Repository** | `findByPlateAndStatus(OPEN)` retorna transaÃ§Ã£o correta |

---

## Etapa 2 â€” RecepÃ§Ã£o dos dados das balanÃ§as (Requisito 2)

### Endpoint

```
POST /api/v1/weighings/ingest
Header: X-Scale-Api-Key: <token>
Body: { "id": "scale-01", "plate": "ABC1D23", "weight": "32500.5" }
Response: 202 Accepted (sem body ou com correlationId)
```

### ImplementaÃ§Ã£o
- `WeighingIngestController` valida JSON (`id`, `plate`, `weight` como String ou Number).
- Converter `weight` para `BigDecimal` com tratamento de locale.
- Delegar para `WeighingIngestService.ingest(scaleId, plate, weight, receivedAt)` de forma **assÃ­ncrona** (`@Async` ou `ExecutorService` dedicado por balanÃ§a).
- **ConcorrÃªncia:** pool de threads + `ConcurrentHashMap<String, ScaleStabilizationState>` keyed por `scaleId`.
- Resposta imediata 202; erros de validaÃ§Ã£o sÃ­ncronos â†’ 400; balanÃ§a nÃ£o autorizada â†’ 401.

### Testes

| Tipo | CenÃ¡rios |
|------|----------|
| **UnitÃ¡rio** | Payload invÃ¡lido (peso negativo, placa vazia, id ausente) |
| **IntegraÃ§Ã£o** | POST vÃ¡lido retorna 202 em &lt;100ms |
| **ConcorrÃªncia** | 100 requisiÃ§Ãµes paralelas de 3 balanÃ§as distintas sem perda/exception (`@RepeatedTest` + `ExecutorService`) |
| **Carga (opcional)** | Gatling/JMeter: 10 balanÃ§as Ã— 10 req/s por 30s |

---

## Etapa 3 â€” EstabilizaÃ§Ã£o e persistÃªncia (Requisito 3)

### EstratÃ©gia de estabilizaÃ§Ã£o (documentar em [`docs/ESTABILIZACAO.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\docs\ESTABILIZACAO.md))

**Algoritmo: janela deslizante com desvio mÃ¡ximo**

ParÃ¢metros configurÃ¡veis (`application.yml`):
```yaml
stabilization:
  window-size: 10          # 10 leituras = 1 segundo (100ms cada)
  max-deviation-kg: 5.0    # max - min na janela
  stable-windows-required: 3  # 3 janelas consecutivas estÃ¡veis = 3 segundos
  empty-scale-threshold-kg: 500.0  # abaixo disso = caminhÃ£o saiu
```

**Fluxo por balanÃ§a (`WeightStabilizationEngine`):**

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Collecting: peso_acima_limiar
    Collecting --> Collecting: nova_leitura
    Collecting --> StablePending: janela_estavel
    StablePending --> Collecting: janela_instavel
    StablePending --> Persisted: N_janelas_estaveis
    Persisted --> Idle: peso_abaixo_limiar
```

1. Adicionar leitura Ã  fila circular de tamanho `window-size`.
2. Se `max(window) - min(window) <= max-deviation-kg` â†’ janela estÃ¡vel; incrementar contador.
3. Se contador >= `stable-windows-required` â†’ **peso estabilizado** = mediana da Ãºltima janela.
4. Buscar transaÃ§Ã£o OPEN pela placa; validar filial da balanÃ§a.
5. Calcular: `netWeight = gross - truck.tare`; `cost = (netWeight/1000) * purchasePricePerTon`.
6. Persistir `WeighingRecord`; completar transaÃ§Ã£o (`COMPLETED`, `completedAt`).
7. Atualizar `DockStock` (+quantidade em toneladas).
8. Resetar estado da balanÃ§a quando peso &lt; `empty-scale-threshold-kg`.

**Por que mediana?** Robusta a outliers pontuais nas oscilaÃ§Ãµes.

### ServiÃ§o de custo e margem (`CostAndMarginService`)

- **Custo da carga:** `(netWeightKg / 1000) * purchasePricePerTon`.
- **Margem de venda (para relatÃ³rios):** inversamente proporcional ao estoque na doca.

```
ratio = min(stockTons / referenceMaxTons, 1.0)
margin = MAX_MARGIN - ratio * (MAX_MARGIN - MIN_MARGIN)
// MAX_MARGIN = 20%, MIN_MARGIN = 5%
salePricePerTon = purchasePrice * (1 + margin)
```

`referenceMaxTons` = maior estoque entre todos os tipos na filial (ou valor configurÃ¡vel).

### Testes

| Tipo | CenÃ¡rios |
|------|----------|
| **UnitÃ¡rio** (`WeightStabilizationEngineTest`) | SÃ©rie oscilante Â±20kg â†’ nÃ£o persiste; sÃ©rie estÃ¡vel Â±2kg por 3s â†’ persiste |
| **UnitÃ¡rio** | Outlier isolado na janela nÃ£o impede estabilizaÃ§Ã£o (mediana) |
| **UnitÃ¡rio** | ApÃ³s persistir, novas leituras estÃ¡veis nÃ£o duplicam registro na mesma sessÃ£o |
| **UnitÃ¡rio** | Peso cai abaixo do limiar â†’ estado reseta para nova sessÃ£o |
| **UnitÃ¡rio** (`CostAndMarginServiceTest`) | Custo correto; margem 20% com estoque zero; 5% com estoque mÃ¡ximo |
| **IntegraÃ§Ã£o** | Simular 40 POSTs com pesos estÃ¡veis â†’ exatamente 1 `WeighingRecord` no banco |
| **IntegraÃ§Ã£o** | Placa sem transaÃ§Ã£o OPEN â†’ leitura ignorada/logada, sem persistÃªncia |

---

## Etapa 4 â€” RelatÃ³rios e estatÃ­sticas (Requisito 4)

### Dados relevantes para administraÃ§Ã£o
- Volume transportado por tipo de grÃ£o / filial / perÃ­odo
- Custo total e receita potencial (com margem dinÃ¢mica)
- Lucro estimado por tipo de grÃ£o
- Ranking de caminhÃµes por volume
- Taxa de utilizaÃ§Ã£o das balanÃ§as (tempo em estabilizaÃ§Ã£o vs idle)
- Estoque atual na doca por tipo

### Endpoints

| RelatÃ³rio | Path | Retorno |
|-----------|------|---------|
| Resumo por perÃ­odo | `GET /api/v1/reports/summary?branchId&from&to` | totais de peso, custo, receita, lucro |
| Por tipo de grÃ£o | `GET /api/v1/reports/by-grain-type?branchId&from&to` | lista agregada |
| Estoque doca | `GET /api/v1/reports/dock-stock?branchId` | quantidade + margem atual |
| Pesagens | `GET /api/v1/reports/weighings?branchId&from&to&page&size` | paginado |

### ImplementaÃ§Ã£o
- Queries JPQL/`@Query` com agregaÃ§Ãµes (`SUM`, `COUNT`, `GROUP BY`).
- DTOs de resposta tipados.
- Opcional: export CSV (`text/csv`) no mesmo endpoint com `?format=csv`.

### Testes

| Tipo | CenÃ¡rios |
|------|----------|
| **IntegraÃ§Ã£o** | Seed de 5 pesagens â†’ summary retorna totais corretos |
| **UnitÃ¡rio** | CÃ¡lculo de lucro = receita - custo |
| **IntegraÃ§Ã£o** | Filtro por perÃ­odo exclui registros fora do range |

---

## Etapa 5 â€” Extras / Diferenciais (Requisito 5)

### 5.1 AutenticaÃ§Ã£o das balanÃ§as
- Ao cadastrar balanÃ§a: gerar `apiKey` (UUID), persistir apenas `BCrypt(apiKey)`.
- `ScaleAuthFilter` valida header `X-Scale-Api-Key` e injeta `scaleId` no contexto.
- RequisiÃ§Ãµes sem chave ou chave invÃ¡lida â†’ 401.
- Endpoints de cadastro/relatÃ³rio protegidos por JWT de admin (Spring Security, usuÃ¡rio em memÃ³ria ou tabela `User`).

### 5.2 IdempotÃªncia e retentativa
- Header opcional `X-Idempotency-Key` (UUID gerado pelo ESP32).
- Tabela `idempotency_keys` (key, scaleId, createdAt, responseStatus) com TTL 24h.
- Duplicata â†’ 202 sem reprocessar (safe para retentativas do ESP32).
- Documentar no README que o ESP32 deve retentar em timeout com a **mesma** idempotency key.

### 5.3 Documento de arquitetura
- Criar [`docs/ARQUITETURA.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\docs\ARQUITETURA.md) com:
  - Diagrama de componentes
  - DecisÃµes (estado em memÃ³ria vs Redis para escalar horizontalmente)
  - EvoluÃ§Ã£o: Kafka para ingestÃ£o, Redis para estado distribuÃ­do, observabilidade (Prometheus/Grafana)

### 5.4 Simulador ESP32
- Classe `ScaleSimulator` (main ou endpoint dev-only) que envia leituras a cada 100ms com ruÃ­do configurÃ¡vel â€” facilita demo e testes manuais.

### Testes extras

| Tipo | CenÃ¡rios |
|------|----------|
| **IntegraÃ§Ã£o** | Request sem apiKey â†’ 401 |
| **IntegraÃ§Ã£o** | Mesma idempotency key 2x â†’ apenas 1 processamento |
| **IntegraÃ§Ã£o** | apiKey vÃ¡lida mas `id` no body diferente da balanÃ§a autenticada â†’ 403 |

---

## Etapa 6 â€” DocumentaÃ§Ã£o e entrega (Requisito 6)

### Arquivos obrigatÃ³rios
- [`README.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\README.md): como subir (Docker + Maven), endpoints, exemplos curl
- [`PROMPTS_IA.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\PROMPTS_IA.md): prompts utilizados com IA (incluir este plano como primeiro prompt)
- [`docs/ESTABILIZACAO.md`](e:\Felipe\Serasa\Serasa---Desafio-T-cnico\docs\ESTABILIZACAO.md): algoritmo detalhado
- SpringDoc em `/swagger-ui.html`

### Testes finais
- `mvn verify` â€” todos os testes passando
- Cobertura mÃ­nima alvo: **80%** em services (JaCoCo no `pom.xml`)

---

## Ordem de execuÃ§Ã£o recomendada

```mermaid
gantt
    title Cronograma_sugerido
    dateFormat YYYY-MM-DD
    section Fundacao
    Etapa0_Bootstrap           :e0, 2026-07-14, 1d
    Etapa1_Cadastros           :e1, after e0, 2d
    section Core
    Etapa2_Ingestao            :e2, after e1, 1d
    Etapa3_Estabilizacao       :e3, after e2, 2d
    section Entrega
    Etapa4_Relatorios          :e4, after e3, 1d
    Etapa5_Extras              :e5, after e4, 2d
    Etapa6_Documentacao        :e6, after e5, 1d
```

---

## DependÃªncias Maven principais (referÃªncia)

```xml
<!-- spring-boot-starter-web, data-jpa, validation, security -->
<!-- postgresql -->
<!-- flyway-core -->
<!-- springdoc-openapi-starter-webmvc-ui -->
<!-- testcontainers: postgresql, junit-jupiter -->
```

---

## Riscos e mitigaÃ§Ãµes

| Risco | MitigaÃ§Ã£o |
|-------|-----------|
| Estado em memÃ³ria perdido no restart | AceitÃ¡vel no desafio; documentar migraÃ§Ã£o para Redis |
| MÃºltiplas instÃ¢ncias da API | Sticky session ou Redis; documentar em ARQUITETURA.md |
| Placa lida errada pela LPR | Log de leituras brutas (tabela opcional `raw_readings` com TTL) para auditoria |
| Dupla pesagem na mesma sessÃ£o | Flag `persisted` no estado da balanÃ§a atÃ© reset |

---

## Etapa 7 — Lacunas secundárias e script Python de teste end-to-end

Esta etapa cobre os pontos identificados na validação pós-implementação que não são obrigatórios do enunciado, mas fortalecem a entrega e permitem demonstrar o sistema funcionando de ponta a ponta.

### Contexto e objetivos

| Lacuna | Prioridade | Entregável |
|--------|------------|------------|
| Ranking de caminhões por volume | Média | Endpoint + teste |
| Taxa de utilização das balanças | Média | Endpoint + teste |
| Teste integração 403 (`id` ≠ balança autenticada) | Alta | `WeighingIngestIntegrationTest` |
| Export CSV nos relatórios | Baixa | `?format=csv` nos endpoints de report |
| Teste de carga (100 req paralelas) | Baixa | Script Python ou `@RepeatedTest` |
| **Script Python E2E** | **Alta** | `scripts/grain_e2e_test.py` |

---

### 7.1 — Relatório: ranking de caminhões por volume

**Endpoint proposto:**

```
GET /api/v1/reports/by-truck?branchId={id}&from={iso}&to={iso}&limit=10
```

**Resposta (`TruckReportResponse`):**

```json
{
  "truckId": 1,
  "plate": "ABC1D23",
  "totalNetWeightKg": 44000.0,
  "weighingCount": 2,
  "totalLoadCost": 66000.0
}
```

**Implementação:**

- Query JPQL em `WeighingRecordRepository`:

```sql
SELECT w.plate, SUM(w.netWeightKg), COUNT(w), SUM(w.loadCost)
FROM WeighingRecord w
WHERE w.scale.branch.id = :branchId AND w.weighedAt BETWEEN :from AND :to
GROUP BY w.plate
ORDER BY SUM(w.netWeightKg) DESC
```

- Método `ReportService.getByTruck(branchId, from, to, limit)`.
- Registrar em `ReportController`.

**Testes:**

| Tipo | Cenário |
|------|---------|
| Unitário | `ReportServiceTest` — 3 caminhões com pesos distintos → ordem decrescente |
| Integração | Seed via script Python → ranking retorna placa correta no topo |

---

### 7.2 — Relatório: taxa de utilização das balanças

**Endpoint proposto:**

```
GET /api/v1/reports/scale-utilization?branchId={id}&from={iso}&to={iso}
```

**Resposta (`ScaleUtilizationResponse`):**

```json
{
  "scaleExternalId": "scale-01",
  "weighingCount": 15,
  "totalNetWeightKg": 330000.0,
  "avgNetWeightKg": 22000.0
}
```

**Implementação:**

- Agregação por `scale.id` / `scale.externalId` no período.
- Métrica derivada: `weighingCount` como proxy de utilização (cada pesagem = 1 caminhão processado).
- Evolução futura: tabela `raw_readings` para tempo em coleta vs idle.

**Testes:**

| Tipo | Cenário |
|------|---------|
| Unitário | Duas balanças com contagens diferentes |
| Integração | Script Python com 2 balanças → contagem bate |

---

### 7.3 — Export CSV nos relatórios

**Implementação:**

- Parâmetro opcional `format=csv` em `/reports/summary`, `/by-grain-type`, `/weighings`, `/by-truck`.
- Classe utilitária `CsvReportWriter` gerando `text/csv; charset=utf-8`.
- Header `Content-Disposition: attachment; filename="report.csv"`.

**Testes:**

| Tipo | Cenário |
|------|---------|
| Integração | GET com `format=csv` → 200, content-type correto, header presente |

---

### 7.4 — Teste de integração: 403 body `id` ≠ balança autenticada

**Cenário:** API Key válida da balança `scale-A`, mas body envia `"id": "scale-B"`.

**Implementação:** já existe em `WeighingIngestController` — falta cobertura de teste.

**Teste a adicionar em `WeighingIngestIntegrationTest`:**

```java
@Test
void rejectMismatchedScaleIdInBody() throws Exception {
    String body = "{\"id\":\"outra-balanca\",\"plate\":\"ABC1D23\",\"weight\":\"30000\"}";
    mockMvc.perform(post("/api/v1/weighings/ingest")
            .header("X-Scale-Api-Key", apiKey)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isForbidden());
}
```

---

### 7.5 — Script Python E2E (`scripts/grain_e2e_test.py`)

Script único com três fases executáveis via CLI, para popular o banco, simular carga concorrente e validar resultados.

#### Estrutura de arquivos

```
Serasa---Desafio-T-cnico/
└── scripts/
    ├── requirements.txt          # requests>=2.31
    ├── grain_e2e_test.py         # script principal
    ├── seed_data.json            # dataset inicial parametrizável
    └── README.md                 # instruções de uso
```

#### Dependências (`requirements.txt`)

```
requests>=2.31.0
```

#### Interface CLI

```bash
# Fase completa (seed + simulação + validação)
python scripts/grain_e2e_test.py --base-url http://localhost:8080 --all

# Apenas popular cadastros
python scripts/grain_e2e_test.py --seed

# Apenas simular pesagens concorrentes (requer seed prévio ou --seed antes)
python scripts/grain_e2e_test.py --simulate --scales 3 --trucks 5 --duration 15

# Apenas validar resultados
python scripts/grain_e2e_test.py --check

# Salvar estado gerado no seed para reutilizar
python scripts/grain_e2e_test.py --seed --state-file scripts/.e2e_state.json
```

#### Fase 1 — Seed (`--seed`)

Popula via API REST (HTTP Basic admin):

| Recurso | Quantidade padrão | Dados |
|---------|-------------------|-------|
| Filial | 1 | "Filial Demo SP" |
| Tipos de grão | 3 | Soja, Milho, Trigo (preços distintos) |
| Caminhões | N (default 5) | placas geradas + tara 8000 kg |
| Balanças | M (default 3) | `scale-01`..`scale-03` + API Keys |
| Transações OPEN | 1 por caminhão | grão rotativo |
| Estoque doca | 3 registros | quantidades variadas (testar margem) |

**Persistência de estado:** após seed, gravar em `.e2e_state.json`:

```json
{
  "branchId": 1,
  "grainTypes": [{"id": 1, "name": "Soja"}],
  "trucks": [{"id": 1, "plate": "ABC1D23"}],
  "scales": [{"id": 1, "externalId": "scale-01", "apiKey": "uuid..."}],
  "transactions": [{"truckId": 1, "plate": "ABC1D23"}],
  "expectedWeighings": 0
}
```

#### Fase 2 — Simulação concorrente (`--simulate`)

Simula ESP32 enviando leituras a cada **100 ms** por `--duration` segundos.

**Parâmetros:**

| Flag | Default | Descrição |
|------|---------|-----------|
| `--scales` | 3 | Balanças simultâneas |
| `--trucks` | 5 | Caminhões (1 thread por par balança/caminhão) |
| `--duration` | 15 | Segundos de envio por sessão |
| `--target-weight` | 32500 | Peso alvo em kg |
| `--noise-kg` | 3.0 | Ruído gaussiano ±kg |
| `--workers` | 10 | Thread pool para requests HTTP |

**Comportamento por sessão de pesagem:**

1. Enviar leituras estáveis (~±2 kg) por `duration` segundos → estabilização em ~3 s.
2. Enviar leituras de balança vazia (`weight=100`) → reset de sessão.
3. Incrementar `expected_weighings += 1` por caminhão.

**Concorrência:**

```python
with ThreadPoolExecutor(max_workers=workers) as pool:
    futures = [
        pool.submit(simulate_truck_session, scale, truck, ...)
        for scale, truck in assignments
    ]
```

Cada request inclui `X-Scale-Api-Key` e `X-Idempotency-Key` (UUID único por leitura).

**Métricas coletadas:**

- Total de requests enviados / aceitos (202)
- Total de erros (401, 403, 5xx)
- Latência média e p95
- Tempo total de execução

#### Fase 3 — Validação (`--check`)

Consulta a API (endpoints de report e cadastro) e compara com expectativas.

**Checks implementados:**

| # | Check | Critério de sucesso |
|---|-------|---------------------|
| 1 | Health | `GET /actuator/health` → 200 |
| 2 | Pesagens persistidas | `count(weighings)` == `expected_weighings` |
| 3 | Transações completadas | Todas OPEN viraram COMPLETED |
| 4 | Campos obrigatórios | Cada pesagem tem placa, bruto, tara, líquido, custo, grão |
| 5 | Custo correto | `loadCost ≈ (netKg/1000) * purchasePrice` (tolerância 0.01) |
| 6 | Sem duplicata por sessão | Máximo 1 pesagem por placa por execução |
| 7 | Estoque atualizado | `dock_stock.quantityTons` aumentou após pesagens |
| 8 | Relatório summary | Totais batem com soma das pesagens |
| 9 | Ranking caminhões | Top placa corresponde ao maior volume enviado |
| 10 | Margem dinâmica | Estoque escasso → margem > estoque abundante |

**Saída esperada:**

```
=== Fase 3: Validação ===
[OK]  Verificação de health
[OK]  Contagem de pesagens: esperado=5 atual=5
[OK]  Transações concluídas: 5/5
[OK]  Cálculo de custo da carga (5/5 dentro da tolerância)
[OK]  Sem pesagens duplicadas por placa
[OK]  Estoque na doca atualizado
[OK]  Totais do resumo batem
[OK]  Ordem do ranking de caminhões
[OK]  Margem dinâmica (escasso > abundante)
---
RESULTADO: TODAS AS VERIFICAÇÕES PASSARAM (10/10)
```

Em caso de falha, exit code `1` e detalhes do check que falhou.

#### Fluxo completo (`--all`)

```mermaid
flowchart LR
    Seed[Fase1_Seed] --> Simulate[Fase2_Simulate]
    Simulate --> Wait[Aguardar_async_5s]
    Wait --> Check[Fase3_Check]
    Check --> Result{Passou?}
    Result -->|Sim| Exit0[exit_0]
    Result -->|Nao| Exit1[exit_1]
```

#### Pseudocódigo principal

```python
def main():
    args = parse_args()
    state = load_state(args.state_file) if args.check or args.simulate else {}

    if args.seed or args.all:
        state = run_seed(args.base_url, args.admin_user, args.admin_pass)
        save_state(state, args.state_file)

    if args.simulate or args.all:
        state["expectedWeighings"] = run_simulation(args, state)
        save_state(state, args.state_file)
        if args.all:
            time.sleep(5)  # aguardar processamento async

    if args.check or args.all:
        passed = run_checks(args.base_url, state)
        sys.exit(0 if passed else 1)
```

---

### 7.6 — Testes associados à Etapa 7

| Componente | Tipo | Arquivo |
|------------|------|---------|
| Ranking caminhões | Unitário | `ReportServiceTest` |
| Utilização balanças | Unitário | `ReportServiceTest` |
| CSV export | Integração | `ReportControllerIT` |
| 403 scale mismatch | Integração | `WeighingIngestIntegrationTest` |
| Script Python | Manual/CI | `scripts/grain_e2e_test.py --all` |
| CI opcional | GitHub Actions | job `e2e-python` após `mvn verify` |

**Integração CI sugerida:**

```yaml
# .github/workflows/e2e.yml (opcional)
- name: Start PostgreSQL + App
  run: docker compose up -d && mvn spring-boot:run &
- name: Wait for health
  run: until curl -sf localhost:8080/actuator/health; do sleep 2; done
- name: Run Python E2E
  run: pip install -r scripts/requirements.txt && python scripts/grain_e2e_test.py --all
```

---

### 7.7 — Ordem de execução e cronograma

```mermaid
gantt
    title Etapa7_Lacunas_e_Script_Python
    dateFormat YYYY-MM-DD
    section Backend
    Relatorios_ranking_util     :e7a, 2026-07-15, 1d
    Export_CSV                  :e7b, after e7a, 0.5d
    Teste_403_integracao          :e7c, after e7a, 0.5d
    section Script
    Script_seed_simulate          :e7d, after e7a, 1d
    Script_check_validacao        :e7e, after e7d, 0.5d
    section Docs
    Atualizar_README_scripts      :e7f, after e7e, 0.5d
```

**Estimativa total:** 3–4 dias.

---

### 7.8 — Critérios de aceite da Etapa 7

- [x] `GET /api/v1/reports/by-truck` retorna ranking ordenado por volume
- [x] `GET /api/v1/reports/scale-utilization` retorna métricas por balança
- [x] `?format=csv` funciona em ao menos um endpoint de report
- [x] Teste 403 para `id` divergente passando
- [x] `python scripts/grain_e2e_test.py --all` executa seed + simulação + check sem erros *(requer API + PostgreSQL via Docker)*
- [x] Script suporta `--scales 3 --trucks 5` com envios simultâneos reais
- [x] Check valida contagem de pesagens, custos e transações COMPLETED
- [x] README atualizado com seção "Teste E2E com Python"
- [x] Script Python E2E em `scripts/` (estado `.e2e_state.json` não versionado)

