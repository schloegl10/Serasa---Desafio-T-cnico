# Estratégia de Estabilização de Peso

## Problema

As balanças ESP32 enviam leituras a cada **100ms** enquanto há caminhão sobre a plataforma. Os valores oscilam e não devem ser todos persistidos — apenas o peso **estabilizado**.

## Algoritmo: Janela Deslizante com Desvio Máximo

### Parâmetros (`application.yml`)

| Parâmetro | Padrão | Descrição |
|-----------|--------|-----------|
| `window-size` | 10 | Leituras na janela (1 segundo a 100ms) |
| `max-deviation-kg` | 5.0 | Máxima diferença (max - min) para janela estável |
| `stable-windows-required` | 3 | Janelas estáveis consecutivas necessárias |
| `empty-scale-threshold-kg` | 500.0 | Abaixo disso, balança considerada vazia |

### Fluxo

1. Cada leitura é adicionada a uma fila circular por balança (`ConcurrentHashMap`).
2. Quando a janela está cheia, calcula-se `max - min`.
3. Se `max - min <= max-deviation-kg`, a janela é **estável** e o contador incrementa.
4. Se instável, o contador zera.
5. Quando o contador atinge `stable-windows-required`, o peso estabilizado é a **mediana** da janela.
6. Persiste-se um único `WeighingRecord` por sessão (flag `persisted`).
7. Quando o peso cai abaixo do limiar, o estado reseta para nova sessão.

### Por que mediana?

A mediana é robusta a outliers pontuais (picos de oscilação), diferente da média aritmética.

### Diagrama de estados

```
Idle → Collecting (peso > limiar)
Collecting → StablePending (janela estável)
StablePending → Collecting (janela instável, reset contador)
StablePending → Persisted (N janelas estáveis)
Persisted → Idle (peso < limiar vazio)
```

## Implementação

Classe principal: `WeightStabilizationEngine`  
Estado em memória: `ScaleStabilizationState` (por `externalId` da balança)

## Limitações e evolução

- Estado em memória é perdido em restart da aplicação.
- Para múltiplas instâncias, migrar estado para **Redis**.
- Parâmetros podem ser calibrados por filial com base em dados históricos.
