#!/usr/bin/env python3
"""
Extrator e importador de dados abertos oficiais para o catálogo do e-Patrimônio.

Fontes oficiais utilizadas (gratuitas, REST/JSON, sem API key):
  1. Compras.gov.br (CATMAT — MGI):
       - Grupo       <- /modulo-material/1_consultarGrupoMaterial
       - Subgrupo    <- /modulo-material/2_consultarClasseMaterial
       - Material    <- /modulo-material/3_consultarPdmMaterial (PDMs)
  2. Compras.gov.br (SICAF) + BrasilAPI (Receita Federal):
       - Fornecedor  <- /modulo-fornecedor/1_consultarFornecedor + /api/cnpj/v1/{cnpj}
  3. Tabela FIPE (Parallelum) + catálogo base de TI/Mobiliário/Climatização:
       - Marca       <- FIPE marcas + fabricantes corporativos
       - Modelo      <- FIPE modelos + modelos corporativos

Saídas geradas em `--out-dir` (padrão: scripts/data):
  - catalogo_dataset.json   Dataset estruturado baixado
  - catalogo_import.sql     Script SQL idempotente (PostgreSQL)

Com `--apply-docker`, aplica o SQL diretamente no container `postgres` do Docker Compose
e limpa o cache Redis para que a API passe a servir os novos dados imediatamente.

Exemplo de uso:
  python scripts/import_catalogo_dados_abertos.py --apply-docker
  python scripts/import_catalogo_dados_abertos.py --grupos 70,71,23 --uf MT --fornecedores 50 --apply-docker
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

COMPRAS_BASE = "https://dadosabertos.compras.gov.br"
FIPE_BASE = "https://parallelum.com.br/fipe/api/v1"
BRASILAPI_BASE = "https://brasilapi.com.br/api"

# Grupos CATMAT mais comuns para patrimônio permanente público:
# 23=Veículos, 41=Refrigeração/Ar-condicionado, 58=Comunicações,
# 65=Médico/Hospitalar, 66=Laboratório, 70=Informática/TIC,
# 71=Mobiliários, 73=Cozinha/Eletro, 74=Máquinas de Escritório
DEFAULT_GRUPOS = [23, 41, 58, 65, 66, 70, 71, 73, 74]

# Principais marcas de frota pública na Tabela FIPE (códigos oficiais FIPE carros)
DEFAULT_FIPE_MARCAS = {
    "21": "Fiat",
    "22": "Ford",
    "23": "GM - Chevrolet",
    "25": "Honda",
    "26": "Hyundai",
    "29": "Jeep",
    "41": "Mitsubishi",
    "43": "Nissan",
    "44": "Peugeot",
    "48": "Renault",
    "56": "Toyota",
    "59": "VW - VolksWagen",
}

# Marcas e modelos corporativos de TI, escritório, climatização e mobiliário
# (complemento ao catálogo genérico do CATMAT e aos veículos da FIPE)
CORPORATE_BRANDS_MODELS: dict[str, list[str]] = {
    "Dell": [
        "Latitude 5440", "Latitude 5540", "OptiPlex 7010 SFF",
        "OptiPlex 7410 All-in-One", "Monitor P2422H 24\"", "PowerEdge T350",
    ],
    "Lenovo": [
        "ThinkPad T14 Gen 4", "ThinkPad E14 Gen 5", "ThinkCentre M70q Tiny",
        "ThinkVision S24e-20 24\"", "ThinkSystem ST50 V2",
    ],
    "HP": [
        "ProBook 440 G10", "EliteDesk 800 G9 Mini", "LaserJet Pro M404dw",
        "LaserJet Managed E50145dn", "Monitor E24 G5 24\"",
    ],
    "Samsung": [
        "Monitor Essential S3 24\"", "Galaxy Tab S9 FE", "Smart TV Crystal UHD 55\"",
        "Ar-Condicionado WindFree Connect 12000 BTU",
    ],
    "LG": [
        "Monitor 24MP400-B 24\"", "Smart TV 4K 50UQ8050",
        "Ar-Condicionado Dual Inverter Voice 18000 BTU",
    ],
    "Epson": [
        "EcoTank L3250", "WorkForce Pro WF-C5890", "Projetor PowerLite E20",
        "Scanner WorkForce DS-530 II",
    ],
    "Brother": [
        "DCP-L5652DN Multifuncional Laser", "HL-L6402DW Impressora Laser",
        "ADS-2700W Scanner Profissional",
    ],
    "Intelbras": [
        "Switch SG 2404 MR L2+", "Nobreak DNB 1.5kVA", "Câmera VIP 1230 B G4",
        "Telefone IP TIP 125i", "Access Point AP 1350 AC-S",
    ],
    "Cisco": [
        "Catalyst 1000-24P-4G-L", "Catalyst 9200L-48P-4G", "ISR 1100-4G Router",
    ],
    "APC": [
        "Back-UPS 1200VA Bivolt", "Smart-UPS 3000VA Rack 2U",
    ],
    "Springer Midea": [
        "Split Hi-Wall AirVolution 12000 BTU", "Split Hi-Wall Xtreme Save 18000 BTU",
        "Split Piso Teto 36000 BTU", "Split Cassete 48000 BTU",
    ],
    "Consul": [
        "Refrigerador Frost Free CRM44AB 386L", "Frigobar CRC12CB 117L",
        "Bebedouro Eletrônico CJD42AB",
    ],
    "Cavaletti": [
        "Cadeira Giratória Yon 47101", "Cadeira Presidente Way Gamer/Office",
        "Longarina 3 Lugares Idea 4000",
    ],
    "Marelli": [
        "Estação de Trabalho Linha Platform 1400x700", "Armário Alto 2 Portas 1600mm",
        "Gaveteiro Volante 4 Gavetas",
    ],
}


def http_get_json(url: str, timeout: int = 20, retries: int = 3) -> Any:
    last_err: Exception | None = None
    for attempt in range(1, retries + 1):
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "curl/8.5.0", "Accept": "application/json"},
            )
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError, json.JSONDecodeError) as exc:
            last_err = exc
            if isinstance(exc, urllib.error.HTTPError) and exc.code in (400, 404):
                raise
            time.sleep(0.8 * attempt)
    raise RuntimeError(f"Falha ao consultar {url}: {last_err}")


def clean_text(text: str | None, max_len: int) -> str:
    if not text:
        return ""
    cleaned = re.sub(r"\s+", " ", text).strip()
    return cleaned[:max_len]


def sql_str(value: str | None) -> str:
    if value is None:
        return "NULL"
    escaped = value.replace("'", "''")
    return f"'{escaped}'"


def fetch_catmat(grupo_codes: list[int] | None, max_pdms_per_class: int) -> dict[str, Any]:
    print("[1/3] Baixando CATMAT (Grupos, Classes/Subgrupos e PDMs/Materiais) do Compras.gov.br...")
    grupos_resp = http_get_json(
        f"{COMPRAS_BASE}/modulo-material/1_consultarGrupoMaterial?pagina=1&tamanhoPagina=100&statusGrupo=true"
    )
    all_grupos = grupos_resp.get("resultado", [])
    if grupo_codes is not None:
        wanted = set(grupo_codes)
        grupos = [g for g in all_grupos if g.get("codigoGrupo") in wanted]
    else:
        grupos = all_grupos

    grupos_out: list[dict[str, Any]] = []
    subgrupos_out: list[dict[str, Any]] = []
    materiais_out: list[dict[str, Any]] = []

    seen_grupos: set[str] = set()
    seen_subgrupos: set[tuple[str, str]] = set()
    seen_materiais: set[tuple[str, str]] = set()

    for g in sorted(grupos, key=lambda x: x["codigoGrupo"]):
        cod_grupo = g["codigoGrupo"]
        nome_grupo = clean_text(g.get("nomeGrupo"), 255)
        if not nome_grupo or nome_grupo in seen_grupos:
            continue
        seen_grupos.add(nome_grupo)
        grupos_out.append({"codigo": cod_grupo, "descricao": nome_grupo})

        classes_url = (
            f"{COMPRAS_BASE}/modulo-material/2_consultarClasseMaterial"
            f"?pagina=1&tamanhoPagina=100&codigoGrupo={cod_grupo}&statusClasse=true"
        )
        classes_resp = http_get_json(classes_url)
        classes = classes_resp.get("resultado", [])
        print(f"  Grupo {cod_grupo:>2} ({nome_grupo[:45]}): {len(classes)} subgrupos")

        for c in sorted(classes, key=lambda x: x["codigoClasse"]):
            cod_classe = c["codigoClasse"]
            nome_classe = clean_text(c.get("nomeClasse"), 255)
            if not nome_classe or (nome_grupo, nome_classe) in seen_subgrupos:
                continue
            seen_subgrupos.add((nome_grupo, nome_classe))
            subgrupos_out.append({
                "codigo": cod_classe,
                "descricao": nome_classe,
                "grupo_descricao": nome_grupo,
            })

            page_size = max_pdms_per_class if max_pdms_per_class > 0 else 500
            pdms_url = (
                f"{COMPRAS_BASE}/modulo-material/3_consultarPdmMaterial"
                f"?pagina=1&tamanhoPagina={page_size}&codigoClasse={cod_classe}&statusPdm=true"
            )
            try:
                pdms_resp = http_get_json(pdms_url)
            except Exception as exc:
                print(f"    Aviso: erro ao buscar PDMs da classe {cod_classe}: {exc}")
                continue

            for p in pdms_resp.get("resultado", []):
                nome_pdm = clean_text(p.get("nomePdm"), 255)
                if not nome_pdm or (nome_classe, nome_pdm) in seen_materiais:
                    continue
                seen_materiais.add((nome_classe, nome_pdm))
                materiais_out.append({
                    "codigo": p.get("codigoPdm"),
                    "descricao": nome_pdm,
                    "subgrupo_descricao": nome_classe,
                })

    print(
        f"  -> CATMAT concluído: {len(grupos_out)} grupos, "
        f"{len(subgrupos_out)} subgrupos, {len(materiais_out)} materiais."
    )
    return {
        "grupos": grupos_out,
        "subgrupos": subgrupos_out,
        "materiais": materiais_out,
    }


def fetch_marcas_modelos(fipe_modelos_per_brand: int) -> dict[str, Any]:
    print("[2/3] Baixando Marcas e Modelos (Tabela FIPE + fabricantes corporativos)...")
    marcas_set: dict[str, list[str]] = {}

    for marca, modelos in CORPORATE_BRANDS_MODELS.items():
        marcas_set[clean_text(marca, 255)] = [clean_text(m, 255) for m in modelos]

    if fipe_modelos_per_brand > 0:
        for cod, nome_marca in DEFAULT_FIPE_MARCAS.items():
            marca_clean = clean_text(nome_marca, 255)
            try:
                resp = http_get_json(f"{FIPE_BASE}/carros/marcas/{cod}/modelos")
                modelos_raw = resp.get("modelos", [])
                seen_mod: set[str] = set()
                picked: list[str] = []
                for item in modelos_raw:
                    nome_mod = clean_text(item.get("nome"), 255)
                    if nome_mod and nome_mod not in seen_mod:
                        seen_mod.add(nome_mod)
                        picked.append(nome_mod)
                        if len(picked) >= fipe_modelos_per_brand:
                            break
                marcas_set.setdefault(marca_clean, []).extend(picked)
                print(f"  FIPE {marca_clean}: {len(picked)} modelos")
            except Exception as exc:
                print(f"  Aviso FIPE ({marca_clean}): {exc}")

    marcas_out = [{"descricao": m} for m in sorted(marcas_set.keys())]
    modelos_out = [
        {"descricao": mod, "marca_descricao": marca}
        for marca in sorted(marcas_set.keys())
        for mod in dict.fromkeys(marcas_set[marca])
    ]
    print(f"  -> Marcas/Modelos concluído: {len(marcas_out)} marcas, {len(modelos_out)} modelos.")
    return {"marcas": marcas_out, "modelos": modelos_out}


def fetch_fornecedores(uf: str, limit: int, enrich_brasilapi: bool) -> list[dict[str, Any]]:
    print(f"[3/3] Baixando Fornecedores PJ ativos do SICAF/Compras.gov.br (UF={uf}, limite={limit})...")
    fornecedores: list[dict[str, Any]] = []
    seen_cnpjs: set[str] = set()

    # porteEmpresaId: 1=ME, 3=EPP, 5=Demais (todos retornam PJ com CNPJ)
    for porte in (3, 1, 5):
        if len(fornecedores) >= limit:
            break
        page = 1
        while len(fornecedores) < limit and page <= 3:
            qs = urllib.parse.urlencode({
                "pagina": page,
                "tamanhoPagina": min(50, limit * 2),
                "ativo": "true",
                "uf": uf.upper(),
                "porteEmpresaId": porte,
            })
            try:
                resp = http_get_json(f"{COMPRAS_BASE}/modulo-fornecedor/1_consultarFornecedor?{qs}")
            except Exception as exc:
                print(f"  Aviso SICAF (porte={porte}, pág={page}): {exc}")
                break

            rows = resp.get("resultado", [])
            if not rows:
                break

            for row in rows:
                if len(fornecedores) >= limit:
                    break
                raw_cnpj = re.sub(r"\D", "", str(row.get("cnpj") or ""))
                if len(raw_cnpj) != 14 or raw_cnpj in seen_cnpjs:
                    continue

                razao = clean_text(row.get("nomeRazaoSocialFornecedor"), 150)
                if not razao:
                    continue
                fantasia = clean_text(row.get("nomeFantasia"), 150) or razao
                email = clean_text(row.get("email"), 150)
                telefone = clean_text(row.get("telefone"), 20) or None
                municipio = clean_text(row.get("nomeMunicipio"), 100) or "Cuiabá"
                uf_sigla = clean_text(row.get("ufSigla"), 2) or uf.upper()
                endereco = f"{municipio}/{uf_sigla}"
                bairro = "Centro"

                if enrich_brasilapi:
                    try:
                        b = http_get_json(f"{BRASILAPI_BASE}/cnpj/v1/{raw_cnpj}", timeout=10, retries=2)
                        razao = clean_text(b.get("razao_social"), 150) or razao
                        fantasia = clean_text(b.get("nome_fantasia"), 150) or fantasia
                        logr = clean_text(b.get("logradouro"), 180)
                        num = clean_text(b.get("numero"), 20)
                        if logr:
                            endereco = clean_text(f"{logr}, {num}" if num else logr, 255)
                        bairro_api = clean_text(b.get("bairro"), 100)
                        if bairro_api:
                            bairro = bairro_api
                        if not telefone:
                            tel_api = clean_text(b.get("ddd_telefone_1"), 20)
                            if tel_api:
                                telefone = tel_api
                        if not email:
                            email_api = clean_text(b.get("email"), 150)
                            if email_api:
                                email = email_api
                    except Exception:
                        pass

                if not email or "@" not in email:
                    email = f"contato+{raw_cnpj}@fornecedor.local"

                seen_cnpjs.add(raw_cnpj)
                fornecedores.append({
                    "razao_social": razao,
                    "nome_fantasia": fantasia,
                    "cnpj": raw_cnpj,
                    "email": email[:150],
                    "telefone": telefone[:20] if telefone else None,
                    "celular": None,
                    "contato": None,
                    "endereco": endereco[:255],
                    "bairro": bairro[:100],
                })
            page += 1

    print(f"  -> Fornecedores concluído: {len(fornecedores)} empresas PJ.")
    return fornecedores


def generate_sql(dataset: dict[str, Any], include_tx: bool = True,
                 include_catalogo: bool = True, include_fornecedores: bool = True) -> str:
    lines: list[str] = [
        "-- ==========================================================================",
        "-- Carga idempotente de catálogo a partir de Dados Abertos (CATMAT + FIPE + SICAF)",
        "-- Gerado por scripts/import_catalogo_dados_abertos.py",
        "-- ==========================================================================",
    ]
    if include_tx:
        lines.append("BEGIN;")

    if include_catalogo:
        lines.append("")
        lines.append("-- 1. Grupos (CATMAT)")
        for g in dataset["grupos"]:
            desc = sql_str(g["descricao"])
            lines.append(
                f"INSERT INTO catalogo_grupo (version, descricao) "
                f"SELECT 0, {desc} WHERE NOT EXISTS (SELECT 1 FROM catalogo_grupo WHERE descricao = {desc});"
            )

        lines.append("")
        lines.append("-- 2. Subgrupos / Classes (CATMAT)")
        for s in dataset["subgrupos"]:
            desc = sql_str(s["descricao"])
            g_desc = sql_str(s["grupo_descricao"])
            lines.append(
                f"INSERT INTO catalogo_subgrupo (version, descricao, grupo_id) "
                f"SELECT 0, {desc}, g.id FROM catalogo_grupo g WHERE g.descricao = {g_desc} "
                f"AND NOT EXISTS (SELECT 1 FROM catalogo_subgrupo WHERE descricao = {desc} AND grupo_id = g.id);"
            )

        lines.append("")
        lines.append("-- 3. Materiais / PDMs (CATMAT)")
        for m in dataset["materiais"]:
            desc = sql_str(m["descricao"])
            s_desc = sql_str(m["subgrupo_descricao"])
            lines.append(
                f"INSERT INTO catalogo_material (version, descricao, subgrupo_id) "
                f"SELECT 0, {desc}, s.id FROM catalogo_subgrupo s WHERE s.descricao = {s_desc} "
                f"AND NOT EXISTS (SELECT 1 FROM catalogo_material WHERE descricao = {desc} AND subgrupo_id = s.id) "
                f"LIMIT 1;"
            )

        lines.append("")
        lines.append("-- 4. Marcas (FIPE + fabricantes corporativos)")
        for mk in dataset["marcas"]:
            desc = sql_str(mk["descricao"])
            lines.append(
                f"INSERT INTO catalogo_marca (version, descricao) "
                f"SELECT 0, {desc} WHERE NOT EXISTS (SELECT 1 FROM catalogo_marca WHERE descricao = {desc});"
            )

        lines.append("")
        lines.append("-- 5. Modelos (FIPE + modelos corporativos)")
        for md in dataset["modelos"]:
            desc = sql_str(md["descricao"])
            mk_desc = sql_str(md["marca_descricao"])
            lines.append(
                f"INSERT INTO catalogo_modelo (version, descricao, marca_id) "
                f"SELECT 0, {desc}, m.id FROM catalogo_marca m WHERE m.descricao = {mk_desc} "
                f"AND NOT EXISTS (SELECT 1 FROM catalogo_modelo WHERE descricao = {desc} AND marca_id = m.id) "
                f"LIMIT 1;"
            )

    if include_fornecedores:
        lines.append("")
        lines.append("-- 6. Fornecedores (SICAF / Compras.gov.br + BrasilAPI)")
        for f in dataset["fornecedores"]:
            lines.append(
                "INSERT INTO catalogo_fornecedor "
                "(version, razao_social, nome_fantasia, cnpj, email, telefone, celular, contato, endereco, bairro) "
                f"VALUES (0, {sql_str(f['razao_social'])}, {sql_str(f['nome_fantasia'])}, "
                f"{sql_str(f['cnpj'])}, {sql_str(f['email'])}, {sql_str(f['telefone'])}, "
                f"{sql_str(f['celular'])}, {sql_str(f['contato'])}, "
                f"{sql_str(f['endereco'])}, {sql_str(f['bairro'])}) "
                "ON CONFLICT (cnpj) DO NOTHING;"
            )

    if include_tx:
        lines.append("")
        lines.append("COMMIT;")
    lines.append("")
    return "\n".join(lines)


def load_dotenv(env_path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    if not env_path.exists():
        return values
    for line in env_path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        values[k.strip()] = v.strip()
    return values


def apply_docker_sql(sql_path: Path, project_root: Path) -> None:
    env = load_dotenv(project_root / ".env")
    pg_user = env.get("POSTGRES_USER", "patrimonio")
    pg_db = env.get("POSTGRES_DB", "patrimonio")

    print(f"\nAplicando {sql_path} no container postgres (db={pg_db}, user={pg_user})...")
    sql_bytes = sql_path.read_bytes()
    res = subprocess.run(
        ["docker", "compose", "exec", "-T", "postgres", "psql", "-v", "ON_ERROR_STOP=1", "-U", pg_user, "-d", pg_db],
        input=sql_bytes,
        cwd=project_root,
        capture_output=True,
    )
    if res.returncode != 0:
        raise RuntimeError(
            f"Erro ao executar psql (exit {res.returncode}):\n{res.stderr.decode('utf-8', 'replace')}"
        )

    print("Limpando cache Redis (catálogo)...")
    subprocess.run(
        ["docker", "compose", "exec", "-T", "redis", "redis-cli", "FLUSHDB"],
        cwd=project_root,
        capture_output=True,
    )
    print("Importação aplicada com sucesso no PostgreSQL!")


def main() -> None:
    parser = argparse.ArgumentParser(description="Importa dados abertos oficiais para o catálogo do e-Patrimônio.")
    parser.add_argument(
        "--grupos",
        default=",".join(str(g) for g in DEFAULT_GRUPOS),
        help="Códigos de grupo CATMAT separados por vírgula ou 'all' para todos os 78 grupos.",
    )
    parser.add_argument(
        "--max-pdms-por-classe",
        type=int,
        default=25,
        help="Máximo de PDMs (materiais) por classe/subgrupo (0 = até 500 por classe).",
    )
    parser.add_argument("--uf", default="MT", help="UF dos fornecedores PJ no SICAF (padrão: MT).")
    parser.add_argument("--fornecedores", type=int, default=30, help="Quantidade de fornecedores PJ (padrão: 30).")
    parser.add_argument(
        "--sem-brasilapi",
        action="store_true",
        help="Não consultar BrasilAPI para enriquecer endereço/bairro dos fornecedores.",
    )
    parser.add_argument(
        "--fipe-modelos-por-marca",
        type=int,
        default=15,
        help="Quantidade de modelos FIPE por marca de veículo (0 para pular FIPE).",
    )
    parser.add_argument(
        "--out-dir",
        default="scripts/data",
        help="Diretório onde serão salvos catalogo_dataset.json e catalogo_import.sql.",
    )
    parser.add_argument(
        "--from-json",
        help="Reutiliza um catalogo_dataset.json já baixado sem consultar as APIs externas.",
    )
    parser.add_argument(
        "--export-liquibase",
        action="store_true",
        help="Exporta os seeds SQL para src/main/resources/db/changelog/seed/ (catalogo-seed.sql e catalogo-fornecedores-dev.sql).",
    )
    parser.add_argument(
        "--apply-docker",
        action="store_true",
        help="Executa o SQL gerado diretamente no container PostgreSQL do Docker Compose.",
    )
    args = parser.parse_args()

    project_root = Path(__file__).resolve().parent.parent
    out_dir = (project_root / args.out_dir).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    if args.from_json:
        dataset = json.loads(Path(args.from_json).read_text(encoding="utf-8"))
    else:
        grupo_codes = None if args.grupos.strip().lower() == "all" else [
            int(x.strip()) for x in args.grupos.split(",") if x.strip()
        ]
        catmat = fetch_catmat(grupo_codes, args.max_pdms_por_classe)
        marcas_modelos = fetch_marcas_modelos(args.fipe_modelos_por_marca)
        fornecedores = fetch_fornecedores(args.uf, args.fornecedores, not args.sem_brasilapi)
        dataset = {
            **catmat,
            **marcas_modelos,
            "fornecedores": fornecedores,
        }

    json_path = out_dir / "catalogo_dataset.json"
    sql_path = out_dir / "catalogo_import.sql"

    json_path.write_text(json.dumps(dataset, ensure_ascii=False, indent=2), encoding="utf-8")
    sql_path.write_text(generate_sql(dataset), encoding="utf-8")

    print(f"\nArquivos gerados:")
    print(f"  - {json_path}")
    print(f"  - {sql_path}")

    if args.export_liquibase:
        seed_dir = project_root / "src/main/resources/db/changelog/seed"
        seed_dir.mkdir(parents=True, exist_ok=True)
        cat_sql = seed_dir / "catalogo-seed.sql"
        forn_sql = seed_dir / "catalogo-fornecedores-dev.sql"
        cat_sql.write_text(
            generate_sql(dataset, include_tx=False, include_catalogo=True, include_fornecedores=False),
            encoding="utf-8",
        )
        forn_sql.write_text(
            generate_sql(dataset, include_tx=False, include_catalogo=False, include_fornecedores=True),
            encoding="utf-8",
        )
        print(f"  - {cat_sql}")
        print(f"  - {forn_sql}")

    if args.apply_docker:
        apply_docker_sql(sql_path, project_root)


if __name__ == "__main__":
    main()
