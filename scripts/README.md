# Script E2E — Backend de Pesagem de Grãos

## Pré-requisitos

- API rodando (`mvn spring-boot:run` + PostgreSQL via Docker)
- Python 3.10+
- Dependências: `pip install -r scripts/requirements.txt`

## Uso

```bash
# Fluxo completo: seed + simulação + validação + limites
python scripts/grain_e2e_test.py --all

# Apenas popular o banco
python scripts/grain_e2e_test.py --seed

# Simular 3 balanças × 3 caminhões (burst rápido)
python scripts/grain_e2e_test.py --simulate --scales 3 --trucks 3 --readings 25

# Validar resultados (requer seed + simulate prévios)
python scripts/grain_e2e_test.py --check

# Testes de limite (401/403/400/422, idempotência, rotate key)
python scripts/grain_e2e_test.py --limits
```

## Parâmetros

| Flag | Default | Descrição |
|------|---------|-----------|
| `--base-url` | `http://localhost:8080` | URL da API |
| `--scales` | 3 | Número de balanças |
| `--trucks` | 3 | Número de caminhões |
| `--readings` | 25 | Leituras estáveis por caminhão (rápido) |
| `--interval-ms` | 50 | Intervalo entre leituras |
| `--target-weight` | 32500 | Peso bruto alvo (kg) |
| `--noise-kg` | 0.5 | Ruído gaussiano (±kg) |
| `--workers` | 6 | Threads para concorrência |
| `--wave-gap` | 1.0 | Pausa entre ondas (reuso de balança) |
| `--settle-timeout` | 20 | Timeout para COMPLETED por onda |

## O que o script faz

1. **Seed** — Cria filial, grãos, caminhões, balanças (API Keys), transações OPEN e estoque na doca.
2. **Simulate** — Burst de leituras com **no máximo 1 caminhão por balança** (ondas); encerra com peso vazio.
3. **Check** — Valida contagem, custos, delta de estoque, ranking, margem 5%-20%, utilização, etc.
4. **Limits** — Exercita 401/403/400/422, idempotência, rotate key, CSV.

Estado em `scripts/.e2e_state.json` (não versionar).

## Exit codes

- `0` — Todos os checks passaram
- `1` — Algum check falhou ou erro de execução
