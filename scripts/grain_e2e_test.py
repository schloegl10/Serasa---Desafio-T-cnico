#!/usr/bin/env python3
"""
Script E2E do backend de pesagem de grãos.

Fases:
  --seed      Popula o banco via API REST
  --simulate  Simulação concorrente de pesagens (estilo ESP32)
  --check     Valida resultados contra expectativas
  --limits    Testes de borda / negativos
  --all       Executa todas as fases em sequência
"""

from __future__ import annotations

import argparse
import json
import random
import statistics
import string
import sys
import time
import uuid
import threading
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import requests
from requests.auth import HTTPBasicAuth

DEFAULT_STATE_FILE = Path(__file__).parent / ".e2e_state.json"
DEFAULT_SEED_FILE = Path(__file__).parent / "seed_data.json"


@dataclass
class CheckResult:
    name: str
    passed: bool
    detail: str = ""


@dataclass
class SimulationMetrics:
    sent: int = 0
    accepted: int = 0
    errors: int = 0
    latencies_ms: list[float] = field(default_factory=list)
    _lock: threading.Lock = field(default_factory=threading.Lock, repr=False)

    def record(self, status: int, latency_ms: float | None = None) -> None:
        with self._lock:
            self.sent += 1
            if latency_ms is not None:
                self.latencies_ms.append(latency_ms)
            if status == 202:
                self.accepted += 1
            else:
                self.errors += 1


def load_json(path: Path) -> dict:
    with path.open(encoding="utf-8") as f:
        return json.load(f)


def save_state(state: dict, path: Path) -> None:
    with path.open("w", encoding="utf-8") as f:
        json.dump(state, f, indent=2, default=str)


def load_state(path: Path) -> dict:
    if not path.exists():
        raise FileNotFoundError(f"State file not found: {path}. Run --seed first.")
    with path.open(encoding="utf-8") as f:
        return json.load(f)


def random_plate() -> str:
    letters = "".join(random.choices(string.ascii_uppercase, k=3))
    digits = "".join(random.choices(string.digits, k=4))
    return f"{letters}{digits}"


class GrainApiClient:
    def __init__(self, base_url: str, admin_user: str, admin_pass: str):
        self.base_url = base_url.rstrip("/")
        self.admin_auth = HTTPBasicAuth(admin_user, admin_pass)
        self.session = requests.Session()

    def _url(self, path: str) -> str:
        return f"{self.base_url}{path}"

    def health(self) -> bool:
        r = self.session.get(self._url("/actuator/health"), timeout=10)
        return r.status_code == 200

    def post_admin(self, path: str, body: dict) -> dict:
        r = self.session.post(
            self._url(path),
            json=body,
            auth=self.admin_auth,
            timeout=30,
        )
        r.raise_for_status()
        return r.json() if r.text else {}

    def post_admin_raw(self, path: str, body: dict, *, auth: HTTPBasicAuth | None | bool = True) -> requests.Response:
        use_auth = self.admin_auth if auth is True else (None if auth is False else auth)
        return self.session.post(
            self._url(path),
            json=body,
            auth=use_auth,
            timeout=30,
        )

    def get_admin_raw(self, path: str, params: dict | None = None,
                      *, auth: HTTPBasicAuth | None | bool = True) -> requests.Response:
        use_auth = self.admin_auth if auth is True else (None if auth is False else auth)
        return self.session.get(
            self._url(path),
            params=params,
            auth=use_auth,
            timeout=30,
        )

    def get_admin(self, path: str, params: dict | None = None) -> Any:
        r = self.session.get(
            self._url(path),
            params=params,
            auth=self.admin_auth,
            timeout=30,
        )
        r.raise_for_status()
        return r.json()

    def wait_until_completed(self, transaction_ids: list[int], timeout: float = 30.0) -> set[int]:
        """Poll until seeded transactions become COMPLETED or timeout."""
        pending = set(transaction_ids)
        done: set[int] = set()
        deadline = time.time() + timeout
        while pending and time.time() < deadline:
            transactions = self.get_admin("/api/v1/transport-transactions")
            by_id = {t["id"]: t for t in transactions}
            for tx_id in list(pending):
                status = by_id.get(tx_id, {}).get("status")
                if status == "COMPLETED":
                    pending.remove(tx_id)
                    done.add(tx_id)
            if pending:
                time.sleep(0.5)
        return done

    def ingest(self, scale_external_id: str, api_key: str, plate: str, weight: float,
               idempotency_key: str | None = None) -> tuple[int, float]:
        start = time.perf_counter()
        headers = {
            "X-Scale-Api-Key": api_key,
            "X-Idempotency-Key": idempotency_key or str(uuid.uuid4()),
        }
        r = self.session.post(
            self._url("/api/v1/weighings/ingest"),
            json={"id": scale_external_id, "plate": plate, "weight": f"{weight:.2f}"},
            headers=headers,
            timeout=10,
        )
        elapsed_ms = (time.perf_counter() - start) * 1000
        return r.status_code, elapsed_ms

    def ingest_raw(self, body: dict, api_key: str | None = None,
                   idempotency_key: str | None = None) -> requests.Response:
        headers = {}
        if api_key is not None:
            headers["X-Scale-Api-Key"] = api_key
        if idempotency_key is not None:
            headers["X-Idempotency-Key"] = idempotency_key
        return self.session.post(
            self._url("/api/v1/weighings/ingest"),
            json=body,
            headers=headers,
            timeout=10,
        )


def run_seed(client: GrainApiClient, seed_config: dict) -> dict:
    print("=== Fase 1: Seed ===")
    run_tag = uuid.uuid4().hex[:8]

    branch_body = dict(seed_config["branch"])
    branch_body["name"] = f"{branch_body.get('name', 'Filial')}-{run_tag}"
    branch = client.post_admin("/api/v1/branches", branch_body)
    branch_id = branch["id"]
    print(f"  Filial criada: id={branch_id}")

    grain_types = []
    for gt in seed_config["grainTypes"]:
        body = dict(gt)
        body["name"] = f"{gt['name']}-{run_tag}"
        created = client.post_admin("/api/v1/grain-types", body)
        grain_types.append({"id": created["id"], "name": created["name"],
                            "purchasePricePerTon": float(created["purchasePricePerTon"]),
                            "baseName": gt["name"]})
        print(f"  Tipo de grão: {created['name']} (id={created['id']})")

    trucks = []
    truck_count = seed_config.get("truckCount", 5)
    tare = seed_config.get("tareWeightKg", 8000)
    for i in range(truck_count):
        plate = random_plate()
        created = client.post_admin("/api/v1/trucks", {"plate": plate, "tareWeightKg": tare})
        trucks.append({"id": created["id"], "plate": created["plate"], "tareWeightKg": tare})
        print(f"  Caminhão: {created['plate']} (id={created['id']})")

    scales = []
    scale_count = seed_config.get("scaleCount", 3)
    for i in range(scale_count):
        external_id = f"scale-{run_tag}-{i + 1:02d}"
        created = client.post_admin("/api/v1/scales", {
            "externalId": external_id,
            "branchId": branch_id,
            "name": f"Balança {i + 1}",
        })
        scales.append({
            "id": created["scaleId"],
            "externalId": created["externalId"],
            "apiKey": created["apiKey"],
        })
        print(f"  Balança: {external_id} (apiKey gerada)")

    transactions = []
    for idx, truck in enumerate(trucks):
        grain = grain_types[idx % len(grain_types)]
        created = client.post_admin("/api/v1/transport-transactions", {
            "truckId": truck["id"],
            "grainTypeId": grain["id"],
            "branchId": branch_id,
        })
        transactions.append({
            "id": created["id"],
            "truckId": truck["id"],
            "plate": truck["plate"],
            "grainTypeId": grain["id"],
            "grainTypeName": grain["name"],
            "purchasePricePerTon": grain["purchasePricePerTon"],
        })
        print(f"  Transação OPEN: placa={truck['plate']} grão={grain['name']}")

    dock_stock_initial = {}
    for ds in seed_config.get("dockStock", []):
        grain = grain_types[ds["grainIndex"]]
        qty = ds["quantityTons"]
        client.session.put(
            client._url(f"/api/v1/branches/{branch_id}/dock-stock"),
            json={"grainTypeId": grain["id"], "quantityTons": qty},
            auth=client.admin_auth,
            timeout=30,
        ).raise_for_status()
        dock_stock_initial[grain["name"]] = qty
        print(f"  Estoque na doca: {grain['name']} = {qty} toneladas")

    state = {
        "seededAt": datetime.now(timezone.utc).isoformat(),
        "runTag": run_tag,
        "branchId": branch_id,
        "grainTypes": grain_types,
        "trucks": trucks,
        "scales": scales,
        "transactions": transactions,
        "dockStockInitial": dock_stock_initial,
        "expectedWeighings": 0,
        "simulationAssignments": [],
    }
    print("Seed concluído.\n")
    return state


def simulate_truck_session(
    client: GrainApiClient,
    scale: dict,
    assignment: dict,
    target_weight: float,
    noise_kg: float,
    metrics: SimulationMetrics,
    readings: int = 25,
    interval_s: float = 0.05,
) -> None:
    """Burst de leituras estaveis + empty (rapido o bastante para estabilizar)."""
    plate = assignment["plate"]
    external_id = scale["externalId"]
    api_key = scale["apiKey"]

    for _ in range(readings):
        weight = target_weight + random.gauss(0, noise_kg)
        status, latency = client.ingest(external_id, api_key, plate, weight)
        metrics.record(status, latency)
        if interval_s > 0:
            time.sleep(interval_s)

    status, _ = client.ingest(external_id, api_key, plate, 100.0)
    metrics.record(status)


def run_simulation(
    client: GrainApiClient,
    state: dict,
    scales_count: int,
    trucks_count: int,
    target_weight: float,
    noise_kg: float,
    workers: int,
    wave_gap: float = 1.0,
    readings: int = 25,
    interval_s: float = 0.05,
    settle_timeout: float = 20.0,
) -> int:
    """Simula pesagens com no maximo 1 caminhao ativo por balanca (ondas curtas)."""
    print("=== Fase 2: Simulação ===")

    scales = state["scales"][:scales_count]
    transactions = state["transactions"][:trucks_count]
    assignments: list[dict] = []
    queues: list[list[tuple[dict, dict]]] = [[] for _ in scales]

    for idx, tx in enumerate(transactions):
        scale = scales[idx % len(scales)]
        assignment = {
            "plate": tx["plate"],
            "transactionId": tx["id"],
            "scaleExternalId": scale["externalId"],
            "grainTypeName": tx["grainTypeName"],
            "purchasePricePerTon": tx["purchasePricePerTon"],
            "tareWeightKg": state["trucks"][idx]["tareWeightKg"],
            "targetNetKg": target_weight - state["trucks"][idx]["tareWeightKg"],
        }
        assignments.append(assignment)
        queues[idx % len(scales)].append((scale, assignment))

    state["simulationAssignments"] = assignments
    metrics = SimulationMetrics()
    wave_count = max((len(q) for q in queues), default=0)

    for wave in range(wave_count):
        batch = [q[wave] for q in queues if wave < len(q)]
        print(
            f"  Onda {wave + 1}/{wave_count}: {len(batch)} caminhão(ões) em paralelo "
            f"(1 por balança, {readings} leituras)"
        )
        with ThreadPoolExecutor(max_workers=max(workers, len(batch))) as pool:
            futures = [
                pool.submit(
                    simulate_truck_session,
                    client,
                    scale,
                    assignment,
                    target_weight,
                    noise_kg,
                    metrics,
                    readings,
                    interval_s,
                )
                for scale, assignment in batch
            ]
            for f in as_completed(futures):
                f.result()

        wave_tx_ids = [assignment["transactionId"] for _, assignment in batch]
        completed = client.wait_until_completed(wave_tx_ids, timeout=settle_timeout)
        print(f"  Onda {wave + 1} estabilizada: {len(completed)}/{len(wave_tx_ids)} COMPLETED")
        if wave < wave_count - 1 and wave_gap > 0:
            time.sleep(wave_gap)

    expected = len(assignments)
    state["expectedWeighings"] = expected
    state["simulationMetrics"] = {
        "sent": metrics.sent,
        "accepted": metrics.accepted,
        "errors": metrics.errors,
        "waves": wave_count,
        "avgLatencyMs": round(statistics.mean(metrics.latencies_ms), 2) if metrics.latencies_ms else 0,
        "p95LatencyMs": round(
            sorted(metrics.latencies_ms)[int(len(metrics.latencies_ms) * 0.95)]
            if metrics.latencies_ms
            else 0,
            2,
        ),
    }

    print(f"  Balanças ativas: {len(scales)}")
    print(f"  Caminhões simulados: {len(assignments)} em {wave_count} onda(s)")
    print(f"  Requisições enviadas: {metrics.sent} | aceitas: {metrics.accepted} | erros: {metrics.errors}")
    print(f"  Latência média: {state['simulationMetrics']['avgLatencyMs']} ms")
    print(f"  Pesagens esperadas: {expected}")
    print("Simulação concluída.\n")
    return expected


def run_limits(client: GrainApiClient, state: dict) -> bool:
    """Testes de borda: autenticação, validação, duplicatas, idempotência e rotação de chave."""
    print("=== Fase Limites: testes de borda / negativos ===")
    results: list[CheckResult] = []

    if not state.get("scales") or not state.get("trucks"):
        print("  Estado incompleto - execute --seed primeiro")
        return False

    scale = state["scales"][0]
    plate = state["trucks"][0]["plate"]
    branch_id = state["branchId"]
    external_id = scale["externalId"]
    api_key = scale["apiKey"]
    valid_body = {"id": external_id, "plate": plate, "weight": "30000.00"}

    # Auth limits
    r = client.ingest_raw(valid_body)
    results.append(CheckResult(f"Ingestão sem API key -> 401 (obtido {r.status_code})", r.status_code == 401))

    r = client.ingest_raw(valid_body, api_key="totally-wrong-key")
    results.append(CheckResult(f"Ingestão com API key inválida -> 401 (obtido {r.status_code})", r.status_code == 401))

    r = client.ingest_raw({"id": "other-scale", "plate": plate, "weight": "30000"}, api_key=api_key)
    results.append(CheckResult(f"Ingestão com ID de balança divergente -> 403 (obtido {r.status_code})", r.status_code == 403))

    # Validation limits
    r = client.ingest_raw({"id": external_id, "plate": plate, "weight": "-1"}, api_key=api_key)
    results.append(CheckResult(f"Peso negativo -> 400 (obtido {r.status_code})", r.status_code == 400))

    r = client.ingest_raw({"id": external_id, "plate": plate, "weight": "not-a-number"}, api_key=api_key)
    results.append(CheckResult(f"Peso não numérico -> 400 (obtido {r.status_code})", r.status_code == 400))

    r = client.ingest_raw({"id": external_id, "plate": "", "weight": "30000"}, api_key=api_key)
    results.append(CheckResult(f"Placa em branco -> 400 (obtido {r.status_code})", r.status_code == 400))

    r = client.get_admin_raw("/api/v1/branches", auth=False)
    results.append(CheckResult(f"Admin sem autenticação -> 401 (obtido {r.status_code})", r.status_code == 401))

    r = client.get_admin_raw("/api/v1/branches", auth=HTTPBasicAuth("admin", "wrong-password"))
    results.append(CheckResult(f"Admin com senha inválida -> 401 (obtido {r.status_code})", r.status_code == 401))

    # Domain duplicates
    r = client.post_admin_raw("/api/v1/trucks", {"plate": plate, "tareWeightKg": 8000})
    results.append(CheckResult(f"Placa de caminhão duplicada -> 422 (obtido {r.status_code})", r.status_code == 422))

    # Dedicated truck to guarantee an OPEN transaction exists for the 422 check
    open_plate = random_plate()
    open_truck = client.post_admin("/api/v1/trucks", {"plate": open_plate, "tareWeightKg": 8000})
    grain_id = state["grainTypes"][0]["id"]
    client.post_admin("/api/v1/transport-transactions", {
        "truckId": open_truck["id"],
        "grainTypeId": grain_id,
        "branchId": branch_id,
    })
    r = client.post_admin_raw("/api/v1/transport-transactions", {
        "truckId": open_truck["id"],
        "grainTypeId": grain_id,
        "branchId": branch_id,
    })
    results.append(CheckResult(
        f"Segunda transação OPEN -> 422 (obtido {r.status_code})",
        r.status_code == 422,
    ))

    r = client.post_admin_raw("/api/v1/scales", {
        "externalId": external_id,
        "branchId": branch_id,
        "name": "Balança duplicada",
    })
    results.append(CheckResult(f"externalId de balança duplicado -> 422 (obtido {r.status_code})", r.status_code == 422))

    # Idempotency: same key twice should accept both times but only one async ingest queued
    before = client.get_admin(
        "/api/v1/reports/summary",
        {"branchId": branch_id, "from": "2020-01-01T00:00:00Z", "to": "2030-12-31T23:59:59Z"},
    ).get("weighingCount", 0)
    idem_key = str(uuid.uuid4())
    status1, _ = client.ingest(external_id, api_key, plate, 30100.0, idempotency_key=idem_key)
    status2, _ = client.ingest(external_id, api_key, plate, 30100.0, idempotency_key=idem_key)
    time.sleep(0.5)
    after = client.get_admin(
        "/api/v1/reports/summary",
        {"branchId": branch_id, "from": "2020-01-01T00:00:00Z", "to": "2030-12-31T23:59:59Z"},
    ).get("weighingCount", 0)
    results.append(CheckResult(
        f"Replay idempotente ambos 202 ({status1}/{status2})",
        status1 == 202 and status2 == 202,
    ))
    # Replay must not create extra stabilized weighing by itself (count stable or +0 from this alone;
    # single reading won't stabilize anyway - assert count didn't jump by >1 unexpectedly)
    results.append(CheckResult(
        f"Replay idempotente não dispara pesagens extras (antes={before} depois={after})",
        after <= before + 1,
    ))

    # Same idempotency key on a different scale must be accepted (key scoped to scale)
    if len(state["scales"]) >= 2:
        other = state["scales"][1]
        status_other, _ = client.ingest(
            other["externalId"], other["apiKey"], state["trucks"][1]["plate"], 30200.0,
            idempotency_key=idem_key,
        )
        results.append(CheckResult(
            f"Mesma chave de idempotência em outra balança -> 202 (obtido {status_other})",
            status_other == 202,
        ))

    # Rotate API key
    scale_id = scale["id"]
    rotate_resp = client.session.post(
        client._url(f"/api/v1/scales/{scale_id}/rotate-api-key"),
        auth=client.admin_auth,
        timeout=30,
    )
    rotate_resp.raise_for_status()
    new_key = rotate_resp.json()["apiKey"]
    r_old = client.ingest_raw(valid_body, api_key=api_key)
    r_new = client.ingest_raw(valid_body, api_key=new_key, idempotency_key=str(uuid.uuid4()))
    results.append(CheckResult(
        f"Chave antiga após rotação -> 401 (obtido {r_old.status_code})",
        r_old.status_code == 401,
    ))
    results.append(CheckResult(
        f"Nova chave após rotação -> 202 (obtido {r_new.status_code})",
        r_new.status_code == 202,
    ))
    # Update state so later phases can still use the scale if run after --limits
    scale["apiKey"] = new_key

    # Empty report window
    empty_summary = client.get_admin("/api/v1/reports/summary", {
        "branchId": branch_id,
        "from": "1990-01-01T00:00:00Z",
        "to": "1990-01-02T00:00:00Z",
    })
    results.append(CheckResult(
        f"Resumo de período vazio pesagens=0 (obtido {empty_summary.get('weighingCount')})",
        empty_summary.get("weighingCount", -1) == 0,
    ))

    # CSV export
    csv_resp = client.get_admin_raw("/api/v1/reports/by-grain-type", {
        "branchId": branch_id,
        "from": "2020-01-01T00:00:00Z",
        "to": "2030-12-31T23:59:59Z",
        "format": "csv",
    })
    ctype = csv_resp.headers.get("Content-Type", "")
    results.append(CheckResult(
        f"Exportação CSV OK ({csv_resp.status_code}, content-type={ctype})",
        csv_resp.status_code == 200 and ("csv" in ctype or "text" in ctype),
    ))

    passed = sum(1 for x in results if x.passed)
    for item in results:
        print(f"  [{'OK' if item.passed else 'FAIL'}]  {item.name}")
    print(f"\nLIMITES: {passed}/{len(results)} verificações passaram\n")
    return all(item.passed for item in results)


def run_checks(client: GrainApiClient, state: dict) -> bool:
    print("=== Fase 3: Validação ===")
    results: list[CheckResult] = []
    branch_id = state["branchId"]
    from_ts = "2020-01-01T00:00:00Z"
    to_ts = "2030-12-31T23:59:59Z"
    params = {"branchId": branch_id, "from": from_ts, "to": to_ts}

    # 1. Health
    results.append(CheckResult("Verificação de health", client.health()))

    # 2. Weighing count
    summary = client.get_admin("/api/v1/reports/summary", params)
    expected = state.get("expectedWeighings", 0)
    actual_count = summary.get("weighingCount", 0)
    results.append(CheckResult(
        f"Contagem de pesagens: esperado={expected} atual={actual_count}",
        actual_count == expected,
    ))

    # 3. Transactions completed
    transactions = client.get_admin("/api/v1/transport-transactions")
    seeded_ids = {t["id"] for t in state.get("transactions", [])}
    completed = [t for t in transactions if t["id"] in seeded_ids and t["status"] == "COMPLETED"]
    results.append(CheckResult(
        f"Transações concluídas: {len(completed)}/{len(seeded_ids)}",
        len(completed) == len(seeded_ids) and len(seeded_ids) > 0,
    ))

    # 4 & 5. Weighing fields and cost
    weighings_page = client.get_admin("/api/v1/reports/weighings", {**params, "size": 100})
    weighings = weighings_page.get("content", [])
    cost_ok = 0
    fields_ok = True
    for w in weighings:
        required = ["plate", "grossWeightKg", "tareKg", "netWeightKg", "loadCost", "grainTypeName"]
        if not all(w.get(f) is not None for f in required):
            fields_ok = False
        net = float(w["netWeightKg"])
        tare = float(w["tareKg"])
        gross = float(w["grossWeightKg"])
        if abs(gross - tare - net) > 0.01:
            fields_ok = False
        assignment = next((a for a in state.get("simulationAssignments", [])
                          if a["plate"] == w["plate"]), None)
        if assignment:
            expected_cost = (net / 1000) * assignment["purchasePricePerTon"]
            if abs(float(w["loadCost"]) - expected_cost) < 1.0:
                cost_ok += 1

    results.append(CheckResult(
        f"Campos obrigatórios presentes ({len(weighings)} registros)",
        fields_ok and len(weighings) > 0,
    ))
    results.append(CheckResult(
        f"Cálculo de custo da carga ({cost_ok}/{len(weighings)} dentro da tolerância)",
        cost_ok == len(weighings) if weighings else expected == 0,
    ))

    # 6. No duplicate per plate in this run
    plates = [w["plate"] for w in weighings]
    no_dup = len(plates) == len(set(plates))
    results.append(CheckResult(
        f"Sem pesagens duplicadas por placa ({len(plates)} registros)",
        no_dup,
    ))

    # 7. Dock stock updated + exact delta vs sum of nets
    dock_stock = client.get_admin("/api/v1/reports/dock-stock", {"branchId": branch_id})
    stock_increased = any(
        float(s["quantityTons"]) > state.get("dockStockInitial", {}).get(s["grainTypeName"], 0)
        for s in dock_stock
    ) if expected > 0 else True
    results.append(CheckResult("Estoque na doca atualizado após pesagens", stock_increased))

    expected_by_grain: dict[str, float] = dict(state.get("dockStockInitial", {}))
    for w in weighings:
        gname = w["grainTypeName"]
        expected_by_grain[gname] = expected_by_grain.get(gname, 0.0) + float(w["netWeightKg"]) / 1000.0
    delta_ok = True
    delta_detail = []
    for s in dock_stock:
        name = s["grainTypeName"]
        if name not in expected_by_grain:
            continue
        actual = float(s["quantityTons"])
        exp = expected_by_grain[name]
        ok = abs(actual - exp) < 0.02
        delta_ok = delta_ok and ok
        delta_detail.append(f"{name}:{actual:.4f}~={exp:.4f}")
    results.append(CheckResult(
        f"Delta exato do estoque na doca ({', '.join(delta_detail) or 'n/d'})",
        delta_ok if expected > 0 else True,
    ))

    # 7b. Simulation accept rate
    metrics = state.get("simulationMetrics", {})
    sent = metrics.get("sent", 0)
    accepted = metrics.get("accepted", 0)
    accept_rate = (accepted / sent) if sent else 1.0
    results.append(CheckResult(
        f"Taxa de aceitação da simulação {accept_rate:.1%} ({accepted}/{sent})",
        accept_rate >= 0.99 and metrics.get("errors", 0) == 0,
    ))

    # 8. Summary totals
    total_net = sum(float(w["netWeightKg"]) for w in weighings)
    summary_match = abs(float(summary.get("totalNetWeightKg", 0)) - total_net) < 0.01
    results.append(CheckResult(
        f"Totais do resumo batem (líquido={total_net:.2f})",
        summary_match,
    ))

    # 9. Truck ranking
    by_truck = client.get_admin("/api/v1/reports/by-truck", {**params, "limit": 10})
    ranking_ok = True
    if by_truck and len(by_truck) >= 2:
        ranking_ok = float(by_truck[0]["totalNetWeightKg"]) >= float(by_truck[1]["totalNetWeightKg"])
    results.append(CheckResult(
        f"Ordem do ranking de caminhões ({len(by_truck)} caminhões)",
        ranking_ok,
    ))

    # 10. Dynamic margin (escasso > abundante) + band 5%-20%
    margin_ok = True
    band_ok = True
    if len(dock_stock) >= 2:
        sorted_by_stock = sorted(dock_stock, key=lambda s: float(s["quantityTons"]))
        scarce_margin = float(sorted_by_stock[0]["currentMargin"])
        abundant_margin = float(sorted_by_stock[-1]["currentMargin"])
        margin_ok = scarce_margin >= abundant_margin
        results.append(CheckResult(
            f"Margem dinâmica: escasso={scarce_margin:.2%} >= abundante={abundant_margin:.2%}",
            margin_ok,
        ))
        for s in dock_stock:
            m = float(s["currentMargin"])
            if not (0.05 - 1e-6 <= m <= 0.20 + 1e-6):
                band_ok = False
        results.append(CheckResult(
            "Margem dentro da faixa 5%-20% para todos os grãos",
            band_ok,
        ))
    else:
        results.append(CheckResult("Margem dinâmica (ignorado - estoque insuficiente)", True))
        results.append(CheckResult("Faixa de margem (ignorado)", True))

    # 11. Scale utilization exists when weighings happened
    util = client.get_admin("/api/v1/reports/scale-utilization", params)
    util_ok = (len(util) >= 1) if expected > 0 else True
    results.append(CheckResult(
        f"Linhas de utilização de balança ({len(util)})",
        util_ok,
    ))

    passed_count = sum(1 for r in results if r.passed)
    for r in results:
        status = "OK" if r.passed else "FAIL"
        print(f"  [{status}]  {r.name}")

    print(f"\nRESULTADO: {passed_count}/{len(results)} verificações passaram")
    return all(r.passed for r in results)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Teste E2E do backend de pesagem de grãos")
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--admin-user", default="admin")
    parser.add_argument("--admin-pass", default="admin123")
    parser.add_argument("--state-file", type=Path, default=DEFAULT_STATE_FILE)
    parser.add_argument("--seed-file", type=Path, default=DEFAULT_SEED_FILE)
    parser.add_argument("--seed", action="store_true", help="Popular o banco de dados")
    parser.add_argument("--simulate", action="store_true", help="Executar simulação concorrente de pesagens")
    parser.add_argument("--check", action="store_true", help="Validar resultados")
    parser.add_argument("--limits", action="store_true",
                        help="Testes de borda (auth, validação, duplicatas, idempotência, rotação)")
    parser.add_argument("--all", action="store_true",
                        help="Executar seed + simulação + validação + limites")
    parser.add_argument("--scales", type=int, default=3)
    parser.add_argument("--trucks", type=int, default=3)
    parser.add_argument("--readings", type=int, default=25,
                        help="Leituras estaveis por caminhao (default rapido)")
    parser.add_argument("--interval-ms", type=float, default=50,
                        help="Intervalo entre leituras em ms")
    parser.add_argument("--target-weight", type=float, default=32500)
    parser.add_argument("--noise-kg", type=float, default=0.5)
    parser.add_argument("--workers", type=int, default=6)
    parser.add_argument("--wave-gap", type=float, default=1.0)
    parser.add_argument("--settle-timeout", type=float, default=20.0)
    parser.add_argument("--wait-after-simulate", type=float, default=2.0)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    if not (args.seed or args.simulate or args.check or args.limits or args.all):
        print("Informe --seed, --simulate, --check, --limits ou --all")
        sys.exit(1)

    client = GrainApiClient(args.base_url, args.admin_user, args.admin_pass)
    state: dict = {}
    overall_ok = True

    if args.check or args.simulate or args.limits:
        if args.state_file.exists():
            state = load_state(args.state_file)

    if args.seed or args.all:
        seed_config = load_json(args.seed_file)
        seed_config["truckCount"] = args.trucks
        seed_config["scaleCount"] = args.scales
        state = run_seed(client, seed_config)
        save_state(state, args.state_file)

    if args.simulate or args.all:
        if not state:
            state = load_state(args.state_file)
        run_simulation(
            client, state,
            scales_count=args.scales,
            trucks_count=args.trucks,
            target_weight=args.target_weight,
            noise_kg=args.noise_kg,
            workers=args.workers,
            wave_gap=args.wave_gap,
            readings=args.readings,
            interval_s=args.interval_ms / 1000.0,
            settle_timeout=args.settle_timeout,
        )
        save_state(state, args.state_file)
        if args.all and args.wait_after_simulate > 0:
            print(f"Aguardando {args.wait_after_simulate}s pelo processamento assíncrono...")
            time.sleep(args.wait_after_simulate)

    if args.check or args.all:
        if not state:
            state = load_state(args.state_file)
        overall_ok = run_checks(client, state) and overall_ok

    if args.limits or args.all:
        if not state:
            state = load_state(args.state_file)
        overall_ok = run_limits(client, state) and overall_ok
        save_state(state, args.state_file)

    sys.exit(0 if overall_ok else 1)


if __name__ == "__main__":
    main()
