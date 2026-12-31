# e-Patrimônio — Back End

Migração do sistema legado de controle patrimonial para **Spring Boot 4.x** e **Java 25**, seguindo arquitetura **DDD** e maturidade REST nível 3 (HATEOAS).

---

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Runtime | Java 25 + Spring Boot 4.2.1 |
| Persistência relacional | PostgreSQL 17 + Spring Data JPA + LiquiBase |
| Persistência documental | MongoDB 8.0 (auditoria via AOP) |
| Cache / sessão | Redis 7.4 + Spring Cache Abstraction |
| Segurança | Spring Security + JWT (HMAC-SHA256) + Refresh Token |
| Secrets | HashiCorp Vault 1.17 |
| Relatórios Oficiais | JasperReports 7.1.1 (PDF + XLSX) + ECJ 3.47.0 (Java 25, sem SQL nos `.jrxml` — `JRBeanCollectionDataSource`) |
| Object Storage (Mídia/Anexos) | Silo (`pgsty/silo`, S3-compatible) + AWS SDK v2 (`software.amazon.awssdk:s3`) |
| Inteligência Patrimonial & IA | Neo4j 5 Community (`neo4j-java-driver`, CQRS opcional) + Agente IA plugável (**Ollama** local / **Google Gemini**) + Radar CGE + RAG Normativo |
| Observabilidade | Spring Boot Actuator (`/actuator/health`, `/actuator/prometheus`), Micrometer Prometheus, `X-Correlation-Id` + `MDC` |
| Documentação API | SpringDoc OpenAPI 3 (Swagger UI) |
| Mapeamento | Mapeamento manual (Request/Response DTOs nos controllers) |
| Geoespacial | Hibernate Spatial + JTS (PostGIS) |
| Testes | JUnit 5 + Testcontainers 1.20.4 (PostGIS + MongoDB + Redis + Silo + Neo4j) |
| Validação | Jakarta Validation (Bean Validation) |
| Hypermedia | Spring HATEOAS |
| Rate Limit | Bucket4j 8.10.1 + Redis (LettuceBasedProxyManager) |
| Build | Gradle 9 |
| Containers | Docker + Docker Compose |

---

## Arquitetura

```
br.com.gmontinny
├── domain/
│   ├── catalogo/         # Material, Modelo, Local, Subgrupo, Marca, Setor, Grupo, Secretaria, Fornecedor
│   ├── patrimonio/       # BemPatrimonial, Transferencia, Baixa, ParametroDepreciacao, LancamentoDepreciacao
│   │                    #   Ente, UnidadeGestora, InventarioAnual, TermoResponsabilidade
│   └── integracao/       # RemessaTce, CriticaValidacao, MapeamentoDominioTce
├── application/
│   ├── catalogo/         # CatalogoService, CatalogoStore
│   ├── identity/         # AuthService, AccountService, IdentityStore
│   ├── patrimonio/       # BemService, MovimentacaoService, DepreciacaoService, EnteService, TermoResponsabilidadeService, InventarioService
│   │                    #   + portas coesas: BemStore, MovimentacaoStore, DepreciacaoStore, EnteStore, TermoStore, InventarioStore
│   │                    #   + BemImovelService, DepreciacaoLoteService, AjusteValorContabilService, EnteImportacaoService
│   ├── integracao/       # ExportadorTcePort, IntegracaoStore, IntegracaoTceService
│   ├── relatorio/        # RelatorioService, RelatorioDtos, RelatorioRendererPort, FormatoRelatorio
│   └── storage/          # ArquivoStoragePort, MidiaValidator, MidiaService, DossiePdfService
├── infrastructure/
│   ├── persistence/      # JPA entities, JpaIdentityStore, JpaCatalogoStore, JpaPatrimonioStore, JpaIntegracaoStore
│   ├── audit/            # AuditEvent (MongoDB), AuditAspect (AOP), @Auditable, AuditWriter
│   ├── integracao/       # TceExporterRegistry, NacionalMcaspExporter, AplicMtExporter (+ XSD validator)
│   ├── relatorio/        # JasperRelatorioRenderer (compilação + cache JR7, estilo-mt.jrtx, PDF/XLSX)
│   ├── storage/          # SiloS3StorageAdapter (AWS SDK v2), InMemoryArquivoStorageAdapter
│   └── config/           # SecurityConfiguration, MongoConfig, RedisConfig, JpaTransactionConfig, OpenApiConfig
└── ports/
    └── http/
        ├── catalogo/     # Controllers + DTOs do catálogo (9 controllers)
        ├── patrimonio/   # BemPatrimonialController, BemMidiaController, TransferenciaController, BaixaController,
        │                #   DepreciacaoController, EnteController, InventarioController,
        │                #   TermoResponsabilidadeController
        ├── integracao/   # IntegracaoTceController
        ├── relatorio/    # RelatorioController (/api/v1/relatorios)
        └── identity/     # AuthController, AccountController, RoleController, RecursoController, PermissaoController, GlobalExceptionHandler
```

---

## Pré-requisitos

- Java 25+
- Docker e Docker Compose
- (Opcional) HashiCorp Vault para ambientes além do desenvolvimento local

---

## Configuração local

### 1. Variáveis de ambiente

Copie o arquivo de exemplo e preencha os valores:

```bash
cp .env.example .env
```

| Variável | Descrição |
|---|---|
| `APP_PORT` | Porta HTTP da aplicação no host (padrão: `8080`) |
| `POSTGRES_PORT` | Porta do PostgreSQL publicada em `127.0.0.1` (padrão: `5432`) |
| `POSTGRES_DB` | Nome do banco PostgreSQL |
| `POSTGRES_USER` | Usuário do PostgreSQL |
| `POSTGRES_PASSWORD` | Senha do PostgreSQL |
| `MONGO_PORT` | Porta do MongoDB publicada em `127.0.0.1` (padrão: `27017`) |
| `MONGO_DATABASE` | Nome do banco MongoDB |
| `MONGO_ROOT_USERNAME` | Usuário root do MongoDB |
| `MONGO_ROOT_PASSWORD` | Senha root do MongoDB (suporta caracteres especiais como `@` e `:` sem URL-encoding) |
| `REDIS_PORT` | Porta do Redis publicada em `127.0.0.1` (padrão: `6379`) |
| `AUTH_JWT_SECRET_BASE64` | Chave HMAC-SHA256 em Base64 (mínimo 32 bytes) — usada como fallback em dev e sobrescrita pelo Vault em produção (`secret/gmontinny`) |
| `VAULT_PORT` | Porta do HashiCorp Vault publicada em `127.0.0.1` (padrão: `8200`) |
| `VAULT_TOKEN` | Token do HashiCorp Vault (injetado como `SPRING_CLOUD_VAULT_TOKEN` no Docker Compose) |
| `CORS_ALLOWED_ORIGINS` | Origens CORS permitidas (ex.: `https://patrimonio.municipio.gov.br`) |
| `SPRING_LIQUIBASE_CONTEXTS` | Contexto Liquibase (`dev` no Docker Compose carrega catálogo base + amostra de fornecedores; use `prod` em produção para pular fornecedores de dev) |
| `SILO_API_PORT` / `SILO_CONSOLE_PORT` | Portas do Silo (API S3 `9000` e Console Web `9001` em `127.0.0.1`) |
| `SILO_BUCKET` | Bucket S3 utilizado para fotos e anexos (padrão: `epatrimonio`) |
| `SILO_ACCESS_KEY` / `SILO_SECRET_KEY` | Credenciais S3 do Silo (sobrescritas pelo Vault em produção via `storage.silo.*`) |
| `AI_PROVIDER` | Provedor do Agente IA: `ollama` (local), `gemini` (Google Cloud) ou `disabled` (padrão) |
| `OLLAMA_BASE_URL` / `OLLAMA_CHAT_MODEL` / `OLLAMA_VISION_MODEL` | Endpoint e modelos locais do Ollama (perfil opcional `--profile inteligencia`) |
| `GEMINI_API_KEY` / `GEMINI_CHAT_MODEL` / `GEMINI_FAST_MODEL` | Credencial (via Vault em produção) e modelos Google Gemini (`gemini-2.5-pro` / `gemini-2.5-flash`) |
| `NEO4J_ENABLED` / `NEO4J_URI` / `NEO4J_USERNAME` / `NEO4J_PASSWORD` | Ativa projeção analítica CQRS no Neo4j (`false` por padrão — degradação graciosa) |

Gerar uma chave JWT segura:

```bash
openssl rand -base64 32
```

### 2. Subir os serviços de infraestrutura

```bash
docker compose up -d postgres mongodb redis vault
```

### 3. Executar a aplicação

```bash
./gradlew bootRun
```

O LiquiBase aplicará todas as migrations automaticamente na primeira execução.

### 4. (Opcional) Atualizar/regerar seeds do catálogo a partir de Dados Abertos

O catálogo inicial já é **versionado no Liquibase** e aplicado automaticamente na subida:
- `catalogo-seed-1` (`context: "!test"` → [catalogo-seed.sql](src/main/resources/db/changelog/seed/catalogo-seed.sql)): 9 grupos CATMAT de bens permanentes, 88 subgrupos, 1.372 materiais (PDMs), 26 marcas e 233 modelos (Tabela FIPE + fabricantes corporativos).
- `catalogo-seed-fornecedores-dev` (`context: "dev"` → [catalogo-fornecedores-dev.sql](src/main/resources/db/changelog/seed/catalogo-fornecedores-dev.sql)): amostra de 30 fornecedores PJ ativos (SICAF/MT + BrasilAPI) — ignorada em produção quando `SPRING_LIQUIBASE_CONTEXTS=prod`.
- Nos testes (`./gradlew test`), `spring.liquibase.contexts=test` desabilita os seeds para manter a suíte rápida e isolada.

Para atualizar os dados a partir das APIs oficiais (**Compras.gov.br**, **FIPE** e **BrasilAPI**), use [import_catalogo_dados_abertos.py](scripts/import_catalogo_dados_abertos.py):

```bash
# Regerar os arquivos SQL versionados no Liquibase
python scripts/import_catalogo_dados_abertos.py --export-liquibase

# Ou baixar e aplicar diretamente no PostgreSQL do Docker Compose (limpando o cache Redis)
python scripts/import_catalogo_dados_abertos.py --grupos 70,71,23 --uf MT --fornecedores 50 --apply-docker
```

---

## Primeiro Acesso — Usuário Administrador

O banco sobe com um usuário administrador pré-cadastrado via Liquibase (changesets `auth-seed-1` a `auth-seed-4`, contexto `!test`).

| Campo | Valor |
|---|---|
| CPF | `00000000000` |
| Senha | `password` |
| Email | `admin@epatrimonio.local` |
| ID | `00000000-0000-0000-0000-000000000001` |

O admin possui permissão total (`inserir + consultar + alterar + excluir`) em todos os 9 recursos: `accounts`, `roles`, `recursos`, `permissoes`, `catalogo`, `patrimonio`, `integracao_tce`, `relatorios`, `inteligencia`.

> **Troque a senha imediatamente após o primeiro login:**
> `PUT /api/v1/accounts/00000000-0000-0000-0000-000000000001/password`

---

## Banco de dados

O schema é gerenciado inteiramente pelo **LiquiBase**. Não execute DDL manual.

```
src/main/resources/db/changelog/
├── db.changelog-master.yaml        # Identidade: auth_user, auth_refresh_token,
│                                   #   auth_role, auth_recurso, auth_permissao
│                                   #   auth-seed-1/2/3: role ADMIN, usuário admin inicial e permissões totais
├── catalogo.yaml                   # Catálogo: material, modelo, local, subgrupo, marca, setor,
│                                   #   grupo, secretaria, fornecedor (+ PostGIS)
│                                   #   catalogo-seed-1 (!test) e catalogo-seed-fornecedores-dev (dev)
├── seed/
│   ├── catalogo-seed.sql           # 9 grupos, 88 subgrupos, 1.372 materiais (CATMAT), 26 marcas, 233 modelos
│   └── catalogo-fornecedores-dev.sql  # 30 fornecedores PJ ativos (SICAF/MT + BrasilAPI) — somente contexto `dev`
├── patrimonio.yaml                 # Patrimônio: bem_patrimonial, transferencia_bem, baixa_bem,
│                                   #   parametro_depreciacao, lancamento_depreciacao
│                                   #   + patrimonio-6: geometry(Point,4326) + índices GIST
│                                   #   + ente, unidade_gestora, inventario_anual,
│                                   #     inventario_item, termo_responsabilidade
└── integracao.yaml                 # Integração TCE: tce_mapeamento_dominio, remessa_tce
```

> **Conexão externa via DataGrip / DBeaver / Compass (Docker local):**
> - **PostgreSQL:** `jdbc:postgresql://localhost:5432/patrimonio` (usuário/senha do `.env`).
> - **MongoDB:** `mongodb://localhost:27017/patrimonio?authSource=admin` com autenticação **User & Password / SCRAM-SHA-256** (`admin` + `MONGO_ROOT_PASSWORD` do `.env`).
> - **Redis:** `localhost:6379`.

### Modelo de identidade (espelho do legado)

| Tabela | Espelho legado | Descrição |
|---|---|---|
| `auth_user` | `Usuario` | cpf, nome, email, imagem, data_cadastro, role_id |
| `auth_role` | `tipousuario` | Perfil de acesso (nome, descricao) |
| `auth_recurso` | `Tabela` | Recurso protegido (nome, descricao, ordem, icone, url) |
| `auth_permissao` | `Permissao` | pode_inserir, pode_consultar, pode_alterar, pode_excluir |
| `auth_refresh_token` | — | Rotação de refresh tokens |

Todas as tabelas possuem coluna `version` para **controle de concorrência otimista**.

---

## Segurança

- Autenticação via **CPF + senha** → retorna `accessToken` (JWT, 15 min) + `refreshToken` (7 dias)
- Refresh token com **rotação automática** — token consumido é invalidado imediatamente
- **Blacklist Redis**: chave `blacklist:<userId>` gravada no logout com TTL de 15 min — access token rejeitado imediatamente
- Permissões granulares por recurso: **pode_inserir / pode_consultar / pode_alterar / pode_excluir**
- Todos os endpoints protegidos com `@PreAuthorize` via SpEL: `@accountService.allowedByNome(...)`
- Senhas armazenadas com **BCrypt**; parâmetros sensíveis mascarados com `[REDACTED]` na auditoria MongoDB
- **Rate Limit distribuído** via Bucket4j + Redis: 100 req/min por IP, resposta `429` com `Retry-After`
- Secrets de produção gerenciados pelo **Vault** — ativo no Docker Compose (`SPRING_CLOUD_VAULT_ENABLED=true`), provisionado via `scripts/vault-provision.sh`
- `usuarioId` do operador extraído **exclusivamente do JWT** (UUID `String`) — nunca aceito no payload do cliente
- Bem tombado **não pode ser excluído fisicamente** — DELETE bloqueado por invariante de serviço (422)
- **CORS** configurável via `CORS_ALLOWED_ORIGINS` — default `http://localhost:4200`

---

## Tratamento de Erros (RFC 9457)

Todos os erros retornam `ProblemDetail` com `type` URI:

| Status | Tipo | Situação |
|---|---|---|
| `401` | `credenciais-invalidas` | CPF/senha incorretos ou token inválido/expirado |
| `403` | `acesso-negado` | Sem permissão para o recurso |
| `404` | `nao-encontrado` | Entidade não existe |
| `409` | `conflito-versao` | Concorrência otimista — recarregue e tente novamente |
| `409` | `ja-cadastrado` | Recurso já existe (bem, serial, baixa duplicada) |
| `422` | `dados-invalidos` | Bean Validation falhou — lista de campos com erro |
| `422` | `operacao-invalida` | Invariante de domínio violada (bem baixado, etc.) |
| `429` | — | Rate limit excedido — header `Retry-After` indica segundos |

---

## Cache (Redis)

| Cache | TTL | Invalidação |
|---|---|---|
| `roles` | 1 hora | `@CacheEvict` em criar/alterar/remover role |
| `recursos` | 1 hora | `@CacheEvict` em criar/alterar/remover recurso |
| `permissoes` | 5 minutos | `@CacheEvict(key="#userId")` em set/remove permissão |
| `subgrupos` | 1 hora | `@CacheEvict(allEntries)` em criar/alterar/remover |
| `marcas` | 1 hora | idem |
| `setores` | 1 hora | idem |
| `materiais` | 1 hora | idem |
| `modelos` | 1 hora | idem |
| `locais` | 1 hora | idem |

Quando Redis está indisponível, `NoOpCacheManager` assume automaticamente (fail-open).

---

## Auditoria (MongoDB)

Eventos de negócio são capturados via **AOP** (`@Auditable`) e persistidos no MongoDB de forma assíncrona. Cada documento registra: `userId`, `operacao`, `recurso`, `payload`, `timestamp`.

Operações auditadas: criar/alterar/remover em accounts, roles, recursos, permissões, todos os itens do catálogo, transferências, baixas e configurações/apurações de depreciação de bens patrimoniais.

---

## API

Após subir a aplicação:

```
http://localhost:8080/swagger-ui.html
```

A documentação OpenAPI 3 (`OpenApiConfig`) organiza os endpoints em **8 seletores** no dropdown **Select a definition**:

- **0. Todos os Endpoints** (visão completa padrão — `/api/v1/**`)
- **1. Autenticação** (`/api/v1/auth/**`)
- **2. Contas e Identidade** (`/api/v1/accounts/**`, `/api/v1/roles/**`, `/api/v1/recursos/**`)
- **3. Catálogo** (`/api/v1/catalogo/**`)
- **4. Patrimônio** (`/api/v1/patrimonio/**`)
- **5. Integração TCE** (`/api/v1/integracao/tce/**`)
- **6. Relatórios Oficiais** (`/api/v1/relatorios/**`)
- **7. Inteligência Patrimonial & IA** (`/api/v1/inteligencia/**`)

Todos os 20 controllers e DTOs possuem `@Tag`, `@Operation`, `@Parameter`, `@Schema` (com descrições, valores permitidos e exemplos reais para *Try it out*) e respostas padronizadas (`200`/`201`/`204` + erros `ProblemDetail` RFC 9457 `401`, `403`, `404`, `409`, `422` e `429` com `Retry-After`). Os endpoints públicos (`/api/v1/auth/login` e `/api/v1/auth/refresh`) são marcados sem exigência de Bearer token.

### Autenticação

| Método | Path | Descrição |
|---|---|---|
| `POST` | `/api/v1/auth/login` | CPF + senha → access token + refresh token |
| `POST` | `/api/v1/auth/refresh` | Renova access token (rotação do refresh) |
| `POST` | `/api/v1/auth/logout` | Revoga refresh token + blacklist no Redis |
| `POST` | `/api/v1/auth/forgot-password` | Solicita recuperação segura de senha (`202 Accepted`, token 15 min no Redis + SMTP) |
| `POST` | `/api/v1/auth/reset-password` | Redefine senha com token de uso único, incrementa `version` e revoga refresh tokens |

### Contas e Identidade

| Método | Path | Permissão exigida |
|---|---|---|
| `GET` | `/api/v1/accounts` | `accounts:consultar` |
| `POST` | `/api/v1/accounts` | `accounts:inserir` |
| `GET` | `/api/v1/accounts/{id}` | `accounts:consultar` |
| `PUT` | `/api/v1/accounts/{id}` | `accounts:alterar` |
| `PUT` | `/api/v1/accounts/{id}/password` | `accounts:alterar` |
| `PUT` | `/api/v1/accounts/{id}/status` | `accounts:alterar` |
| `PUT/GET` | `/api/v1/accounts/{id}/imagem` | `accounts:alterar` / `accounts:consultar` (avatar no Silo S3) |
| `GET/POST/PUT/DELETE` | `/api/v1/roles/**` | `roles:*` |
| `GET/POST/PUT/DELETE` | `/api/v1/recursos/**` | `recursos:*` |
| `GET/PUT/DELETE` | `/api/v1/accounts/{id}/permissoes/**` | `permissoes:*` |

### Catálogo

Todos os endpoints de catálogo exigem permissão no recurso `catalogo`.

| Método | Path |
|---|---|
| `GET/POST` | `/api/v1/catalogo/grupos` |
| `PUT/DELETE` | `/api/v1/catalogo/grupos/{id}` |
| `GET/POST` | `/api/v1/catalogo/subgrupos` |
| `PUT/DELETE` | `/api/v1/catalogo/subgrupos/{id}` |
| `GET/POST` | `/api/v1/catalogo/marcas` |
| `PUT/DELETE` | `/api/v1/catalogo/marcas/{id}` |
| `GET/POST` | `/api/v1/catalogo/secretarias` |
| `PUT/DELETE` | `/api/v1/catalogo/secretarias/{id}` |
| `GET/POST` | `/api/v1/catalogo/setores` |
| `PUT/DELETE` | `/api/v1/catalogo/setores/{id}` |
| `GET/POST` | `/api/v1/catalogo/materiais` |
| `PUT/DELETE` | `/api/v1/catalogo/materiais/{id}` |
| `GET/POST` | `/api/v1/catalogo/modelos` |
| `PUT/DELETE` | `/api/v1/catalogo/modelos/{id}` |
| `GET/POST` | `/api/v1/catalogo/locais` |
| `PUT/DELETE` | `/api/v1/catalogo/locais/{id}` |
| `PATCH` | `/api/v1/catalogo/locais/{id}/coordenada` |
| `GET/POST` | `/api/v1/catalogo/fornecedores` |
| `PUT/DELETE` | `/api/v1/catalogo/fornecedores/{id}` |

Todas as respostas seguem **HATEOAS nível 3** com `_links`.

---

### Patrimônio

Todos os endpoints de patrimônio exigem permissão no recurso `patrimonio`.

| Método | Path | Descrição |
|---|---|---|
| `GET` | `/api/v1/patrimonio/bens` | Lista todos os bens |
| `POST` | `/api/v1/patrimonio/bens` | Cadastra novo bem |
| `GET` | `/api/v1/patrimonio/bens/{id}` | Busca bem por número de tombamento |
| `PUT` | `/api/v1/patrimonio/bens/{id}` | Altera bem (impede se baixado) |
| `DELETE` | `/api/v1/patrimonio/bens/{id}` | Remove bem (bloqueado se tombado/baixado) |
| `PUT/GET/DELETE` | `/api/v1/patrimonio/bens/{id}/imagem` | Upload/visualização/remoção da foto principal do bem (Silo S3, magic bytes, até 2 MB) |
| `POST/GET` | `/api/v1/patrimonio/bens/{id}/anexos` | Upload (PDF/imagem até 10 MB, SHA-256) e listagem cronológica de anexos documentais |
| `GET/DELETE` | `/api/v1/patrimonio/bens/{id}/anexos/{anexoId}/download` | Download autenticado / remoção (bloqueada se bem baixado ou probatório) |
| `GET` | `/api/v1/patrimonio/bens/{id}/anexos/dossie-pdf` | Gera Dossiê PDF Unificado (ficha JasperReports + anexos PDF, não-destrutivo) |
| `GET` | `/api/v1/patrimonio/bens/proximos` | Busca bens georreferenciados por raio (`ST_DWithin`) em GeoJSON `FeatureCollection` |
| `POST` | `/api/v1/patrimonio/depreciacao/lote` | Apuração mensal em lote por UG com trava distribuída no Redis |
| `GET/PUT` | `/api/v1/patrimonio/depreciacao/tabelas-padrao` | Tabela parametrizável de vida útil e residual por Ente + Conta PCASP |
| `GET/POST` | `/api/v1/patrimonio/bens/{bemId}/ajustes-valor` | Reavaliação, Impairment e Reversão (recálculo prospectivo NBC TSP 07) |
| `GET/POST/PUT` | `/api/v1/patrimonio/imoveis` | Cadastro de bens imóveis (matrícula, CAR/SIGEF, situação fundiária) |
| `PUT` | `/api/v1/patrimonio/imoveis/{bemId}/geometria` | Atualiza `MultiPolygon` PostGIS (`ST_IsValid`) e calcula `area_geodesica_m2` (`ST_Area`) |
| `GET` | `/api/v1/patrimonio/imoveis/{bemId}/sobreposicoes` | Detecta sobreposição espacial com outros imóveis públicos (`ST_Intersects`) |
| `GET` | `/api/v1/patrimonio/imoveis/geojson` | Exporta imóveis em GeoJSON `FeatureCollection` (MapLibre GL JS / Native) |
| `GET` | `/api/v1/patrimonio/bens/{id}/transferencias` | Histórico de transferências |
| `POST` | `/api/v1/patrimonio/bens/{id}/transferencias` | Executa transferência de local |
| `GET` | `/api/v1/patrimonio/bens/{id}/baixa` | Consulta baixa do bem |
| `POST` | `/api/v1/patrimonio/bens/{id}/baixa` | Executa baixa do bem |
| `GET` | `/api/v1/patrimonio/bens/{id}/depreciacao/parametros` | Consulta parâmetros de depreciação |
| `PUT` | `/api/v1/patrimonio/bens/{id}/depreciacao/parametros` | Configura/atualiza parâmetros |
| `POST` | `/api/v1/patrimonio/bens/{id}/depreciacao/apurar` | Apura depreciação de uma competência |
| `GET` | `/api/v1/patrimonio/bens/{id}/depreciacao/historico` | Histórico de lançamentos |
| `GET` | `/api/v1/patrimonio/bens/{id}/depreciacao/simulacao` | Simula depreciação completa (sem persistir) |
| `GET` | `/api/v1/patrimonio/bens/{id}/termos` | Histórico de termos de responsabilidade |
| `POST` | `/api/v1/patrimonio/bens/{id}/termos` | Emite termo de responsabilidade |
| `PATCH` | `/api/v1/patrimonio/bens/{id}/termos/vigente/encerrar` | Encerra termo vigente |
| `GET` | `/api/v1/patrimonio/entes` | Lista entes |
| `POST` | `/api/v1/patrimonio/entes` | Cadastra ente |
| `GET` | `/api/v1/patrimonio/entes/{id}` | Busca ente |
| `PUT` | `/api/v1/patrimonio/entes/{id}` | Atualiza ente existente (com `@Version`) |
| `POST` | `/api/v1/patrimonio/entes/importar?uf=MT` | Importação oficial idempotente de entes públicos via SICONFI + IBGE (`uf=MT` ou `ALL`) |
| `GET` | `/api/v1/patrimonio/entes/{id}/unidades-gestoras` | Lista UGs do ente |
| `POST` | `/api/v1/patrimonio/entes/{id}/unidades-gestoras` | Cadastra UG no ente |
| `PUT` | `/api/v1/patrimonio/entes/{enteId}/unidades-gestoras/{ugId}` | Atualiza UG existente (com `@Version`) |
| `POST` | `/api/v1/patrimonio/inventarios` | Cria inventário anual |
| `GET` | `/api/v1/patrimonio/inventarios` | Lista inventários paginados (`PagedModel`) por UG e exercício |
| `GET` | `/api/v1/patrimonio/inventarios/{id}` | Busca inventário |
| `PATCH` | `/api/v1/patrimonio/inventarios/{id}/iniciar` | Inicia inventário |
| `PATCH` | `/api/v1/patrimonio/inventarios/{id}/encerrar` | Encerra inventário |
| `POST` | `/api/v1/patrimonio/inventarios/{id}/itens` | Registra item no inventário |
| `GET` | `/api/v1/patrimonio/inventarios/{id}/itens` | Lista itens do inventário |

Todas as respostas seguem **HATEOAS nível 3** com `_links`.

---

### Integração TCE

Todos os endpoints exigem permissão no recurso `integracao_tce`.

| Método | Path | Descrição |
|---|---|---|
| `GET` | `/api/v1/integracao/tce/layouts` | Lista adaptadores disponíveis (tceCodigo + layoutVersao) |
| `GET` | `/api/v1/integracao/tce/remessas` | Lista remessas paginadas (`PagedModel`) por ente/UG |
| `GET/POST/PUT` | `/api/v1/integracao/tce/mapeamentos` | CRUD da tabela De-Para de domínios TCE sem redeploy |
| `POST` | `/api/v1/integracao/tce/remessas/pre-validar` | Pré-valida dados sem persistir — retorna lista de críticas |
| `POST` | `/api/v1/integracao/tce/remessas` | Gera e persiste remessa (bloqueia se houver crítica ERRO) |
| `GET` | `/api/v1/integracao/tce/remessas/{id}` | Metadados da remessa (status, hash, protocolo) |
| `GET` | `/api/v1/integracao/tce/remessas/{id}/arquivo` | Download do arquivo gerado (ZIP ou JSON) |
| `PATCH` | `/api/v1/integracao/tce/remessas/{id}/protocolo` | Registra protocolo TCE (ENVIADA → ACEITA) |

Todas as respostas seguem **HATEOAS nível 3** com `_links`.

---

### Relatórios Oficiais (JasperReports 7.1.1 — PDF e XLSX)

Todos os endpoints exigem permissão `relatorios:consultar`, aceitam `?formato=PDF|XLSX` e `?download=false|true`, emitem o cabeçalho `X-Report-Verification-Code` (hash SHA-256 de 12 caracteres impresso no rodapé) e são auditados no MongoDB (`EMITIR_RELATORIO`). Os 11 templates `.jrxml` em `src/main/resources/reports/` não contêm SQL — são preenchidos exclusivamente via `JRBeanCollectionDataSource` a partir de coleções JavaBeans montadas pelo `RelatorioService`, com identidade visual do Governo de Mato Grosso (`estilo-mt.jrtx` + `brasao.png`).

| Método | Path | Descrição |
|---|---|---|
| `GET` | `/api/v1/relatorios/patrimonio/{tipo}` | Bens patrimoniais (`analitico`, `sintetico` ou `simplificado`) com filtros de UG, secretaria, setor, local, situação e conta PCASP |
| `GET` | `/api/v1/relatorios/transferencias/{tipo}` | Movimentações patrimoniais (`analitico` ou `sintetico`) por período, bem ou local |
| `GET` | `/api/v1/relatorios/transferencias/{transferenciaId}/termo` | Termo formal de transferência com origem, destino, geolocalização e campos de assinatura |
| `GET` | `/api/v1/relatorios/baixas/{tipo}` | Bens baixados (`analitico` ou `sintetico`) por período e modalidade legal |
| `GET` | `/api/v1/relatorios/bens/{bemId}/termo-responsabilidade` | Termo de Responsabilidade e Guarda (Decreto MT nº 194/2015) com assinaturas |
| `GET` | `/api/v1/relatorios/depreciacao/pcasp` | Demonstrativo contábil de depreciação agrupado por conta PCASP (FIPLAN / APLIC) |
| `GET` | `/api/v1/relatorios/inventarios/{inventarioId}/conclusivo` | Relatório conclusivo de inventário anual com indicadores e assinaturas da comissão |
| `GET` | `/api/v1/relatorios/imoveis/analitico` | Relatório analítico de bens imóveis georreferenciados (matrícula, situação fundiária, áreas e valor contábil) |

---

### Inteligência Patrimonial & IA (Radar CGE + Neo4j GraphRAG + Ollama / Gemini)

Todos os endpoints exigem permissão no recurso `inteligencia`, respeitam governança **Human-in-the-Loop** (apenas leitura — zero mutações autônomas), mascaramento LGPD de CPFs antes do LLM, rate limit dedicado de IA e auditoria na coleção MongoDB `ai_audit_events`. Para subir os containers opcionais de Neo4j e Ollama: `docker compose --profile inteligencia up -d`.

| Método | Path | Descrição |
|---|---|---|
| `GET` | `/api/v1/inteligencia/status` | Provedor IA ativo (`ollama\|gemini\|disabled`), status Neo4j e governança |
| `GET` | `/api/v1/inteligencia/alertas` | Alertas determinísticos do Radar CGE (baixas precoces, ciclos, GPS > 500m, outliers, imóveis, inventário) |
| `GET` | `/api/v1/inteligencia/grafo/subgrafo` | Subgrafo analítico de um bem (`AccessMode.READ` no Neo4j) |
| `GET` | `/api/v1/inteligencia/grafo/ciclos-transferencia` | Detecta ciclos `A → B → C → A` (Cypher ou fallback determinístico) |
| `GET` | `/api/v1/inteligencia/grafo/redes-baixa` | Detecta redes recorrentes Fornecedor × Servidor × Baixa |
| `POST` | `/api/v1/inteligencia/grafo/ressincronizar` | Reconstrói a projeção CQRS no Neo4j a partir do PostgreSQL (`inteligencia:alterar`) |
| `POST` | `/api/v1/inteligencia/ia/chat` | Copiloto patrimonial com GraphRAG + RAG normativo (Decreto MT 194/2015, NBC TSP 07, MCASP, APLIC) |
| `POST` | `/api/v1/inteligencia/ia/classificar-pcasp` | Sugere conta PCASP, vida útil e residual (MCASP / NBC TSP 07) |
| `POST` | `/api/v1/inteligencia/ia/extrair-nf` | Extração multimodal de Nota Fiscal (upload PDF/imagem ou `anexoId` do Silo) |
| `POST` | `/api/v1/inteligencia/ia/minuta` | Minuta formal assistida (`ATA_INVENTARIO`, `PARECER_BAIXA`, `NOTA_TECNICA_ANOMALIA`) |

---

## Build e testes

```bash
# Compilar
./gradlew build

# Testes unitários (H2) + testes de integração (Testcontainers: PostGIS + MongoDB — requer Docker)
./gradlew test

# Gerar JAR
./gradlew bootJar
```

Os testes cobrem: autenticação JWT, rotação de refresh token, blacklist de logout, controle de permissões, concorrência otimista, validação de domínio do catálogo, BemPatrimonial (baixa, transferência, invariantes, DELETE físico bloqueado), Transferencia (validações, coordenadas), Baixa (unicidade, invariantes de domínio), Depreciacao (parâmetros, taxa mensal, valor líquido, idempotência, fechamento exato na última parcela), RemessaTce (ciclo de vida, transições, críticas, mapeamentos) e testes de integração com Testcontainers: PostGIS (colunas `geometry`, índices GIST, tabelas TCE), depreciação em lote (idempotência, fechamento exato, bem baixado bloqueado, simulação completa) e integração TCE (layouts, pré-validação, geração de remessa, ciclo de protocolo).

---

## Deploy com Docker

```bash
# 1. Subir a infraestrutura e aguardar o healthcheck do Vault e do PostgreSQL
docker compose up -d postgres mongodb redis vault

# 2. (Opcional em dev / obrigatório em produção) Provisionar segredos no Vault
VAULT_TOKEN=<token> AUTH_JWT_SECRET_BASE64=$(openssl rand -base64 32) sh scripts/vault-provision.sh

# 3. Construir e subir a aplicação
docker compose up -d --build app
```

- Imagem multi-stage (JDK 25 compilar → JRE 25 executar), usuário não-root (`uid 10001`).
- O serviço `app` aguarda os healthchecks de `postgres` e `vault` (`condition: service_healthy`) antes de iniciar.
- O Vault é ativado automaticamente no `compose.yaml` (`SPRING_CLOUD_VAULT_ENABLED=true`, token via `SPRING_CLOUD_VAULT_TOKEN`): em produção sobrescreve `auth.jwt.secret-base64` a partir de `secret/gmontinny`; em dev, `AUTH_JWT_SECRET_BASE64` do `.env` atua como fallback.
- A conexão com o MongoDB usa propriedades separadas do Spring Boot 4 (`spring.mongodb.host`, `port`, `database`, `username`, `password`, `authentication-database`), evitando falhas de parsing de URI quando a senha contém caracteres especiais (como `@` ou `:`).

---

## Status da migração

| Fase | Descrição | Status |
|---|---|---|
| 0 | Descoberta e mapeamento do legado | ✅ |
| 1 | Bootstrap, infraestrutura, Vault, LiquiBase | ✅ |
| 2 | Fundação transversal: ProblemDetail RFC 9457, HATEOAS, Bean Validation | ✅ |
| 3 | Segurança: JWT, Refresh Token, roles, permissões granulares, `@PreAuthorize` | ✅ |
| 4 | Redis: Rate Limit distribuído, Cache com TTL, Blacklist, Auditoria AOP + MongoDB | ✅ |
| 5a | Catálogo base: Subgrupo, Marca, Setor, Material, Modelo, Local | ✅ |
| 5b | Catálogo estendido: Grupo, Secretaria, Fornecedor + PostGIS + `CoordenadaGeografica` | ✅ |
| 5c | Patrimônio: BemPatrimonial ✅, Transferencia ✅, Baixa ✅, Depreciacao ✅ | ✅ |
| 6 | Validação final e entrega de contrato ao Front-End | ✅ |
| 7 | Hardening: JWT autoria, DELETE físico bloqueado, PostGIS GIST, depreciação exata, Vault ativo | ✅ |
| 8 | Adequação pública: Multi-Ente, NBC TSP 07, MCASP, Termos de Responsabilidade, Inventário | ✅ |
| 9 | Prestação de contas plugável: RemessaTce, NACIONAL_MCASP, MT_APLIC (XSD), IntegracaoTceController | ✅ |
| 10 | Homologação nacional com Testcontainers (PostGIS + MongoDB) — 69 testes, 0 falhas | ✅ |
| 11 | Saneamento técnico: usuarioId UUID, blacklist logout, auditoria sem senhas, download TCE, 401/403/CORS | ✅ |
| 12 | Correções de runtime Docker: SPRING_CLOUD_VAULT_TOKEN, spring.data.mongodb.uri, controllers públicos (classe + construtor), seed admin | ✅ |
| 13 | Módulo de Relatórios Oficiais: JasperReports 7.1.1 (PDF/XLSX, 11 templates JR7 sem SQL via `JRBeanCollectionDataSource`, layout Governo de MT, `6-relatorios`, 81 testes) | ✅ |
| 14 | Armazenamento de Imagens e Anexos com Silo (`pgsty/silo` S3): fotos de bens, avatares, `bem_anexo`, magic bytes, imutabilidade probatória, Dossiê PDF Unificado, avisos TCE-MT, `SiloStorageIT` — 90 testes, 0 falhas | ✅ |
| 15 | Depreciação em lote (`@Scheduled` + Redis lock), Reavaliação/Impairment prospectivos (NBC TSP 07) e Bens Imóveis (`MultiPolygon` PostGIS + sobreposição + GeoJSON + `imoveis-analitico`) — 98 testes, 0 falhas | ✅ |
| 16 | Prontidão de Produção: paginação `PagedModel` HATEOAS + filtros, Actuator/Prometheus/`X-Correlation-Id`, `forgot-password`/`reset-password` (Redis/SMTP), listagens Inventário/Remessas + De-Para TCE, XSD estrito + `APLIC_XSD_HOMOLOGACAO.md`, LGPD, índices MongoDB e `scripts/backup-stack.sh` — 104 testes, 0 falhas | ✅ |
| 17 | Evolução de Organização Pública: `Secretaria.sigla` (`catalogo-3` + Jasper `SIGLA — Descrição`), `PUT` de Ente/UG com `@Version`, `scripts/import_entes_siconfi.py` + seed oficial MT (143 entes SICONFI/IBGE) e `POST /patrimonio/entes/importar` | ✅ |
| 18 | Inteligência Patrimonial & IA: Neo4j GraphRAG CQRS (`--profile inteligencia`, `AccessMode.READ`), Radar de Anomalias CGE, Agente IA plugável (**Ollama** local / **Google Gemini**) + RAG normativo, `ai_audit_events`, `7-inteligencia` e `Neo4jGrafoIT` — 112 testes, 0 falhas | ✅ |
| 19 | Refatoração de Coesão DDD & Hardening: paginação server-side em `bens` com `statusBaixa` + `HateoasPageBuilder.toPagedModelSlice`, injeção de `ObjectMapper` em `BemImovelController`, desmembramento de `AccountController` (4 controllers), `PatrimonioService` (6 serviços DDD) e `PatrimonioStore`/`JpaPatrimonioStore` (6 portas/adaptadores) com zero *breaking changes* — 116 testes, 0 falhas | ✅ |
| 20 | Fechamento da Hierarquia Organizacional (`Ente → UG → Secretaria → Setor → Local`): `patrimonio-13` (`catalogo_secretaria.unidade_gestora_id` + FK), filtros em cascata (`?unidadeGestoraId=`, `?secretariaId=`, `?setorId=`), links HATEOAS entre níveis e consistência automática UG × Local em `BemService`/`MovimentacaoService` — 120 testes, 0 falhas | ✅ |

---

## Convenções

- Versionamento de entidades obrigatório em todas as tabelas (`version`)
- Nenhum downgrade de dependência sem aprovação do responsável técnico
- DTOs separados por direção: `*Request` (entrada) e `*Response` (saída)
- Exceções de domínio tipadas — sem uso de exceções genéricas para fluxo de negócio
- Todos os endpoints validados com Bean Validation antes de chegar ao domínio
- Entidades JPA nunca expostas diretamente nos controllers
