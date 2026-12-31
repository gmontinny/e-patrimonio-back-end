#!/usr/bin/env python3
"""
Extrator e importador de Entes Públicos oficiais (União, Estados e Municípios)
a partir das APIs abertas do Tesouro Nacional (SICONFI) e do IBGE (Localidades).

Fontes oficiais (gratuitas, REST/JSON, sem API key):
  1. SICONFI (Tesouro Nacional): https://apidatalake.tesouro.gov.br/ords/siconfi/tt/entes
     (fornece código IBGE, nome do ente, UF, esfera e CNPJ oficial do ente)
  2. IBGE Localidades: https://servicodados.ibge.gov.br/api/v1/localidades/estados
     (fornece o nome oficial completo de cada Unidade Federativa)

Exemplos de uso:
  python scripts/import_entes_siconfi.py --uf MT --export-liquibase
  python scripts/import_entes_siconfi.py --uf ALL --out-dir scripts/data
  python scripts/import_entes_siconfi.py --uf MT --apply-docker
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

SICONFI_ENTES_URL = "https://apidatalake.tesouro.gov.br/ords/siconfi/tt/entes"
IBGE_ESTADOS_URL = "https://servicodados.ibge.gov.br/api/v1/localidades/estados"

IBGE_CODIGO_PARA_UF: dict[str, str] = {
    "11": "RO", "12": "AC", "13": "AM", "14": "RR", "15": "PA", "16": "AP", "17": "TO",
    "21": "MA", "22": "PI", "23": "CE", "24": "RN", "25": "PB", "26": "PE", "27": "AL",
    "28": "SE", "29": "BA", "31": "MG", "32": "ES", "33": "RJ", "35": "SP", "41": "PR",
    "42": "SC", "43": "RS", "50": "MS", "51": "MT", "52": "GO", "53": "DF",
}


def fetch_json(url: str, timeout: int = 30) -> Any:
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/json",
            "User-Agent": "e-Patrimonio/1.0 (+SICONFI-IBGE-Importer)",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def map_esfera(esfera_raw: str | None) -> str | None:
    if not esfera_raw:
        return None
    v = esfera_raw.strip().upper()
    if v in ("M", "MUNICIPAL"):
        return "MUNICIPAL"
    if v in ("E", "D", "ESTADUAL"):
        return "ESTADUAL"
    if v in ("U", "F", "FEDERAL"):
        return "FEDERAL"
    return None


def format_cnpj(raw: str | None) -> str | None:
    if not raw:
        return None
    digits = re.sub(r"\D", "", str(raw))
    if not digits or len(digits) > 14:
        return None
    p = digits.zfill(14)
    return f"{p[0:2]}.{p[2:5]}.{p[5:8]}/{p[8:12]}-{p[12:14]}"


def format_nome(ente_raw: str, esfera: str, uf: str, estados_ibge: dict[str, str]) -> str:
    clean = ente_raw.strip()
    low = clean.lower()
    if esfera == "MUNICIPAL":
        if low.startswith(("prefeitura", "município", "municipio")):
            return clean[:150]
        return f"Prefeitura Municipal de {clean}"[:150]
    if esfera == "ESTADUAL":
        if uf == "DF":
            return "Governo do Distrito Federal"
        nome_uf = estados_ibge.get(uf, clean)
        if nome_uf.lower().startswith(("governo", "estado")):
            return nome_uf[:150]
        return f"Governo do Estado de {nome_uf}"[:150]
    return clean[:150]


def sql_escape(value: str) -> str:
    return value.replace("'", "''")


def coletar_entes(uf_filter: str) -> list[dict[str, str]]:
    uf_norm = uf_filter.strip().upper()
    todos = uf_norm == "ALL"

    estados_ibge: dict[str, str] = {}
    try:
        for st in fetch_json(IBGE_ESTADOS_URL):
            sigla = st.get("sigla")
            nome = st.get("nome")
            if sigla and nome:
                estados_ibge[str(sigla).upper()] = str(nome)
    except Exception as exc:
        print(f"[AVISO] Falha ao consultar IBGE estados ({exc}); usando nomes do SICONFI.", file=sys.stderr)

    payload = fetch_json(SICONFI_ENTES_URL, timeout=60)
    items = payload.get("items", []) if isinstance(payload, dict) else []

    seen_ibge: set[str] = set()
    seen_cnpj: set[str] = set()
    entes: list[dict[str, str]] = []

    for item in items:
        cod_ibge = str(item.get("cod_ibge") or "").strip()
        ente_raw = str(item.get("ente") or "").strip()
        esfera = map_esfera(item.get("esfera"))
        cnpj = format_cnpj(item.get("cnpj"))
        uf_item = str(item.get("uf") or "").strip().upper()

        if not cod_ibge or not ente_raw or not esfera or not cnpj:
            continue

        if esfera == "ESTADUAL" and (not uf_item or uf_item == "BR"):
            uf = IBGE_CODIGO_PARA_UF.get(cod_ibge, "")
        elif len(uf_item) == 2 and uf_item != "BR":
            uf = uf_item
        elif len(cod_ibge) >= 2 and cod_ibge[:2] in IBGE_CODIGO_PARA_UF:
            uf = IBGE_CODIGO_PARA_UF[cod_ibge[:2]]
        elif esfera == "FEDERAL":
            uf = "DF"
        else:
            uf = ""
        if len(uf) != 2:
            continue
        if not todos and uf != uf_norm:
            continue

        if cod_ibge in seen_ibge or cnpj in seen_cnpj:
            continue
        seen_ibge.add(cod_ibge)
        seen_cnpj.add(cnpj)

        entes.append({
            "nome": format_nome(ente_raw, esfera, uf, estados_ibge),
            "uf": uf,
            "codigo_ibge": cod_ibge,
            "esfera": esfera,
            "cnpj": cnpj,
        })

    ordem_esfera = {"FEDERAL": 0, "ESTADUAL": 1, "MUNICIPAL": 2}
    entes.sort(key=lambda e: (e["uf"], ordem_esfera.get(e["esfera"], 9), e["nome"]))
    return entes


def gerar_sql(entes: list[dict[str, str]], uf_filter: str) -> str:
    lines = [
        "-- ==========================================================================",
        f"-- SEED OFICIAL DE ENTES PÚBLICOS — SICONFI (Tesouro Nacional) + IBGE (UF={uf_filter})",
        f"-- Total de registros: {len(entes)}",
        "-- SQL idempotente (verifica duplicidade por codigo_ibge ou cnpj).",
        "-- ==========================================================================",
        "",
    ]
    for e in entes:
        nome = sql_escape(e["nome"])
        uf = sql_escape(e["uf"])
        ibge = sql_escape(e["codigo_ibge"])
        esfera = sql_escape(e["esfera"])
        cnpj = sql_escape(e["cnpj"])
        lines.append(
            "INSERT INTO ente (version, nome, uf, codigo_ibge, esfera, cnpj) "
            f"SELECT 0, '{nome}', '{uf}', '{ibge}', '{esfera}', '{cnpj}' "
            f"WHERE NOT EXISTS (SELECT 1 FROM ente WHERE codigo_ibge = '{ibge}' OR cnpj = '{cnpj}');"
        )
    lines.append("")
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description="Importador de Entes Públicos via SICONFI + IBGE.")
    parser.add_argument("--uf", default="MT", help="Sigla da UF (ex.: MT) ou ALL para todo o Brasil.")
    parser.add_argument("--out-dir", default="scripts/data", help="Diretório de saída para JSON/SQL.")
    parser.add_argument("--export-liquibase", action="store_true",
                        help="Exporta o SQL idempotente para src/main/resources/db/changelog/seed/entes-mt-seed.sql.")
    parser.add_argument("--apply-docker", action="store_true",
                        help="Aplica o SQL diretamente no container postgres do Docker Compose.")
    args = parser.parse_args()

    uf = args.uf.strip().upper()
    print(f"Consultando SICONFI + IBGE para UF={uf}...")
    entes = coletar_entes(uf)
    print(f"Coletados {len(entes)} entes públicos oficiais.")

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    json_path = out_dir / f"entes_{uf.lower()}.json"
    sql_path = out_dir / f"entes_{uf.lower()}.sql"

    sql_content = gerar_sql(entes, uf)
    json_path.write_text(json.dumps(entes, ensure_ascii=False, indent=2), encoding="utf-8")
    sql_path.write_text(sql_content, encoding="utf-8")
    print(f"Arquivos gerados: {json_path} e {sql_path}")

    if args.export_liquibase:
        seed_path = Path("src/main/resources/db/changelog/seed/entes-mt-seed.sql")
        seed_path.parent.mkdir(parents=True, exist_ok=True)
        seed_path.write_text(sql_content, encoding="utf-8")
        print(f"Seed Liquibase atualizado: {seed_path}")

    if args.apply_docker:
        print("Aplicando SQL no container PostgreSQL via docker compose...")
        proc = subprocess.run(
            ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "patrimonio", "-d", "patrimonio"],
            input=sql_content,
            text=True,
            encoding="utf-8",
            capture_output=True,
        )
        if proc.returncode != 0:
            print(f"[ERRO] Falha ao aplicar SQL no PostgreSQL:\n{proc.stderr}", file=sys.stderr)
            return proc.returncode
        print("SQL aplicado com sucesso no PostgreSQL!")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
