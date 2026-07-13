# Backend de Pesagem de Grãos — Serasa

Backend para ingestão, estabilização e armazenamento de leituras de pesagem de grãos — Desafio Técnico Backend IA Serasa.

## Stack

- Java 21, Maven, Spring Boot 3.3
- PostgreSQL 16 (runtime), Flyway
- H2 em memória para testes de integração
- Spring Security (auth balanças + admin)
- JUnit 5

## Pré-requisitos

- JDK 21
- Maven 3.9+
- Docker (PostgreSQL)
- Python 3.10+ (opcional, para o E2E)

## Como executar

### 1. Subir o banco

```bash
cd serasa-grain-backend
docker compose up -d
```

### 2. Executar a aplicação

```bash
mvn spring-boot:run
```

API: `http://localhost:8080`  
Swagger: `http://localhost:8080/swagger-ui.html`  
Health: `http://localhost:8080/actuator/health`

### Credenciais admin (CRUD e relatórios)

- Usuário: `admin`
- Senha: `admin123`  
*(apenas desenvolvimento/demo)*

## Fluxo de uso

### 1. Cadastros (com autenticação admin)

```bash
# Criar filial
curl -u admin:admin123 -X POST http://localhost:8080/api/v1/branches \
  -H "Content-Type: application/json" \
  -d '{"name":"Filial SP","city":"São Paulo","state":"SP"}'

# Criar tipo de grão
curl -u admin:admin123 -X POST http://localhost:8080/api/v1/grain-types \
  -H "Content-Type: application/json" \
  -d '{"name":"Soja","purchasePricePerTon":1500}'

# Criar caminhão
curl -u admin:admin123 -X POST http://localhost:8080/api/v1/trucks \
  -H "Content-Type: application/json" \
  -d '{"plate":"ABC1D23","tareWeightKg":8000}'

# Criar balança (retorna apiKey — guardar!)
curl -u admin:admin123 -X POST http://localhost:8080/api/v1/scales \
  -H "Content-Type: application/json" \
  -d '{"externalId":"scale-01","branchId":1,"name":"Balança Doca 1"}'

# Abrir transação de transporte
curl -u admin:admin123 -X POST http://localhost:8080/api/v1/transport-transactions \
  -H "Content-Type: application/json" \
  -d '{"truckId":1,"grainTypeId":1,"branchId":1}'
```

### 2. Ingestão de pesagem (ESP32 / simulador)

```bash
curl -X POST http://localhost:8080/api/v1/weighings/ingest \
  -H "Content-Type: application/json" \
  -H "X-Scale-Api-Key: <apiKey>" \
  -H "X-Idempotency-Key: $(uuidgen)" \
  -d '{"id":"scale-01","plate":"ABC1D23","weight":"32500.5"}'
```

Resposta: `202 Accepted` (fire-and-forget).

### 3. Relatórios

```bash
curl -u admin:admin123 "http://localhost:8080/api/v1/reports/summary?branchId=1&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z"
curl -u admin:admin123 "http://localhost:8080/api/v1/reports/by-truck?branchId=1&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z"
curl -u admin:admin123 "http://localhost:8080/api/v1/reports/scale-utilization?branchId=1&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z"
curl -u admin:admin123 "http://localhost:8080/api/v1/reports/by-grain-type?branchId=1&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z&format=csv"
```

## Teste E2E com Python

Script para popular o banco, simular envios e validar resultados (incluindo limites de API):

```bash
pip install -r scripts/requirements.txt
python scripts/grain_e2e_test.py --all
```

Defaults rápidos: 3 balanças × 3 caminhões, 25 leituras por sessão.  
Opções: `--seed`, `--simulate`, `--check`, `--limits`, `--scales`, `--trucks`, `--readings`.

Detalhes em [scripts/README.md](scripts/README.md).

> `scripts/.e2e_state.json` é gerado em runtime e **não deve ser commitado**.

## Simulador ESP32 (Java)

```bash
cd serasa-grain-backend
mvn -q exec:java -Dexec.mainClass="com.serasa.grain.simulator.ScaleSimulator" \
  -Dexec.args="http://localhost:8080 scale-01 ABC1D23 <apiKey> 32500"
```

## Testes

```bash
cd serasa-grain-backend
mvn test
```

Testes de integração usam **H2 em memória** (perfil `test`). Produção/runtime usa **PostgreSQL**.

## Documentação adicional

- [Plano de implementação](PLANO_IMPLEMENTACAO.md)
- [Script E2E Python](scripts/README.md)
- [Estratégia de estabilização](docs/ESTABILIZACAO.md)
- [Arquitetura](docs/ARQUITETURA.md)
- [Prompts de IA](PROMPTS_IA.md)

## Estrutura do projeto

```
Serasa---Desafio-T-cnico/
├── ENUNCIADO.md
├── PROMPTS_IA.md
├── PLANO_IMPLEMENTACAO.md
├── docs/
├── scripts/                 # E2E Python (.e2e_state.json ignorado no git)
└── serasa-grain-backend/
    ├── src/main/java/...
    └── src/test/            # Unitários + integração (H2)
```
