# Arquitetura — Backend IA Serasa

## Visão geral

```
ESP32 (balança) ──HTTP POST──► API Spring Boot ──► PostgreSQL
                                    │
                                    └── Estado de estabilização (memória)
```

## Componentes

| Componente | Responsabilidade |
|------------|------------------|
| `WeighingIngestController` | Recebe leituras fire-and-forget (202 Accepted) |
| `ScaleAuthFilter` | Autentica balanças via `X-Scale-Api-Key` |
| `WeighingIngestService` | Idempotência + processamento assíncrono |
| `WeightStabilizationEngine` | Detecta estabilização e persiste pesagem |
| `CostAndMarginService` | Custo da carga e margem dinâmica (5%–20%) |
| `ReportService` | Relatórios administrativos |
| CRUD Controllers | Cadastros de filial, grão, caminhão, balança, transação |

## Decisões arquiteturais

### Estado em memória vs Redis

**Escolha atual:** `ConcurrentHashMap` em memória por balança.

- **Prós:** Simples, baixa latência, adequado para desafio e single-node.
- **Contras:** Não sobrevive a restart; não compartilha entre instâncias.

**Evolução:** Redis com TTL para estado de estabilização em ambiente multi-instância.

### Processamento assíncrono

O endpoint responde imediatamente (202) e delega para `@Async`, adequado ao protocolo fire-and-forget do ESP32.

### Idempotência

Header `X-Idempotency-Key` evita reprocessamento em retentativas do ESP32. Chaves armazenadas por 24h (limpeza programável).

### Autenticação

- **Balanças:** API Key por dispositivo (BCrypt no banco).
- **Admin/API CRUD:** HTTP Basic (usuário configurável).

## Evolução sugerida

1. **Kafka** na ingestão para desacoplamento e replay.
2. **Redis** para estado distribuído de estabilização.
3. **Prometheus + Grafana** para métricas (leituras/s, tempo até estabilização).
4. Tabela `raw_readings` com TTL para auditoria de leituras descartadas.
5. Calibração automática de parâmetros de estabilização por ML.

## Simulador ESP32

Classe `ScaleSimulator` envia leituras a cada 100ms com ruído gaussiano para testes manuais.
