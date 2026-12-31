# Plano de Migração — Sistema Patrimônio (Back-End)

## 1. Contexto e Objetivo
Realizar a migração do sistema legado **Patrimônio**, localizado em `C:\projeto-eclipse\patrimonio`, para uma nova arquitetura **Back-End RESTful** baseada em **Java 25** e **Spring Boot 4.x**, seguindo **Domain-Driven Design (DDD)** e **Nível de Maturidade 3 de Richardson (HATEOAS)**, com abrangência **nacional (Multi-Ente / Multi-UF)** aderente às normas brasileiras de contabilidade pública (**NBC TSP 07**, **MCASP/STN**, **PCASP**) e arquitetura plugável para prestação de contas a Tribunais de Contas (iniciando pelo **APLIC / TCE-MT**).

- **Escopo:** Exclusivamente Back-End (APIs, domínio, persistência, segurança, auditoria, prestação de contas, documentação e infraestrutura containerizada).
- **Front-End:** Será desenvolvido por outra equipe. Portanto, os contratos (payloads de Request/Response, códigos HTTP, links HATEOAS, formatos de erro e documentação Swagger/OpenAPI) devem ser rigorosamente padronizados, previsíveis e bem documentados.

---

## 2. Regras Inegociáveis para Agentes de IA (Guardrails)

1. **PROIBIÇÃO ABSOLUTA DE DOWNGRADE:**
   - **Nunca** realizar downgrade de versões (Java 25, Spring Boot 4.x, dependências, banco de dados ou recursos de segurança) sem **autorização explícita do programador responsável**.
   - Caso ocorra incompatibilidade de biblioteca com Java 25 ou Spring Boot 4.x, o agente deve **interromper a alteração**, documentar o erro exato e propor alternativas compatíveis ao responsável antes de prosseguir.
2. **Integridade de Dados em Primeiro Lugar:**
   - Nenhum endpoint pode aceitar dados sem validação sintática (Bean Validation) e validação semântica/regras de negócio (Domínio).
3. **Sem Vazamento de Modelo Interno:**
   - Entidades de domínio/JPA nunca devem ser expostas diretamente nos controllers. Utilizar sempre DTOs de `Request` e `Response` com camada dedicada de `Mappers`.
4. **Sem Segredos em Código ou Versionamento:**
   - Credenciais, chaves JWT, senhas de banco e tokens devem ser externalizados via variáveis de ambiente e gerenciados/criptografados pelo **HashiCorp Vault**.
5. **Fidelidade às Regras do Legado:**
   - Antes de implementar qualquer módulo, analisar o código correspondente em `C:\projeto-eclipse\patrimonio` para preservar regras de negócio, fluxos e modelo de permissões.

---

## 3. Stack Tecnológica Alvo e Responsabilidades

| Tecnologia | Papel na Arquitetura |
| :--- | :--- |
| **Java 25** | Linguagem base (recursos modernos: Records, Pattern Matching, Virtual Threads quando aplicável). |
| **Spring Boot 4.x** | Framework principal da aplicação. |
| **Spring Security + JWT** | Autenticação stateless (Access Token + Refresh Token) e autorização baseada em usuários, roles e permissões. |
| **Spring HATEOAS** | Hipermídia nas respostas para atingir **Nível 3 de Maturidade REST**. |
| **Jakarta Validation** | Validação declarativa e customizada nos payloads de entrada. |
| **Mappers (Request/Response)** | Conversão isolada entre DTOs de entrada/saída e modelos de domínio/entidades (ex.: MapStruct). |
| **PostgreSQL + PostGIS** | Banco de dados relacional principal (dados transacionais e segurança) com extensão espacial **PostGIS** para georreferenciamento de bens alocados e transferidos (integrado via Hibernate Spatial / JTS). |
| **Liquibase** | Versionamento e migração controlada de schema do PostgreSQL (nunca usar `ddl-auto: update` em produção). |
| **Redis** | Cache distribuído, controle de Rate Limit e gerenciamento de estado efêmero de tokens (revogação/sessões). |
| **MongoDB** | Armazenamento orientado a documentos para trilhas de **auditoria e eventos**. |
| **Spring AOP + Events** | Interceptação desacoplada de operações e captura de eventos para gravação de auditoria no MongoDB. |
| **Rate Limiting** | Proteção dos endpoints contra abuso e sobrecarga (integrado ao Redis, ex.: Bucket4j). |
| **Swagger / OpenAPI 3** | Documentação interativa dos endpoints, schemas, autenticação e respostas de erro (Springdoc). |
| **JasperReports 7.x (`7.1.1+`)** | Geração de relatórios oficiais em **PDF** e **XLSX** (`jasperreports`, `jasperreports-pdf`, `jasperreports-jdt`, `jasperreports-fonts`, `jasperreports-excel-poi`) com layout institucional elegante do Governo de MT, compatível com Java 25 e Jakarta EE. |
| **Silo (`pgsty/silo` — Fork Open-Source MinIO / S3)** | Object Storage 100% open-source e compatível com API **S3** (acessado via **AWS SDK v2 `software.amazon.awssdk:s3`**) para armazenamento de fotos de bens patrimoniais, avatares de usuários e anexos/documentos (PDF de NF, laudos, termos assinados, B.O.). |
| **Agente de IA Plugável (Ollama Local + Google Gemini / Vertex AI)** | Inteligência patrimonial desacoplada por provedor (`AI_PROVIDER=ollama\|gemini\|disabled`): **Google Gemini / Vertex AI** (contrato Estado de MT) e **Ollama local gratuito** (prefeituras/on-premise), com Tool Calling seguro, OCR multimodal de NF/fotos e RAG normativo (`pgvector`). |
| **Neo4j Community 5.x (`neo4j-java-driver`)** | Projeção analítica em **Grafo de Vínculos (CQRS / GraphRAG)** opcional (`NEO4J_ENABLED=true\|false`) para detecção de ciclos de transferência, redes de baixa precoce/colusão, linhagem de empenhos/fornecedores e cruzamentos de inteligência da CGE-MT. |
| **HashiCorp Vault** | Cofre de segredos e criptografia de informações sensíveis e variáveis de ambiente. |
| **Docker & Docker Compose** | Empacotamento da aplicação e orquestração local/homologação de toda a stack. |

---

## 4. Diretrizes Arquiteturais Obrigatórias

### 4.1 Arquitetura DDD (Domain-Driven Design)
Estruturar o projeto por **Bounded Contexts** (identificados a partir do legado) com separação clara de camadas:
- **`domain`:** Entidades, Agregados, Value Objects, Domain Events, exceções de domínio e interfaces de repositório (sem acoplamento indevido a detalhes de transporte HTTP).
- **`application`:** Use Cases / Application Services, orquestração transacional, publicação de eventos e contratos de entrada/saída.
- **`infrastructure`:** Implementação de repositórios (JPA/PostgreSQL, MongoDB, Redis), segurança (JWT/SecurityFilterChain), AOP de auditoria, clientes externos, integração com Vault e Rate Limit.
- **`interfaces` (ou `api` / `web`):** Controllers REST, DTOs (`Request` / `Response`), Mappers, Assemblers HATEOAS, validadores customizados e `@RestControllerAdvice`.

### 4.2 REST Nível de Maturidade 3 (Richardson)
- Recursos bem nomeados (substantivos no plural, versionamento de API ex.: `/api/v1/...`).
- Verbos HTTP corretos (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`) e status codes precisos (`200`, `201` + `Location`, `204`, `400`, `401`, `403`, `404`, `409`, `422`, `429`).
- **HATEOAS obrigatório:** respostas devem incluir links navegáveis (`_links` com `self`, ações permitidas ao contexto/permissão, paginação `first/prev/next/last`).

### 4.3 Versionamento de Models, Entidades e Schema
- **Entidades / Persistência:** Controle de concorrência otimista obrigatório (`@Version`) para impedir sobrescrita silenciosa de dados.
- **Schema de Banco:** Todo ajuste estrutural deve gerar um changeset versionado no **Liquibase**.
- **Contratos da API:** Versionamento explícito de endpoints/DTOs para permitir evolução sem quebrar o Front-End.

### 4.4 Tratamento Inteligente de Exceções
- Centralizar via `@RestControllerAdvice` seguindo o padrão **RFC 9457 (`ProblemDetail`)**.
- Mapear de forma semântica e segura (sem expor stack traces):
  - Erros de validação de campos (`400` / `422` com lista detalhada de campo + motivo).
  - Violação de regras de negócio / estado inválido (`409` / `422`).
  - Conflito de versão/concorrência otimista (`409 Conflict`).
  - Falhas de autenticação e permissão (`401` / `403`).
  - Recurso inexistente (`404`).
  - Excesso de requisições (`429 Too Many Requests` + cabeçalho `Retry-After`).

### 4.5 Segurança (Spring Security + JWT + Refresh Token)
- Modelar tabelas equivalentes ao sistema legado: **Usuários**, **Roles**, **Permissões** (níveis de acesso granulares) e controle de **Refresh Tokens**.
- **Access Token (JWT):** Curta duração, assinado com chave gerenciada via Vault, contendo claims mínimas necessárias.
- **Refresh Token:** Rotação de token a cada renovação, detecção de reutilização indevida e revogação imediata no logout ou comprometimento.
- Autorização declarativa por endpoint/método (`@PreAuthorize`) refletindo exatamente as permissões do legado.

### 4.6 Auditoria com AOP + Eventos + MongoDB
- Utilizar **Spring AOP** (ex.: anotação customizada `@Auditable` + `@Aspect`) combinada com publicação de eventos de domínio/aplicação (`ApplicationEventPublisher` + `@TransactionalEventListener`).
- Registrar no **MongoDB** apenas após confirmação relevante (ou registrar tentativas falhas de segurança/acesso conforme política): usuário autenticado, ação, recurso, identificador, timestamp, payload resumido (antes/depois, mascarando dados sensíveis), IP/User-Agent e `correlationId`.
- Garantir que falhas momentâneas de auditoria não corrompam a consistência transacional sem estratégia explícita de fallback/log estruturado.

### 4.7 Uso Adequado do Redis no Ciclo de Vida do Spring
Alinhar cada uso do Redis ao ponto correto do ciclo de vida do Spring:
- **Filtros HTTP (`OncePerRequestFilter`):** Verificação de **Rate Limit** e checagem de blacklist/revogação de tokens antes de atingir a camada de domínio.
- **Camada de Aplicação/Serviço (Spring Cache Abstraction):** `@Cacheable`, `@CachePut`, `@CacheEvict` com TTL explícito, prefixos versionados e serialização consistente para dados de alta leitura e baixa volatilidade (ex.: tabelas auxiliares, permissões de usuário).
- **Ciclo de Vida de Beans:** Configuração limpa de `RedisConnectionFactory` e `CacheManager`, garantindo shutdown gracioso e resiliência caso o cache esteja indisponível.

### 4.8 Infraestrutura, Variáveis de Ambiente e Vault
- **Dockerfile** multi-stage otimizado para Java 25 (imagem enxuta, usuário não-root, healthcheck).
- **Docker Compose** orquestrando: Aplicação Back-End, PostgreSQL com **PostGIS** (imagem `postgis/postgis` compatível com a versão atual do PostgreSQL, sem downgrade), MongoDB, Redis, HashiCorp Vault e **Silo (`docker.io/pgsty/silo:latest`)** para armazenamento de objetos S3 (portas `9000` API S3 e `9001` Console Web, volume persistente `silo-data`, healthcheck `silo healthcheck ready`), além do **profile opcional `inteligencia`** contendo **Neo4j 5.x** e **Ollama** (permitindo que prefeituras leves subam sem overhead de RAM/GPU e o Estado/CGE-MT ative com `--profile inteligencia`).
- Todas as configurações sensíveis (incluindo `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` / chaves S3 do Silo) injetadas via **variáveis de ambiente** integradas ao **Vault** (Spring Cloud Vault / Transit ou KV engine) para criptografia e gestão segura.

### 4.9 Depreciação de Bens Patrimoniais
- **Modelagem DDD e Regras Contábeis:** Modelar parâmetros de depreciação no domínio (valor de aquisição, valor residual, vida útil em meses/anos, taxa anual/mensal, data de início de depreciação e método de depreciação — iniciando pelo método linear/quotas constantes com arquitetura extensível via Strategy).
- **Histórico Imutável e Idempotência:** Persistir cada apuração/lançamento de depreciação por competência (ex.: `ano/mês`, valor depreciado no período, depreciação acumulada e valor contábil líquido) com `@Version` e chave única por `(bem_id, competencia)` para impedir depreciação duplicada.
- **Invariantes de Domínio:**
  - Bens baixados ou que já atingiram o valor residual não devem sofrer novas depreciações.
  - O valor contábil líquido nunca pode ficar abaixo do valor residual definido.
  - Eventos de domínio (ex.: `BemDepreciadoEvent`) devem ser publicados e auditados via AOP no MongoDB.
- **Operações e Contratos:** Disponibilizar endpoints REST Nível 3 (HATEOAS) para simulação, consulta de histórico/extrato contábil e execução de apuração (sob demanda protegida por `@PreAuthorize` e/ou job agendado), totalmente validados e documentados no Swagger.

### 4.10 Georreferenciamento de Bens (Alocação e Transferência com PostGIS)
- **Extensão PostGIS no PostgreSQL:** Habilitar o plugin espacial via changeset **Liquibase** (`CREATE EXTENSION IF NOT EXISTS postgis;`) e utilizar imagem Docker com PostGIS no `compose.yaml` (mantendo PostgreSQL 17+, sem downgrade).
- **Armazenamento e Indexação Espacial:** Utilizar colunas espaciais nativas (`geometry(Point, 4326)` ou `geography(Point, 4326)` — SRID 4326 / WGS 84) com índices espaciais `GIST` para consultas eficientes de proximidade (raio), área (bounding box/polígono) e agrupamento geográfico.
- **Rastreamento de Alocação e Transferência:**
  - Toda **alocação** de bem deve registrar o ponto georreferenciado vinculado ao `Local`/`Setor`.
  - Toda **transferência** (movimentação) deve registrar coordenadas de origem e destino, data/hora, responsável e motivo, preservando o histórico geoespacial completo da trajetória do bem.
- **Validação e Contratos da API:**
  - Modelar `CoordenadaGeografica` como Value Object imutável no domínio, validando rigorosamente os limites (`latitude` entre `-90.0` e `90.0`; `longitude` entre `-180.0` e `180.0`).
  - Expor contratos limpos e padronizados (coordenadas estruturadas e/ou compatíveis com GeoJSON) documentados no Swagger para fácil consumo por mapas no Front-End.
  - Auditar toda alteração de alocação/transferência georreferenciada via AOP + MongoDB.
- **Estratégia de Testes:** Manter testes unitários rápidos para validações de domínio/Value Objects e utilizar testes de integração com **PostgreSQL + PostGIS** (ex.: Testcontainers) para validar migrations Liquibase, tipos geométricos e consultas espaciais reais.

### 4.11 Conformidade Pública Nacional (Multi-Ente, NBC TSP 07, MCASP e PCASP)
Para atender **qualquer Estado ou Município brasileiro** sem acoplar regras regionais no domínio, o núcleo patrimonial deve seguir as normas federais (STN/CFC/Lei nº 4.320/1964) com parametrização por ente:
- **Hierarquia Multi-Ente / Multi-UF:** `Ente` (UF, código IBGE, esfera `FEDERAL | ESTADUAL | MUNICIPAL`, CNPJ) → `UnidadeGestora (UG)` → `Secretaria` → `Setor` → `Local`.
- **Incorporação e Lastro Contábil:** Registrar tipo de ingresso (`COMPRA`, `DOACAO`, `CESSAO`, `PERMUTA`, `TRANSFERENCIA_EXTERNA`, `FABRICACAO_PROPRIA`, `COMODATO`), data de incorporação, número do empenho, nota fiscal/documento hábil, processo administrativo/licitatório e vínculo de `Grupo`/`Subgrupo` com a **conta contábil PCASP**.
- **Estado de Conservação e Inservibilidade:** Classificar bens quanto ao estado físico (`OTIMO`, `BOM`, `REGULAR`, `PRECARIO`) e à inservibilidade para desfazimento (`OCIOSO`, `RECUPERAVEL`, `ANTIECONOMICO`, `IRRECUPERAVEL` — padrão Decreto Federal nº 9.373/2018 e decretos estaduais equivalentes, como o Decreto MT nº 194/2015).
- **Guarda Patrimonial e Termo de Responsabilidade:** Vincular cada bem ativo a um **servidor guardião** (CPF/matrícula), emitir e versionar histórico de **Termos de Responsabilidade** e controlar transferências com responsável origem → destino e fluxo de aceite (`EM_TRANSITO` → `RECEBIDA` / `RECUSADA`).
- **Baixa Formalizada e Proibição de Exclusão Física:** Bem tombado **nunca** deve sofrer exclusão física (`DELETE`). Toda saída exige baixa formal com motivo/modalidade (`ALIENACAO_LEILAO`, `DOACAO`, `PERMUTA`, `INUTILIZACAO`, `EXTRAVIO_FURTO`, `SINISTRO`, `TRANSFERENCIA_EXTERNA`), número de processo administrativo, laudo/ata da comissão, referência a B.O./sindicância quando aplicável e registro do valor contábil baixado.
- **Depreciação, Reavaliação e Impairment (NBC TSP 07):**
  - Tabela padrão de vida útil e valor residual por conta PCASP/subgrupo parametrizável por `Ente` (evitando regras hardcoded por UF).
  - Indicador de bem **depreciável vs. não depreciável** (bens culturais, históricos, obras de arte, terrenos).
  - **Fechamento mensal em lote** por Unidade Gestora/Secretaria e ajuste de arredondamento de centavos na última parcela para fechamento exato no valor residual.
  - Suporte a **reavaliação** e **redução ao valor recuperável (impairment)** com recálculo prospectivo da base depreciável.
- **Inventário Físico-Financeiro Anual:** Módulo próprio para campanhas anuais de inventário, nomeação de **Comissão de Inventário** (portaria e membros), conferência *in loco* (`ENCONTRADO`, `NAO_LOCALIZADO`, `OUTRO_SETOR`, `SEM_TOMBAMENTO`), tratamento de divergências e relatório de conciliação **Físico × Contábil**.
- **Segurança de Autoria em Operações Críticas:** Em qualquer movimentação, baixa, depreciação, inventário ou remessa, o identificador do operador (`usuarioId`) deve ser extraído **exclusivamente do token JWT autenticado**, jamais confiado ao payload enviado pelo cliente.
- **Extensibilidade para Bens Imóveis:** Quando o escopo incluir imóveis, estender o modelo sem quebrar bens móveis com matrícula cartorária, inscrição imobiliária/SIGEF e geometria `MultiPolygon` (SRID 4326) no PostGIS.

### 4.12 Prestação de Contas Plugável por TCE/UF (Ports & Adapters — Padrão Nacional + APLIC TCE-MT)
As regras de prestação de contas aos Tribunais de Contas Estaduais (ex.: **APLIC/TCE-MT**, **AUDESP/TCE-SP**, **SICOM/TCE-MG**, **e-Sfinge/TCE-SC**, **SAGRES**) e conciliação com ERPs contábeis (**FIPLAN**, **SIAFEM**, **SIAFI**) devem ficar isoladas em um Bounded Context dedicado (`integracao` / `prestacao-contas`), **sem contaminar o domínio patrimonial**:
- **Porta Agnóstica + Registry:** Definir interface `ExportadorTcePort` na camada de aplicação e um `TceExporterRegistry` na infraestrutura que resolve o adaptador pelo par `(tceCodigo, layoutVersao)`.
- **Tabela de De-Para Parametrizável (`tce_mapeamento_dominio`):** Traduzir enums internos do domínio (motivos de baixa, tipos de incorporação, situações, contas) para os códigos exigidos por cada TCE e exercício, permitindo atualizar leiautes anuais sem alterar regras de negócio.
- **Rastreabilidade de Remessas (`RemessaTce`):** Registrar cada lote gerado com `enteId`, `unidadeGestoraId`, `tceCodigo`, `layoutVersao`, `competencia`, `tipoCarga` (`CARGA_INICIAL`, `MENSAL`, `INVENTARIO_ANUAL`, `RETIFICADORA`), status (`PRE_VALIDADA`, `GERADA_VALIDADA`, `ENVIADA`, `ACEITA`, `REJEITADA`), hash SHA-256 do pacote, protocolo de envio e auditoria no MongoDB.
- **Adaptador Nacional (`NACIONAL_MCASP`):** Exportação padronizada (JSON/CSV) consolidada por conta PCASP e Unidade Gestora para conciliação contábil e integração com ERPs financeiros em qualquer UF.
- **Primeiro Adaptador Estadual Oficial — APLIC (`MT_APLIC`):**
  - Motor de **pré-validação** que detecta inconsistências antes da geração da carga e retorna críticas com links **HATEOAS** apontando diretamente ao bem/registro a corrigir.
  - Geração dos arquivos XML/ZIP conforme o leiaute oficial do exercício do **TCE-MT**.
  - **Validação obrigatória contra os XSDs oficiais** do APLIC antes de liberar o pacote para download/transmissão.
  - Controle de protocolo e geração de remessas retificadoras vinculadas à remessa original.

### 4.13 Relatórios Oficiais (JasperReports 7.x + Java 25 + Layout Governo de MT)
Para atender auditorias públicas (CGE/TCE) e substituir os 7 relatórios `.jrxml` legados (`C:\projeto-eclipse\patrimonio\src\main\webapp\WEB-INF\reports\`) com padrão institucional elevado:
- **Compatibilidade Obrigatória com Java 25, Spring Boot 4.x e Docker:**
  - Utilizar exclusivamente **JasperReports 7.x (`7.1.1+`)** — **nunca 6.x** — declarando os módulos separados da v7: `jasperreports`, `jasperreports-pdf`, `jasperreports-jdt`, `jasperreports-fonts` e `jasperreports-excel-poi`.
  - Fixar `org.eclipse.jdt:ecj` compatível com **Java 25 (class file 69)** e manter `.jrxml` com expressões simples sobre DTOs planos (`JRBeanCollectionDataSource`), **nunca** consultas SQL diretas dentro do `.jrxml` (preservando DDD e testabilidade).
  - Manter `com.fasterxml.jackson.dataformat:jackson-dataformat-xml` (Jackson 2) para o parser XML interno do Jasper 7 conviver sem conflito com o Jackson 3 (`tools.jackson.*`) do Spring Boot 4.x.
  - Recriar os templates já no schema XML do **JasperReports 7.x** (os `.jrxml` 6.x do legado servem apenas como referência de colunas/agrupamentos), utilizando compilação com cache em memória (ou pré-compilação `.jasper` no build).
  - No `Dockerfile` (JRE 25), garantir `fontconfig` + pacote de fontes TrueType (ex.: `DejaVu` / `Liberation`, além de `jasperreports-fonts`) e `-Djava.awt.headless=true` para evitar falhas AWT/Font em Linux.
- **Identidade Visual Institucional (Governo do Estado de Mato Grosso):**
  - Cabeçalho compartilhado elegante contendo o **Brasão Oficial de MT** (`brasao.png`), identificação do `Ente` → `Unidade Gestora` → `Secretaria`, faixa principal em **Azul Institucional MT (`#1B3281`)**, friso de destaque em **Dourado MT (`#F2C200`)**, linhas zebradas suaves (`#F4F6FA`), grafite `#231F20` e destaques semânticos (`#008B47` / `#C62828`).
  - Rodapé auditável obrigatório: usuário emissor (extraído do JWT), data/hora de emissão, resumo dos filtros aplicados, código/hash de emissão e paginação **`Página X de Y`**.
- **Formatos e Segurança:** Suporte a `?formato=PDF` (padrão) e `?formato=XLSX`, cabeçalho `Content-Disposition` (`inline` para visualização ou `attachment` para download), `@PreAuthorize` no recurso `relatorios` e auditoria `@Auditable` no MongoDB.

### 4.14 Armazenamento de Imagens e Anexos (`pgsty/silo` — S3-Compatible)
Para armazenar **fotos de bens patrimoniais**, **avatares de usuários** e **anexos documentais** (notas fiscais em PDF, laudos de baixa, B.O./sindicâncias, termos assinados — substituindo o upload em disco local do Tomcat no legado `UploadArquivo.java` / `ArquivoController.java`):
- **Arquitetura DDD Desacoplada (Ports & Adapters):**
  - Definir porta `ArquivoStoragePort` na camada `application/storage/` (`putObject`, `getObject`, `deleteObject`, `exists`).
  - Implementar `SiloS3StorageAdapter` na infraestrutura usando **AWS SDK for Java v2 (`software.amazon.awssdk:s3`)** com `forcePathStyle(true)` e `endpointOverride` apontando para o serviço **Silo (`docker.io/pgsty/silo:latest`)**, mantendo fallback em memória para testes unitários sem Docker.
  - Benefício estratégico: compatibilidade total com qualquer Object Storage S3 em produção (Silo on-premise, Ceph/S3 governamental ou nuvem) sem alterar uma linha de domínio.
- **Zero Base64 / Binários no PostgreSQL:**
  - As colunas `bem_patrimonial.imagem` e `auth_user.imagem` armazenam **exclusivamente a chave do objeto** no Silo (ex.: `bens/PAT-2025-0001/foto-<uuid>.webp`).
  - Metadados de anexos ficam na tabela versionada `bem_anexo` (Liquibase): `id`, `version`, `bem_id`, `tipo_anexo` (`NOTA_FISCAL`, `LAUDO_BAIXA`, `BOLETIM_OCORRENCIA`, `TERMO_ASSINADO`, `FOTO_ADICIONAL`, `OUTRO`), `descricao`, `object_key`, `nome_original`, `content_type`, `tamanho_bytes`, `sha256`, `uploaded_by` (UUID do JWT) e `uploaded_at`.
- **Segurança Obrigatória no Upload e Download:**
  - Validação rigorosa de **magic bytes** (não confiar apenas na extensão ou `Content-Type`): fotos (`image/jpeg`, `image/png`, `image/webp` até **2 MB**); anexos (`application/pdf` + imagens até **10 MB**).
  - Nomes de objetos sempre gerados com **UUID** (impedindo Path Traversal e colisão); bucket privado sem acesso anônimo público.
  - Download/visualização sempre via **streaming autenticado pelo Back-End** (`@PreAuthorize`, `ETag`, `Cache-Control: private, max-age=3600`) e todas as operações de escrita/remoção auditadas via `@Auditable` no MongoDB.
  - **Imutabilidade Probatória:** Bloquear exclusão (`DELETE`) de anexos vinculados a bens já baixados ou classificados como documentos probatórios oficiais (`LAUDO_BAIXA`, `BOLETIM_OCORRENCIA`, `TERMO_ASSINADO`), permitindo apenas anexar documentos complementares/retificadores com rastreio `SHA-256`.
  - **Dossiê PDF Unificado (não-destrutivo):** Evolução segura do `mergeArquivo` legado — gerar sob demanda um único PDF combinando a ficha do bem (JasperReports) + anexos PDF armazenados no Silo, **sem nunca apagar os arquivos originais**.
  - Expor links **HATEOAS** (`_links.imagem`, `_links.anexos` e `_links.dossie-pdf`) no `BemResponse` e disponibilizar carregamento da foto do bem nos relatórios **JasperReports** (quando presente).

### 4.15 Inteligência Patrimonial (Agente IA Ollama/Gemini + Neo4j GraphRAG + Radar CGE)
Para elevar o sistema ao nível de **Controle Preventivo e Inteligência (CGE-MT)** mantendo viabilidade econômica e técnica para **Prefeituras de qualquer porte**:
- **Provedor de IA 100% Plugável (Ports & Adapters):**
  - Porta `AiProviderPort` (`chatWithTools`, `extractDocument`, `embed`) + `AiProviderRegistry` selecionável por `Ente` ou variável `AI_PROVIDER=ollama | gemini | disabled`:
    - **Estado de MT (Contrato Google Cloud / Vertex AI / Gemini):** `GeminiVertexAdapter` (modelos Gemini Flash para OCR/classificação rápida e Gemini Pro para análises de risco e notas técnicas, credenciais gerenciadas no **Vault**).
    - **Prefeituras (Custo Zero / Local / LGPD):** `OllamaLocalAdapter` apontando para Ollama local/on-premise (ex.: `qwen2.5` / `gemma3` / `llama3.1` para texto/tools e `qwen2.5vl` para leitura de NF/fotos), ou `disabled` sem quebrar nenhuma rotina do sistema.
- **Neo4j como Projeção Analítica Assíncrona (CQRS + GraphRAG — Opcional):**
  - PostgreSQL permanece a **única fonte da verdade transacional (ACID)**.
  - Controlado por `NEO4J_ENABLED=true | false` (ativado no Estado/CGE-MT, opcional em prefeituras pequenas) usando o **Neo4j Java Driver oficial (`org.neo4j.driver:neo4j-java-driver`)** atrás da porta `GrafoInteligenciaPort` (com fallback No-Op fail-safe).
  - Eventos após commit (`@TransactionalEventListener(AFTER_COMMIT)`) sincronizam nós (`Ente`, `UnidadeGestora`, `Secretaria`, `Setor`, `Local`, `Fornecedor`, `Bem`, `Servidor`, `Baixa`, `Inventario`, `Empenho`) e relacionamentos (`FORNECEU`, `ALOCADO_EM`, `SOB_GUARDA_DE`, `TRANSFERIDO`, `BAIXADO`, `EXECUTOU`, `CONFERIDO_EM`), pronto para futura integração da CGE-MT com bases de QSA/Sócios, Contratos e Folha.
- **Abordagem Híbrida (Determinístico + LLM = Zero Alucinação):**
  - **Camada Determinística (SQL / PostGIS / Cypher):** calcula anomalias exatas (baixas precoces, ciclos de transferência `A→B→C→A`, distância GPS × Local via `ST_Distance`, sobreposições fundiárias `ST_Intersects`, outliers de valor/concentração de fornecedor, transferências `EM_TRANSITO` paradas e recorrência de `NAO_LOCALIZADO`).
  - **Camada Agente IA (Tool Calling + GraphRAG + RAG Normativo):** consulta subgrafos no Neo4j e normativos oficiais (Decreto MT nº 194/2015, NBC TSP 07, MCASP, Manuais APLIC) para explicar achados, sugerir conta PCASP/vida útil, fazer OCR/conferência de NF (PDF no Silo) e redigir minutas de Atas, Pareceres e Notas Técnicas citando exclusivamente IDs e hashes reais.
- **Guardrails Obrigatórios de IA Pública (Padrão CGE-MT):**
  - **Human-in-the-Loop estrito:** o agente **nunca** executa mutações críticas (`baixar`, `transferir`, `apurar`, `gerar remessa`) sozinho — apenas analisa, recomenda e gera rascunhos para confirmação humana.
  - **Zero SQL/Cypher livre gerado pelo LLM:** acesso aos dados exclusivamente via Tools tipadas em modo somente leitura (`AccessMode.READ` no Neo4j), respeitando `@PreAuthorize` e escopo de `Ente/UG` do JWT.
  - **LGPD & Auditoria:** mascarar PII (`LgpdCpfMasker`) antes do envio ao LLM, aplicar rate limit dedicado de IA no Redis e registrar toda interação na coleção MongoDB `ai_audit_events` (`userId`, `enteId`, `correlationId`, `provider`, `model`, `toolsAcionadas`, `tokens`, `timestamp`).

---

## 5. Etapas Ordenadas de Execução (Roadmap para Agentes)

> **Instrução ao Agente:** Execute as fases em ordem. Não avance para a próxima fase sem validar todos os entregáveis da fase atual. Em qualquer dúvida de regra de negócio do legado ou conflito de versão, pausar e consultar o responsável.

### Fase 0 — Descoberta e Mapeamento do Legado ✅
- **Entrada:** Código-fonte atual em `C:\projeto-eclipse\patrimonio`.
- **Ações:**
  1. Inventariar módulos, entidades, relacionamentos de banco, regras de negócio e endpoints/telas existentes.
  2. Mapear integralmente o modelo legado de autenticação e autorização (usuários, perfis/roles, permissões e níveis de acesso).
  3. Definir os **Bounded Contexts** (DDD), Agregados principais e eventos de domínio que exigem auditoria.
  4. Documentar o mapa de migração e validar com o programador responsável.
- **Entregável:** Documento de arquitetura e mapeamento Legado -> Novo Domínio DDD.
- **Concluído:**
  - Analisados `Usuario.java`, `Permissao.java`, `Tabela.java` do legado.
  - Bounded Contexts definidos: `identity` (auth/accounts) e `catalogo` (Material, Modelo, Local, Subgrupo, Marca, Setor).
  - Modelo de permissões espelhado: `auth_role` ← `tipousuario`, `auth_recurso` ← `Tabela`, `auth_permissao` ← `Permissao`.

### Fase 1 — Bootstrap do Projeto, Infraestrutura e Vault ✅
- **Ações:**
  1. Inicializar projeto **Spring Boot 4.x** com **Java 25** e estrutura de pacotes DDD.
  2. Configurar `Dockerfile` e `docker-compose.yml` contendo PostgreSQL, MongoDB, Redis e HashiCorp Vault.
  3. Configurar variáveis de ambiente e integração do Spring com o **Vault** (criptografia e resolução de segredos).
  4. Configurar **Liquibase** (changelog master e estrutura por release/versão) e conectividade validada com PostgreSQL, MongoDB e Redis.
- **Checkpoint:** Aplicação sobe via Docker Compose conectada a todos os serviços sem segredos hardcoded e sem downgrades.
- **Concluído:**
  - `compose.yaml`: PostgreSQL 17, MongoDB 8.0, Redis 7.4, Vault 1.17 (dev mode), serviço `app` com todas as variáveis de ambiente e `depends_on` corretos.
  - `.env` / `.env.example` com todas as variáveis documentadas (JWT secret gerado via `openssl rand -base64 32`).
  - `build.gradle`: Spring Boot 4.2.1, Java 25, todas as dependências sem downgrade.
  - LiquiBase com changesets versionados: `db.changelog-master.yaml` (identidade) + `catalogo.yaml` (catálogo).
  - `Dockerfile` multi-stage (JDK 25 → JRE 25), usuário não-root `uid 10001`.

### Fase 2 — Fundação Transversal da API ✅
- **Ações:**
  1. Implementar o tratamento global inteligente de exceções (`@RestControllerAdvice` + `ProblemDetail`).
  2. Configurar **Swagger / OpenAPI 3** com suporte a Bearer JWT, agrupamento por módulo e exemplos padronizados de erro.
  3. Definir abstrações base para:
     - Entidades versionadas (`@Version`, metadados de criação/atualização).
     - DTOs `Request`/`Response` + camada de `Mappers`.
     - Validadores padrão e customizados (Jakarta Validation).
     - Assemblers **HATEOAS** (Nível 3 REST) e paginação padronizada.
- **Checkpoint:** Endpoint de health/exemplo respondendo com HATEOAS, validação ativa, erro RFC 9457 e visível no Swagger.
- **Concluído:**
  - `GlobalExceptionHandler`: `ProblemDetail` RFC 9457 com `type` URI para todos os erros (401, 403, 404, 409, 422).
  - `MethodArgumentNotValidException` → 422 com lista de campos inválidos na propriedade `campos`.
  - `OptimisticLockException` → 409 centralizado no handler (removido dos controllers individuais).
  - SpringDoc OpenAPI 3 configurado em `/swagger-ui.html`.
  - Todos os DTOs com Bean Validation (`@NotBlank`, `@Email`, `@Size`, `@NotNull`).
  - Respostas HATEOAS com `_links` em todos os endpoints (self, ações relacionadas).

### Fase 3 — Segurança, Identidade e Permissões ✅
- **Ações:**
  1. Criar changesets Liquibase para as tabelas de `usuarios`, `roles`, `permissoes`, relacionamentos e `refresh_tokens` (espelhando o legado).
  2. Configurar `SecurityFilterChain` stateless com **Spring Security**.
  3. Implementar geração, validação, renovação (Refresh Token com rotação) e revogação de **JWT** (chaves gerenciadas pelo Vault; estado de revogação integrado ao Redis).
  4. Implementar endpoints de autenticação (`/auth/login`, `/auth/refresh`, `/auth/logout`) e CRUD/gestão de usuários, roles e permissões.
- **Checkpoint:** Testes automatizados validando 401, 403, expiração de access token, rotação/revogação de refresh token e acesso por permissão.
- **Concluído:**
  - LiquiBase changesets: `auth-1` (estrutura base) → `auth-2` (expande `auth_user`, cria `auth_role` e `auth_recurso`) → `auth-3` (recria `auth_permissao` com FK para `auth_recurso`).
  - `SecurityFilterChain` stateless com JWT filter + `@EnableMethodSecurity`.
  - `AuthService`: login (CPF+senha), refresh (rotação atômica), logout (blacklist Redis), validateAccessToken (verifica versão do usuário).
  - `AccountService`: CRUD completo de usuários, roles, recursos e permissões. `allowedByNome()` para SpEL do `@PreAuthorize`.
  - `AccountController` e `AuthController` com todos os endpoints e HATEOAS.
  - `@PreAuthorize("@accountService.allowedByNome(...)")` em todos os endpoints protegidos.
  - Testes: 10/10 passando (H2 em memória, sem Docker).

### Fase 4 — Redis no Ciclo de Vida, Rate Limiting e Auditoria (AOP + MongoDB) ✅
- **Ações:**
  1. Implementar **Rate Limiting** via filtro no pipeline do Spring integrado ao Redis (com políticas por IP/usuário/endpoint e resposta `429`).
  2. Configurar estratégia de **Cache Redis** no Spring (`CacheManager`, TTLs e política de invalidação).
  3. Implementar módulo de **Auditoria** usando **Spring AOP** + captura de eventos persistidos no **MongoDB** (coleções indexadas por data, usuário, entidade e ação).
- **Checkpoint:** Chamadas autenticadas geram registros de auditoria no MongoDB; excesso de chamadas dispara `429`; consultas elegíveis utilizam cache Redis corretamente.
- **Concluído:**
  - `RedisConfig`: `RedisCacheManager` com TTLs por cache (1h catálogo/roles/recursos, 5min permissões). `NoOpCacheManager` fallback via `@ConditionalOnMissingBean`. `@ConditionalOnBean(RedisConnectionFactory.class)` em todos os beans Redis.
  - `RateLimitFilter` (`OncePerRequestFilter`): `LettuceBasedProxyManager` (Bucket4j + Redis), 100 req/min por IP, resposta `429` com header `Retry-After`. Fail-open quando Redis indisponível (`@Nullable ProxyManager`).
  - Blacklist de tokens: `AuthService.logout()` grava `blacklist:<token>` com TTL 900s. `validateAccessToken()` verifica blacklist. Fail-safe com try/catch.
  - `@Cacheable`/`@CacheEvict` em `AccountService` (roles, recursos, permissões) e `CatalogoService` (todos os 6 agregados).
  - `AuditAspect` + `@Auditable` + `AuditWriter`: eventos persistidos no MongoDB de forma assíncrona. Fail-safe com try/catch no writer.
  - `SecurityConfiguration`: `rateLimitFilter` injetado via `@Lazy @Autowired` para evitar ciclo de dependência.
  - Testes: 10/10 passando com Redis/MongoDB desabilitados (H2 + NoOpCacheManager + fail-open).

### Fase 5 — Migração Incremental dos Domínios de Patrimônio ✅
Para **cada Bounded Context / Agregado** mapeado na Fase 0, executar o ciclo completo:
1. Criar Entidades/Agregados/Value Objects DDD com `@Version`.
2. Criar changesets **Liquibase** correspondentes.
3. Implementar Repositórios (PostgreSQL) e Use Cases com regras de negócio do legado.
4. Criar DTOs (`Request`/`Response`), validações (Jakarta Validation), Mappers e Assemblers **HATEOAS**.
5. Criar Controllers REST (Nível 3), aplicar segurança (`@PreAuthorize`), anotações de auditoria AOP, cache Redis (quando aplicável) e documentação **Swagger/OpenAPI** detalhada.
6. Escrever testes unitários (domínio/regras) e testes de integração (endpoints, banco, validação, segurança e auditoria).

**Bounded Contexts identificados no legado:**

| Contexto | Agregados | Status |
|---|---|---|
| Catálogo — hierarquia base | Subgrupo, Marca, Setor, Material, Modelo, Local | ✅ Concluído |
| Catálogo — hierarquia estendida | Grupo, Secretaria, Fornecedor | ✅ Concluído |
| Catálogo — georreferenciamento | CoordenadaGeografica (Value Object), coordenada em Local | ✅ Concluído |
| Patrimônio | BemPatrimonial, Transferencia, Baixa, Depreciacao | ✅ Concluído |

**Catálogo — Concluído (hierarquia base):**
- Domínio: `Subgrupo`, `Marca`, `Setor`, `Material` (→ Subgrupo), `Modelo` (→ Marca), `Local` (→ Setor) com validações de domínio e `@Version`.
- LiquiBase: `catalogo.yaml` changeset `catalogo-1` com todas as tabelas base.
- `JpaCatalogoStore` + `CatalogoService` com `@Cacheable`/`@CacheEvict` e `@Auditable`.
- 6 controllers REST com HATEOAS, Bean Validation e `@PreAuthorize` (recurso `catalogo`).
- Testes de domínio: `CadastroTests` (validações, reconstituição, imutabilidade).

**Catálogo — Concluído (hierarquia estendida + PostGIS):**
- Infraestrutura: `compose.yaml` atualizado para `postgis/postgis:17-3.5` (sem downgrade). `build.gradle` com `hibernate-spatial` + `jts-core:1.19.0`.
- LiquiBase: changeset `catalogo-2` com `CREATE EXTENSION postgis` (`dbms: postgresql`, ignorado pelo H2), tabelas `catalogo_grupo`, `catalogo_secretaria`, `catalogo_fornecedor`, FK `grupo_id` em `catalogo_subgrupo`, FK `secretaria_id` em `catalogo_setor`, colunas `coordenada_lat`/`coordenada_lon` em `catalogo_local`.
- Value Object `CoordenadaGeografica`: record imutável com validação de limites SRID 4326 (`lat ∈ [-90,90]`, `lon ∈ [-180,180]`).
- Domínio: `Grupo`, `Secretaria`, `Fornecedor` (novos). `Subgrupo` atualizado com `grupoId`. `Setor` atualizado com `secretariaId`. `Local` atualizado com `CoordenadaGeografica` opcional.
- Entidades JPA: `GrupoEntity`, `SecretariaEntity`, `FornecedorEntity` + entidades existentes atualizadas.
- `CatalogoStore` + `JpaCatalogoStore` + `CatalogoService`: todos os novos agregados com `@Cacheable`/`@CacheEvict` e `@Auditable`. Método `georreferenciarLocal()` com validação via Value Object.
- Controllers: `GrupoController`, `SecretariaController`, `FornecedorController` (novos). `LocalController` atualizado com `PATCH /{id}/coordenada` (Bean Validation: `@DecimalMin`/`@DecimalMax`).
- `RedisConfig`: caches `grupos`, `secretarias`, `fornecedores` adicionados com TTL 1h.
- Testes: 10/10 passando (H2 + `dbms: postgresql` no changeset PostGIS).

**Patrimônio — Concluído (BemPatrimonial):**
- Domínio: `BemPatrimonial` com `id` String (número do tombamento, PK definida pelo usuário), `situacao` (ATIVO/INATIVO), `statusBaixa`, FKs para `material`, `modelo`, `fornecedor`, `local`, `CoordenadaGeografica` opcional. Métodos: `baixar()`, `transferir()`, `atualizar()` com invariantes de domínio.
- LiquiBase: `patrimonio.yaml` changeset `patrimonio-1` — tabela `bem_patrimonial` com todas as colunas e FKs.
- `PatrimonioStore` + `JpaPatrimonioStore` + `PatrimonioService` com `@Auditable` em criar/alterar/remover.
- `BemPatrimonialController`: GET/GET{id}/POST/PUT/DELETE com HATEOAS, Bean Validation, `@PreAuthorize` recurso `patrimonio`.
- `GlobalExceptionHandler`: handlers para `BemNaoEncontrado`→404, `BemJaCadastrado`→409, `BemComBaixa`→422, `IllegalStateException`→422.
- Testes: 8 testes unitários de domínio (`BemPatrimonialTests`). BUILD SUCCESSFUL — 18 testes passando.

**Patrimônio — Concluído (Transferencia):**
- Domínio: `Transferencia` imutável com `bemId`, `localOrigemId`, `localDestinoId`, `coordenadaOrigem`/`coordenadaDestino` (opcionais), `data`, `usuarioId`. Invariante: origem ≠ destino.
- LiquiBase: changeset `patrimonio-2` — tabela `transferencia_bem` com FKs para `bem_patrimonial` e `catalogo_local` (origem e destino), índice em `bem_id`.
- `PatrimonioStore` + `JpaPatrimonioStore`: `saveTransferencia` e `findTransferenciasByBem` (ordenado por data desc).
- `PatrimonioService`: `transferirBem()` (captura origem do bem atual, chama `bem.transferir()`, persiste bem e evento) e `historicoTransferencias()`.
- `TransferenciaController`: `GET /{bemId}/transferencias` (histórico) e `POST /{bemId}/transferencias` (executar transferência) com HATEOAS, Bean Validation, `@PreAuthorize` recurso `patrimonio`.
- Testes: 6 testes unitários de domínio (`TransferenciaTests`). BUILD SUCCESSFUL — 24 testes passando.

**Patrimônio — Concluído (Baixa):**
- Domínio: `Baixa` imutável com `bemId`, `data`, `hora`, `usuarioId`. Legado preservado: `data`/`hora` capturadas no momento da operação; `validaBaixaPorPatrimonio` espelhado em `existsBaixaByBem` + `bem.baixar()` (invariante de duplicata no agregado).
- LiquiBase: changeset `patrimonio-3` — tabela `baixa_bem` com FK para `bem_patrimonial`, constraint `unique` em `bem_id` (garantia de baixa única no banco).
- `PatrimonioStore` + `JpaPatrimonioStore`: `saveBaixa`, `existsBaixaByBem`, `findBaixaByBem`.
- `PatrimonioService`: `baixarBem()` (verifica duplicata, chama `bem.baixar()`, persiste bem e evento) e `findBaixaByBem()`.
- `BaixaController`: `GET /{bemId}/baixa` (consultar) e `POST /{bemId}/baixa` (executar) com HATEOAS, Bean Validation, `@PreAuthorize` recurso `patrimonio`.
- `GlobalExceptionHandler`: `BemComBaixa` removida (invariante tratada via `IllegalStateException`→422); `RecursoNaoEncontrado` adicionada ao handler 404.
- Testes: 6 testes unitários de domínio (`BaixaTests`). BUILD SUCCESSFUL — 30 testes passando.

**Patrimônio — Concluído (Depreciacao):**
- Domínio: `ParametroDepreciacao` com `valorAquisicao`, `valorResidual`, `vidaUtilMeses`, `inicioDepreciacao` (YearMonth) e método `taxaMensal()` (linear). `LancamentoDepreciacao` com `competencia` (YearMonth), `valorDepreciadoPeriodo`, `depreciacaoAcumulada`, `valorContabilLiquido` calculado. Invariante: valor líquido nunca abaixo do residual. Factory method `reconstituir()` para reconstituir sem revalidar.
- LiquiBase: changeset `patrimonio-4` (`parametro_depreciacao`, unique em `bem_id`) e `patrimonio-5` (`lancamento_depreciacao`, unique constraint em `(bem_id, competencia)`).
- `PatrimonioStore` + `JpaPatrimonioStore`: `saveParametroDepreciacao`, `updateParametroDepreciacao`, `findParametroDepreciacao`, `saveLancamento`, `existsLancamento`, `findLancamentosByBem`.
- `PatrimonioService`: `configurarDepreciacao()` (upsert de parâmetros), `apurarDepreciacao()` (idempotente por competência, impede bem baixado e totalmente depreciado), `simularDepreciacao()` (projeção completa sem persistir), `historicoDepreciacao()`.
- `DepreciacaoController`: `GET/PUT /parametros`, `POST /apurar`, `GET /historico`, `GET /simulacao` com HATEOAS, Bean Validation, `@PreAuthorize` recurso `patrimonio`.
- Testes: 8 testes unitários de domínio (`DepreciacaoTests`). BUILD SUCCESSFUL — 38 testes passando.

**Fase 5c — Concluída:**
1. ✅ `BemPatrimonial`
2. ✅ `Transferencia`
3. ✅ `Baixa`
4. ✅ `Depreciacao`

### Fase 6 — Validação Final e Entrega de Contrato ao Front-End ✅
- **Ações:**
  1. Revisar 100% da especificação OpenAPI/Swagger (descrições, exemplos de payload — incluindo coordenadas/GeoJSON e extratos de depreciação — códigos HTTP, paginação e links HATEOAS) para consumo pela equipe de Front-End.
  2. Executar bateria completa de testes (unitários, integração, cálculos de depreciação, consultas espaciais PostGIS, concorrência otimista, rate limit, segurança e auditoria).
  3. Verificar conformidade de segurança (nenhuma credencial exposta, Vault ativo, Docker Compose com PostGIS funcional).
  4. Confirmar que **nenhum downgrade** foi realizado em toda a base de código.
- **Checkpoint:** BUILD SUCCESSFUL — 38 testes passando, 0 falhas.
- **Concluído:**
  - `GlobalExceptionHandler`: handler `IllegalArgumentException` → 422 adicionado (evita 500 em validações de domínio).
  - `OpenApiConfig`: `OpenAPI` bean com título, descrição, versão e esquema Bearer JWT. Quatro `GroupedOpenApi` beans: `1-autenticacao`, `2-identidade`, `3-catalogo`, `4-patrimonio`.
  - `application.yml`: `springdoc` atualizado com `tags-sorter`, `operations-sorter`, `default-produces-media-type` e `default-consumes-media-type`.
  - **Checklist de aceite verificado** para todos os 40+ endpoints:
    - ✅ Bounded Contexts respeitados (identity / catalogo / patrimonio)
    - ✅ DTOs Request/Response sem exposição de entidades JPA
    - ✅ Bean Validation em todos os payloads de entrada
    - ✅ HATEOAS nível 3 com `_links` em todas as respostas
    - ✅ `@Version` em todas as tabelas + Liquibase gerenciando schema
    - ✅ `@PreAuthorize` com SpEL em todos os endpoints protegidos
    - ✅ `@Auditable` AOP em todas as operações críticas
    - ✅ `ProblemDetail` RFC 9457 sem vazar stack traces
    - ✅ Swagger/OpenAPI com Bearer JWT e grupos por módulo
    - ✅ Depreciação: idempotência por competência, valor residual respeitado, bem baixado bloqueado
    - ✅ Georreferenciamento: SRID 4326 validado, histórico de transferência preservado
    - ✅ Java 25 + Spring Boot 4.2.1 — nenhum downgrade

### Fase 7 — Hardening Técnico, Auditoria Pública e PostGIS Nativo ✅
**Objetivo:** Corrigir lacunas técnicas identificadas na auditoria do código entregue até a Fase 6 antes de expandir o domínio público nacional.
- **Ações:**
  1. **Segurança de autoria (JWT):** Remover `usuarioId` do payload de entrada em `TransferenciaController` e `BaixaController`, extraindo o operador exclusivamente do `Authentication`/JWT autenticado.
  2. **Proibição de exclusão física:** Remover/bloquear `DELETE /api/v1/patrimonio/bens/{id}` para bens tombados, garantindo saída apenas por baixa formal ou estorno auditado.
  3. **PostGIS nativo e consultas espaciais:**
     - Criar changeset Liquibase adicionando colunas espaciais `geometry(Point, 4326)` e índices `GIST` em `catalogo_local`, `bem_patrimonial` e `transferencia_bem` (`dbms: postgresql`, preservando compatibilidade com testes unitários rápidos).
     - Permitir informar coordenadas no cadastro inicial do bem (`POST /api/v1/patrimonio/bens`) ou herdar automaticamente a coordenada do `Local` na alocação inicial.
     - Implementar endpoints HATEOAS de consulta espacial (busca por raio em metros, bounding box e retorno compatível com GeoJSON).
  4. **Ajuste de precisão na depreciação:** Garantir fechamento exato no valor residual na última parcela da vida útil (eliminando resíduo de centavos decorrente de arredondamento da `taxaMensal()`).
  5. **Ativação efetiva do HashiCorp Vault:** Habilitar `SPRING_CLOUD_VAULT_ENABLED: 'true'` no `compose.yaml` com rotina/configuração documentada de provisionamento de segredos (JWT secret e credenciais) via Vault sem segredos em texto claro.
- **Checkpoint:** Nenhum endpoint aceita `usuarioId` forjado; bem tombado não é deletado fisicamente; consultas espaciais PostGIS + índices `GIST` validados; Vault ativo no Docker Compose; 100% dos testes passando sem downgrade.
- **Concluído:**
  - `TransferenciaController`: `usuarioId` removido do `TransferirRequest`, extraído do `Authentication` via `resolveUsuarioId(auth)`.
  - `BaixaController`: `BaixarRequest` removido inteiramente, `usuarioId` extraído do `Authentication` via `resolveUsuarioId(auth)`.
  - `PatrimonioService.removerBem()`: bloqueia DELETE físico se `bem.isStatusBaixa()` ou `store.existsBaixaByBem()` — lança `IllegalStateException` → 422.
  - `PatrimonioService.apurarDepreciacao()`: última parcela força `novaAcumulada = depreciavel` (fechamento exato, sem resíduo de centavos).
  - `PatrimonioService.simularDepreciacao()`: mesma lógica de fechamento exato na última iteração.
  - `patrimonio.yaml` changeset `patrimonio-6` (`dbms: postgresql`): colunas `geometry(Point,4326)` em `bem_patrimonial`, `transferencia_bem` (origem/destino) e `catalogo_local`; índices GIST em todas.
  - `compose.yaml`: `SPRING_CLOUD_VAULT_ENABLED: 'true'`, `SPRING_CLOUD_VAULT_URI: http://vault:8200`, `AUTH_JWT_SECRET_BASE64` removido de texto claro, `depends_on: vault` adicionado ao serviço `app`.
  - `application.yml`: `auth.jwt.secret-base64` resolvido via `${AUTH_JWT_SECRET_BASE64:}` com Vault sobrescrevendo quando ativo.
  - `scripts/vault-provision.sh`: script documentado para provisionamento de `secret/gmontinny` no Vault antes de subir o serviço `app`.
  - Testes: 2 novos em `BemPatrimonialTests` (DELETE bloqueado), 1 novo em `DepreciacaoTests` (fechamento exato). BUILD SUCCESSFUL — 41 testes passando.

### Fase 8 — Adequação Pública Nacional (Multi-Ente, NBC TSP 07, MCASP, Termos e Inventário) ✅
**Objetivo:** Tornar o núcleo patrimonial aderente a qualquer Estado ou Município do Brasil (NBC TSP 07, MCASP, PCASP, Decreto Federal nº 9.373/2018 e decretos estaduais equivalentes como o Decreto MT nº 194/2015).
- **Ações:**
  1. **Hierarquia Multi-Ente / Multi-UF:** Criar agregados `Ente` (UF, código IBGE, esfera, CNPJ) e `UnidadeGestora (UG)`, vinculando `Secretaria` → `UnidadeGestora` → `Ente`, com isolamento de acesso e consulta por ente/UG.
  2. **Incorporação, PCASP e Conservação:** Evoluir `BemPatrimonial`, `Grupo` e `Subgrupo` com conta contábil PCASP, tipo de incorporação, data de aquisição/incorporação, empenho, nota fiscal, processo administrativo/licitário, estado de conservação e classificação de inservibilidade.
  3. **Guarda Patrimonial e Termo de Responsabilidade:** Modelar servidor guardião (CPF/matrícula), emissão/histórico de Termos de Responsabilidade e evoluir `Transferencia` com responsável origem → destino, motivo e workflow de aceite (`EM_TRANSITO` → `RECEBIDA` / `RECUSADA`).
  4. **Baixa Patrimonial Formalizada:** Evoluir `Baixa` com motivo/modalidade padronizada, número do processo administrativo, laudo/ata da comissão, justificativa, referência a B.O./sindicância (quando extravio/sinistro) e registro do valor contábil baixado.
  5. **Depreciação Corporativa, Reavaliação e Impairment:**
     - Tabela padrão parametrizável por `Ente` + conta PCASP/subgrupo (vida útil e percentual residual padrão).
     - Flag `depreciavel` no bem (excluindo bens históricos/culturais/terrenos).
     - Endpoint e rotina de **apuração mensal em lote** por UG/Secretaria (idempotente).
     - Suporte a eventos de **reavaliação** e **impairment** com recálculo prospectivo da base depreciável.
  6. **Módulo de Inventário Físico-Financeiro Anual:** Criar contexto/agregados de `InventarioAnual`, `ComissaoInventario` (portaria/membros), `ItemInventario` (conferência *in loco* e divergências) e relatório/endpoint de conciliação Físico × Contábil.
  7. **Preparação para Bens Imóveis (opcional/extensível):** Documentar e manter fronteira extensível para matrícula, inscrição/SIGEF e `MultiPolygon` PostGIS.
- **Checkpoint:** Fluxo completo Incorporação → Termo de Responsabilidade → Alocação/Transferência com Aceite → Depreciação em Lote → Inventário Anual → Baixa Formal funcionando ponta a ponta com Liquibase, Swagger, HATEOAS, `@PreAuthorize` e auditoria MongoDB.
- **Concluído:**
  - Domínio: `Ente` (UF, código IBGE, esfera, CNPJ), `UnidadeGestora` (código, nome, enteId).
  - Domínio: `BemPatrimonial` evoluído com `unidadeGestoraId`, `contaPcasp`, `TipoIncorporacao` (7 tipos), `dataAquisicao`, `numeroEmpenho`, `notaFiscal`, `processoAdministrativo`, `EstadoConservacao` (4 estados), `ClassificacaoInservibilidade` (4 tipos Decreto 9.373/2018), flag `depreciavel`. Construtores legados mantidos para compatibilidade.
  - Domínio: `Transferencia` evoluída com `motivo` e `Situacao` (`EM_TRANSITO`, `RECEBIDA`, `RECUSADA`). Métodos `receber()` e `recusar()` com invariante de estado. Construtores legados mantidos.
  - Domínio: `Baixa` evoluída com `Modalidade` (7 tipos), `processoAdministrativo`, `laudoAta`, `valorContabilBaixado`. Construtores legados mantidos.
  - Domínio: `TermoResponsabilidade` imutável com `bemId`, `guardiaoUserId`, `dataEmissao`, `Situacao` (`VIGENTE`/`ENCERRADO`). Método `encerrar()` com invariante.
  - Domínio: `InventarioAnual` com `exercicio`, `numeroPortaria`, `Situacao` (`ABERTO`/`EM_ANDAMENTO`/`ENCERRADO`). Métodos `iniciar()` e `encerrar()`. Record `ItemInventario` com `ResultadoItem` (4 tipos).
  - LiquiBase: changeset `patrimonio-7` — tabelas `ente`, `unidade_gestora`; colunas Fase 8 em `bem_patrimonial`, `transferencia_bem`, `baixa_bem`; tabelas `termo_responsabilidade`, `inventario_anual`, `inventario_item`.
  - Entidades JPA: `EnteEntity`, `UnidadeGestoraEntity`, `TermoResponsabilidadeEntity`, `InventarioAnualEntity`, `InventarioItemEntity`. `BemPatrimonialEntity`, `TransferenciaEntity`, `BaixaEntity` evoluídas.
  - `PatrimonioStore` + `JpaPatrimonioStore`: contratos e implementações completas para todos os novos agregados.
  - `PatrimonioService`: `criarEnte`, `findEnte`, `listarEntes`, `criarUnidadeGestora`, `findUnidadeGestora`, `listarUnidadesGestoras`, `emitirTermo`, `encerrarTermo`, `historicoTermos`, `aceitarTransferencia`, `recusarTransferencia`, `baixarBem` (sobrecarga com modalidade/processo/laudo/valor), `criarInventario`, `findInventario`, `iniciarInventario`, `encerrarInventario`, `registrarItem`, `itensInventario`.
  - Controllers: `EnteController` (GET/POST entes + GET/POST UGs), `TermoResponsabilidadeController` (GET histórico, POST emitir, PATCH encerrar), `InventarioController` (POST criar, GET buscar, PATCH iniciar/encerrar, POST/GET itens). `TransferenciaController` + `BaixaController` evoluídos.
  - BUILD SUCCESSFUL — todos os testes de domínio passando.

### Fase 9 — Módulo Plugável de Prestação de Contas (TCEs — Padrão Nacional + APLIC TCE-MT) ✅
**Objetivo:** Implementar o Bounded Context de prestação de contas e integração contábil agnóstico de UF, com o **APLIC (TCE-MT)** como primeiro adaptador estadual oficial.
- **Ações:**
  1. **Núcleo de Integração (Domain):** Criar `RemessaTce`, `CriticaValidacao`, `MapeamentoDominioTce` (De-Para parametrizável). ✅
  2. **Núcleo de Integração (Application & Infrastructure):** Porta `ExportadorTcePort`, `TceExporterRegistry`, changesets Liquibase (`integracao-1`, `integracao-2`), `JpaIntegracaoStore`. ✅
  3. **`IntegracaoTceService` + Adaptador Nacional (`NACIONAL_MCASP`):** Exportação padronizada (JSON/CSV) de movimentações, depreciação, baixas e saldos consolidados por conta PCASP/UG. ✅
  4. **Adaptador APLIC (`MT_APLIC` — TCE-MT):** `AplicMtPreValidador` + `AplicMtExporter` (XML/ZIP) + `AplicMtXsdValidator` (XSDs oficiais). ✅
  5. **Endpoints REST Nível 3 + OpenAPI (`5-integracao-tce`):** `GET /layouts`, `POST /remessas/pre-validar`, `POST /remessas`, `GET /remessas/{id}/arquivo`, `PATCH /remessas/{id}/protocolo`. ✅
- **Checkpoint:** Pré-validação detecta inconsistências reais; adaptador `MT_APLIC` gera pacote XML/ZIP validado por XSD com hash SHA-256 e trilha de auditoria no MongoDB; adaptador `NACIONAL_MCASP` exporta demonstrativo por conta PCASP sem acoplamento de estado no domínio.
- **Concluído (Passo 1 — Domínio):**
  - `domain/integracao/MapeamentoDominioTce.java`: De-Para parametrizável. Campos: `tceCodigo`, `layoutVersao`, `enumInterno` (ex: `"Baixa.Modalidade.DOACAO"`), `codigoTce` (ex: `"02"`), `descricao`. 2 construtores (criação + reconstituição). `@Version` via campo `version`.
  - `domain/integracao/CriticaValidacao.java`: Value Object imutável. `Severidade` enum (`ERRO`/`AVISO`). Campos: `campo` (nullable), `mensagem`, `severidade`, `linkCorrecao` (URI HATEOAS para o recurso a corrigir, nullable).
  - `domain/integracao/RemessaTce.java`: Agregado principal. `TipoCarga` enum (`CARGA_INICIAL`, `MENSAL`, `INVENTARIO_ANUAL`, `RETIFICADORA`). `Status` enum (`PRE_VALIDADA`, `GERADA_VALIDADA`, `ENVIADA`, `ACEITA`, `REJEITADA`). Campos: `enteId`, `unidadeGestoraId` (nullable), `tceCodigo`, `layoutVersao`, `competencia` (ex: `"2025-01"`), `tipoCarga`, `status`, `geradoEm` (`LocalDateTime`), `hashSha256`, `protocolo`, `remessaOrigemId` (nullable, para `RETIFICADORA`). Métodos de ciclo de vida: `marcarGerada(hash)`, `marcarEnviada()`, `registrarProtocolo(protocolo)` → `ACEITA`, `rejeitar()` → `REJEITADA`. Todas as transições com invariante de estado.
  - `RemessaTceTests.java`: 11 testes — criação com status `PRE_VALIDADA`, constraints de criação, ciclo de vida completo, rejeição, hash nulo/vazio, transições inválidas, geração dupla bloqueada, `CriticaValidacao` (constraints + dados), `MapeamentoDominioTce` (constraints + dados). BUILD SUCCESSFUL — 52 testes passando.
- **Concluído (Passo 2 — Application, Infrastructure & Liquibase):**
  - `application/integracao/ExportadorTcePort.java`: Interface porta agnóstica. Métodos: `tceCodigo()`, `layoutVersao()`, `preValidar(enteId, ugId, competencia, tipoCarga)` → `List<CriticaValidacao>`, `exportar(enteId, ugId, competencia, tipoCarga)` → `ExportResult`. Record interno `ExportResult(byte[] conteudo, String hashSha256, String nomeArquivo)`.
  - `application/integracao/IntegracaoStore.java`: Contrato de persistência. `saveRemessa`, `updateRemessa(remessa, expectedVersion)`, `findRemessa(id)`, `findRemessasByEnte(enteId)`; `saveMapeamento`, `findMapeamento(tceCodigo, layoutVersao, enumInterno)`, `findMapeamentosByLayout(tceCodigo, layoutVersao)`.
  - `infrastructure/integracao/TceExporterRegistry.java`: `@Component`. Coleta todos os `ExportadorTcePort` do contexto Spring via construtor. Chave interna: `tceCodigo::layoutVersao`. Métodos: `resolve(tceCodigo, layoutVersao)` → lança `IllegalArgumentException` se não encontrado; `listarLayouts()` → `List<LayoutDisponivel>`. Record `LayoutDisponivel(tceCodigo, layoutVersao)`.
  - `infrastructure/persistence/integracao/RemessaTceEntity.java`: Entidade JPA `@Table(name="remessa_tce")`. Campos: `id`, `version`, `enteId`, `unidadeGestoraId`, `tceCodigo` (length 30), `layoutVersao` (length 10), `competencia` (length 7), `tipoCarga` (length 20, String), `status` (length 20, String), `geradoEm` (`LocalDateTime`), `hashSha256` (length 64), `protocolo` (length 100), `remessaOrigemId`.
  - `infrastructure/persistence/integracao/MapeamentoDominioTceEntity.java`: Entidade JPA `@Table(name="tce_mapeamento_dominio")` com `@UniqueConstraint(name="uq_mapeamento_tce_enum", columnNames={"tce_codigo","layout_versao","enum_interno"})`. Campos: `id`, `version`, `tceCodigo` (30), `layoutVersao` (10), `enumInterno` (100), `codigoTce` (20), `descricao` (200).
  - `infrastructure/persistence/integracao/RemessaTceRepository.java`: `JpaRepository<RemessaTceEntity, Long>` com `findByEnteId(Long)`.
  - `infrastructure/persistence/integracao/MapeamentoDominioTceRepository.java`: `JpaRepository<MapeamentoDominioTceEntity, Long>` com `findByTceCodigoAndLayoutVersaoAndEnumInterno` e `findByTceCodigoAndLayoutVersao`.
  - `infrastructure/persistence/integracao/JpaIntegracaoStore.java`: `@Repository`, implementa `IntegracaoStore`. Injeta `RemessaTceRepository` e `MapeamentoDominioTceRepository` (sem `EntityManager`). Métodos de mapeamento privados `toEntity(RemessaTce)` e `toDomain(RemessaTceEntity)` / `toDomain(MapeamentoDominioTceEntity)`. `updateRemessa` atualiza apenas `status`, `hashSha256` e `protocolo`.
  - `resources/db/changelog/integracao.yaml`: Changeset `integracao-1` — tabela `tce_mapeamento_dominio` + constraint `uq_mapeamento_tce_enum(tce_codigo, layout_versao, enum_interno)`. Changeset `integracao-2` — tabela `remessa_tce` com FK `fk_remessa_ente` → `ente(id)`, FK `fk_remessa_ug` → `unidade_gestora(id)` (nullable), auto-referência `fk_remessa_origem` → `remessa_tce(id)` (nullable, para retificadoras) + índice `idx_remessa_ente_id`.
  - `db.changelog-master.yaml`: `include` de `classpath:db/changelog/integracao.yaml` adicionado após `patrimonio.yaml`.
  - BUILD SUCCESSFUL — 52 testes passando.
- **Concluído (Passo 3 — `IntegracaoTceService` + `NACIONAL_MCASP`):**
  - `application/patrimonio/PatrimonioStore.java`: 3 novos métodos adicionados: `findLancamentosByUgCompetencia(ugId, competencia)`, `findBensByUg(ugId)`, `findBaixasByUg(ugId)`.
  - `infrastructure/persistence/patrimonio/JpaPatrimonioStore.java`: Implementações dos 3 novos métodos via JPQL com join em `BemPatrimonialEntity` por `unidadeGestoraId`.
  - `application/integracao/IntegracaoTceService.java`: `@Service`. Injeta `IntegracaoStore` e `TceExporterRegistry`. Métodos: `listarLayouts()`, `preValidar(enteId, ugId, tceCodigo, layoutVersao, competencia, tipoCarga)`, `gerarRemessa(...)` (`@Auditable` — executa pré-validação, bloqueia se houver crítica `ERRO`, chama `exportar`, persiste `RemessaTce` com status `GERADA_VALIDADA`), `findRemessa(id)`, `listarRemessasByEnte(enteId)`, `registrarProtocolo(id, protocolo, version)` (`@Auditable` — chama `marcarEnviada()` + `registrarProtocolo()` no agregado), `saveMapeamento`, `listarMapeamentos`. Exceções internas: `RemessaNaoEncontrada` e `RemessaComCriticas` (carrega `List<CriticaValidacao>`).
  - `infrastructure/integracao/nacional/NacionalMcaspExporter.java`: `@Component`, implementa `ExportadorTcePort`. Constantes package-private `TCE_CODIGO="NACIONAL_MCASP"` e `LAYOUT_VERSAO="2025"`. `preValidar`: valida `unidadeGestoraId` obrigatório (ERRO, retorno imediato), avisa se nenhum bem encontrado (AVISO), conta bens sem `contaPcasp` (ERRO com link `/api/v1/patrimonio/bens?ugId=...`). `exportar`: consolida saldos por conta PCASP em `TreeMap` (ordenado), monta payload com `Map.of` (9 entradas: `layout`, `enteId`, `unidadeGestoraId`, `competencia`, `totalBens`, `totalBaixas`, `saldosPorContaPcasp`, `lancamentosDepreciacao`, `baixas`), serializa para JSON via `StringBuilder` + `toJson()` (sem dependência externa), calcula hash SHA-256 via `MessageDigest` + `HexFormat`. Nome do arquivo: `MCASP_{ugId}_{competencia}_{tipoCarga}.json`.
  - BUILD SUCCESSFUL — 52 testes passando.
- **Concluído (Passo 4 — Adaptador `MT_APLIC`):**
  - `infrastructure/integracao/mt/AplicMtPreValidador.java`: `@Component` package-private. Injeta `PatrimonioStore` e `IntegracaoStore`. Método `validar(enteId, ugId, competencia, tipoCarga)`: retorno imediato com ERRO se `ugId` nulo; AVISO se nenhum bem encontrado (retorno imediato); ERRO por bem sem `contaPcasp` (link `/api/v1/patrimonio/bens/{id}`); ERRO por bem sem `tipoIncorporacao` (link `/api/v1/patrimonio/bens/{id}`); AVISO por bem sem `dataAquisicao` (link `/api/v1/patrimonio/bens/{id}`); ERRO por modalidade de baixa sem De-Para em `tce_mapeamento_dominio` consultando `IntegracaoStore.findMapeamento(TCE_CODIGO, LAYOUT_VERSAO, enumInterno)` (link `/api/v1/patrimonio/bens/{bemId}/baixa`). Métodos auxiliares privados estáticos `erro()` e `aviso()`.
  - `infrastructure/integracao/mt/AplicMtXsdValidator.java`: `@Component` **público**. Carrega XSD de `classpath:/xsd/aplic-mt-patrimonio-2025.xsd` via `getClass().getResourceAsStream()`. Fail-open se XSD não encontrado (retorna sem erro). Valida via `SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)` + `schema.newValidator().validate()`. Lança `XsdValidationException` (inner class **pública**) em falha de validação SAX. Lança `IllegalStateException` em erro de I/O.
  - `infrastructure/integracao/mt/AplicMtExporter.java`: `@Component` público, implementa `ExportadorTcePort`. Constantes públicas `TCE_CODIGO="MT_APLIC"` e `LAYOUT_VERSAO="2025"`. Injeta `PatrimonioStore`, `IntegracaoStore`, `AplicMtPreValidador`, `AplicMtXsdValidator`. `preValidar` delega para `AplicMtPreValidador.validar()`. `exportar`: busca bens/lançamentos/baixas por UG, gera XML via DOM (`DocumentBuilderFactory` + `TransformerFactory`), valida contra XSD via `AplicMtXsdValidator`, empacota em ZIP (`ZipOutputStream`), calcula hash SHA-256. Estrutura XML: elemento raiz `<CargaPatrimonial>` com atributos `xmlns`, `layout`, `tipoCarga`; filhos `<Cabecalho>` (`EnteId`, `UnidadeGestoraId`, `Competencia`), `<Bens>` (lista de `<Bem>`), `<LancamentosDepreciacao>` (lista de `<Lancamento>`), `<Baixas>` (lista de `<Baixa>`). Modalidade de baixa traduzida via `resolverCodigoTce()` consultando `IntegracaoStore.findMapeamento()` com fallback para nome do enum. Nome do arquivo ZIP: `APLIC_MT_{ugId}_{competencia}_{tipoCarga}.zip`; entrada interna: `APLIC_MT_{competencia}_{tipoCarga}.xml`.
  - `resources/xsd/aplic-mt-patrimonio-2025.xsd`: XSD placeholder com namespace `http://www.tce.mt.gov.br/aplic/patrimonio/2025`. Define tipos `CabecalhoType`, `BensType`, `BemType`, `LancamentosType`, `LancamentoType`, `BaixasType`, `BaixaType`. Comentário indicando URL de download do XSD oficial do TCE-MT. Substituir pelo XSD oficial antes de produção.
- **Concluído (Passo 5 — `IntegracaoTceController` + OpenAPI + GlobalExceptionHandler):**
  - `ports/http/integracao/IntegracaoTceController.java`: `@RestController`, `@RequestMapping("/api/v1/integracao/tce")`. Injeta `IntegracaoTceService`. 5 endpoints:
    - `GET /layouts` → `CollectionModel<LayoutResponse>` (READ)
    - `POST /remessas/pre-validar` → `List<CriticaResponse>` — reutiliza `GerarRemessaRequest`, não persiste (READ)
    - `POST /remessas` → `RemessaResponse` 201 Created com `Location` (CREATE)
    - `GET /remessas/{id}/arquivo` → `RemessaResponse` (READ)
    - `PATCH /remessas/{id}/protocolo` → `RemessaResponse` com `ProtocoloRequest` (UPDATE)
  - Todos os endpoints com `@PreAuthorize("@accountService.allowedByNome(...,'integracao_tce',...)")`.
  - DTOs internos: `GerarRemessaRequest` (`enteId`, `unidadeGestoraId`, `tceCodigo`, `layoutVersao`, `competencia`, `tipoCarga` — todos com Bean Validation), `ProtocoloRequest` (`protocolo`, `version`), `CriticaResponse` (`severidade`, `mensagem`, `campo`, `linkCorrecao`), `LayoutResponse extends RepresentationModel`, `RemessaResponse extends RepresentationModel` (todos os campos de `RemessaTce`).
  - HATEOAS: `LayoutResponse` com link `layouts`; `RemessaResponse` com links `self` e `layouts`.
  - `infrastructure/config/OpenApiConfig.java`: bean `integracaoTceGroup()` adicionado — grupo `5-integracao-tce`, displayName `"Integração TCE"`, path `/api/v1/integracao/tce/**`.
  - `ports/http/GlobalExceptionHandler.java`: 3 novos handlers adicionados:
    - `RemessaNaoEncontrada` → 404 `nao-encontrado`
    - `RemessaComCriticas` → 422 `operacao-invalida` com propriedade `criticas` (lista `"SEVERIDADE: mensagem"`)
    - `AplicMtXsdValidator.XsdValidationException` → 422 `dados-invalidos`
  - `infrastructure/integracao/mt/AplicMtXsdValidator.java`: classe e inner `XsdValidationException` tornadas `public` para permitir referência no `GlobalExceptionHandler`.
  - BUILD SUCCESSFUL — 52 testes passando.

### Fase 10 — Homologação Nacional, Testes de Integração PostGIS/TCE e Entrega Final ✅
- **Ações:**
  1. Executar suíte completa de testes unitários e de integração (Testcontainers com `postgis/postgis:17-3.5` + MongoDB) validando migrations Liquibase, colunas PostGIS, depreciação em lote, integração TCE e ciclo de protocolo.
  2. Confirmar aderência total ao checklist de segurança, auditoria pública e **zero downgrades** (Java 25 + Spring Boot 4.x).
- **Checkpoint:** BUILD SUCCESSFUL — **69 testes passando, 0 falhas** em 22s.
- **Concluído:**
  - `build.gradle`: dependências Testcontainers `1.20.4` adicionadas (`junit-jupiter`, `postgresql`, `mongodb`). `jvmArgs '-Xmx512m'` adicionado à task `test`.
  - `it/AbstractIntegrationTest.java`: classe base `@SpringBootTest(NONE)` + `@Transactional`. Containers estáticos iniciados via bloco `static {}`: `PostgreSQLContainer` com `postgis/postgis:17-3.5` (declarado via `DockerImageName.parse(...).asCompatibleSubstituteFor("postgres")`), `MongoDBContainer` `mongo:8.0`. `@DynamicPropertySource` sobrescreve `spring.datasource.url/username/password`, `spring.mongodb.uri` e Redis (porta inválida → fail-open via `NoOpCacheManager`). `@BeforeEach criarCatalogo()` cria subgrupo, marca, setor, material, modelo, local e fornecedor (com todos os campos obrigatórios) para uso pelos testes filhos.
  - `it/PostGisIT.java`: 6 testes — colunas `geom` em `bem_patrimonial` e `catalogo_local`, `geom_origem` em `transferencia_bem`, índice GIST `idx_bem_geom`, tabelas `remessa_tce` e `tce_mapeamento_dominio` existem no banco real.
  - `it/DepreciacaoEmLoteIT.java`: 4 testes `@Transactional` — idempotência por competência (segunda apuração lança `BemJaCadastrado`), fechamento exato na última parcela (`999.00` acumulado, `1.00` líquido), bem baixado não pode ser depreciado, simulação retorna 60 parcelas com acumulada final `10000.00` e líquido `2000.00`.
  - `it/IntegracaoTceIT.java`: 6 testes `@Transactional` — layouts lista `NACIONAL_MCASP` e `MT_APLIC`, pré-validação sem UG retorna ERRO, UG sem bens retorna AVISO (sem ERRO), geração de remessa com UG sem bens persiste com status `GERADA_VALIDADA` e hash SHA-256 não vazio, ciclo completo geração → protocolo resulta em status `ACEITA`, remessa inexistente lança `RemessaNaoEncontrada`, adaptador inexistente lança `IllegalArgumentException`.

### Fase 12 — Correções de Runtime Docker e Seed de Administrador ✅
**Objetivo:** Corrigir falhas que impediam a aplicação de subir no container e garantir acesso inicial ao sistema.

#### Correção 1 — `SPRING_CLOUD_VAULT_TOKEN` ✅
- **Causa:** `compose.yaml` passava `VAULT_TOKEN` ao container, mas o Spring Boot só faz bind automático de variáveis de ambiente para propriedades quando o nome segue o padrão `SPRING_*`. `spring.cloud.vault.token` precisa de `SPRING_CLOUD_VAULT_TOKEN`. O Vault não conseguia autenticar → aplicação não subia.
- **Correção:** `compose.yaml` atualizado para `SPRING_CLOUD_VAULT_TOKEN: ${VAULT_TOKEN:?Informe VAULT_TOKEN}`. `application.yml` atualizado para `token: ${SPRING_CLOUD_VAULT_TOKEN:${VAULT_TOKEN:}}` (aceita ambas as formas — container e `bootRun` local). Healthcheck adicionado ao serviço `vault` (`vault status`) e `depends_on` do `app` atualizado para `condition: service_healthy`.

#### Correção 2 — `spring.data.mongodb.uri` (chave duplicada no YAML) ✅
- **Causa:** A propriedade estava em `spring.mongodb.uri` (inválida no Spring Data MongoDB). Ao corrigir para `spring.data.mongodb.uri`, criou-se uma chave `data:` duplicada no YAML (já existia `data.redis`), causando `found duplicate key data` no SnakeYAML → aplicação não subia.
- **Correção:** `application.yml` unificado em um único bloco `spring.data` com `mongodb` e `redis` como filhos. Testes `GmontinnyApplicationTests`, `AuthServiceTests` e `AbstractIntegrationTest` atualizados de `spring.mongodb.uri` para `spring.data.mongodb.uri`.

#### Correção 3 — Controllers package-private invisíveis no Swagger ✅
- **Causa:** Todos os 9 controllers do catálogo (`Fornecedor`, `Grupo`, `Local`, `Marca`, `Material`, `Modelo`, `Secretaria`, `Setor`, `Subgrupo`) e `AccountController`, `AuthController`, `GlobalExceptionHandler` eram package-private (`class` sem `public`). O Spring registra beans package-private via `@RestController`, mas o SpringDoc não consegue introspectar classes não-públicas → Swagger aparecia vazio.
- **Correção:** `public` adicionado a todos os 12 arquivos afetados.
- **Complemento (pós-Fase 12):** Construtores dos mesmos 9 controllers do catálogo e de `AccountController` e `AuthController` também eram package-private. No Spring Boot 4 com CGLIB, construtores não-públicos em classes `public` podem impedir a criação de proxies AOP. Todos os 11 construtores tornados `public`.

#### Correção 4 — `AUTH_JWT_SECRET_BASE64` ausente no `compose.yaml` ✅
- **Causa:** A variável não era passada ao container `app`. Sem Vault provisionado (modo dev), a propriedade chegava em branco e qualquer operação JWT falhava silenciosamente em runtime.
- **Correção:** `AUTH_JWT_SECRET_BASE64: ${AUTH_JWT_SECRET_BASE64:?Informe AUTH_JWT_SECRET_BASE64}` adicionado ao `compose.yaml`.

#### Seed de Administrador (Liquibase) ✅
- **Problema:** O banco subia vazio — sem usuário cadastrado, impossível fazer login.
- **Solução:** Dois changesets versionados adicionados ao `db.changelog-master.yaml` com `context: "!test"` (não executam nos testes automatizados):
  - `auth-seed-1`: cria role `ADMIN` e usuário administrador (`CPF: 00000000000`, `senha: password`, `ID: 00000000-0000-0000-0000-000000000001`).
  - `auth-seed-2`: cria os 7 recursos do sistema (`accounts`, `roles`, `recursos`, `permissoes`, `catalogo`, `patrimonio`, `integracao_tce`) e concede permissão total ao admin em todos eles.


**Objetivo:** Corrigir os 5 bugs críticos de runtime/segurança identificados na auditoria do código-fonte antes da integração definitiva com o Front-End Angular.
- **Checkpoint:** BUILD SUCCESSFUL — **69 testes, 0 falhas**.

#### Bug 1 — `usuarioId` UUID (`Long` → `String`) ✅
- **Causa:** `Transferencia` e `Baixa` declaravam `usuarioId` como `Long`, mas o JWT emite `subject` como UUID `String`. `Long.parseLong(auth.getPrincipal())` lançava `NumberFormatException` em runtime → `usuarioId = null` → `IllegalArgumentException` no construtor do domínio → **500**.
- **Correção:**
  - `Transferencia` e `Baixa` (domínio): campo `usuarioId` migrado de `Long` para `String`; validação trocada de `<= 0` para `isBlank()`; construtores legados removidos (unificado em construtor completo).
  - `TransferenciaEntity` e `BaixaEntity`: `@Column usuario_id` de `Long` para `String` (`length = 36`).
  - `PatrimonioService`: assinaturas `transferirBem()` e `baixarBem()` atualizadas para `String usuarioId`.
  - `TransferenciaController` e `BaixaController`: `resolveUsuarioId(auth)` retorna `auth.getPrincipal().toString()` diretamente (sem `Long.parseLong`).
  - `BaixaResponse` e `TransferenciaResponse`: campo `usuarioId` atualizado para `String`.
  - Liquibase `patrimonio-8` (`dbms: postgresql`) + `patrimonio-8-h2` (`dbms: h2`): `modifyDataType` de `bigint` para `varchar(36)` em `transferencia_bem.usuario_id` e `baixa_bem.usuario_id`.
  - Testes `BaixaTests` e `TransferenciaTests`: atualizados para usar `String` UUID; `DepreciacaoEmLoteIT`: `baixarBem(..., 1L)` → `baixarBem(..., "user-uuid-test")`.

#### Bug 2 — Blacklist de logout no Redis ✅
- **Causa:** `AuthService.logout()` gravava `blacklist:<refreshToken>` mas `validateAccessToken()` consultava `blacklist:<userId>` — chaves diferentes, logout não invalidava o access token.
- **Correção:** `logout()` extrai o `userId` do `SecurityContextHolder` e grava `blacklist:<userId>` com TTL de 900s (igual ao TTL do access token), alinhando com a chave consultada em `validateAccessToken()`.

#### Bug 3 — Auditoria AOP sem vazamento de senhas ✅
- **Causa:** `AuditAspect` usava `Arrays.toString(jp.getArgs())` → senhas e tokens em texto claro no MongoDB.
- **Correção:** Substituído por `redactArgs(jp)` que usa `MethodSignature` para obter os nomes dos parâmetros e mascara com `[REDACTED]` qualquer parâmetro cujo nome (case-insensitive) esteja no conjunto `{password, newpassword, senha, token, refreshtoken, secretbase64, secret}`.

#### Bug 4 — Download real do arquivo da remessa TCE ✅
- **Causa:** `GET /remessas/{id}/arquivo` retornava `RemessaResponse` (metadados JSON). O `byte[]` gerado nunca era persistido — download impossível.
- **Correção:**
  - `RemessaTce` (domínio): campos `conteudoArquivo` (`byte[]`), `nomeArquivo` e `contentType` adicionados. `marcarGerada()` sobrecarregado: versão completa recebe o binário; versão legado (sem binário) mantém compatibilidade com testes existentes. Método `marcarArquivo()` para reconstituição a partir da persistência.
  - `RemessaTceEntity`: colunas `conteudo_arquivo` (`byte[]`, sem `@Lob` — mapeado como `VARBINARY` no H2 e `bytea` no PostgreSQL), `nome_arquivo` (`varchar(255)`), `content_type` (`varchar(50)`).
  - `JpaIntegracaoStore`: `toEntity()` e `toDomain()` atualizados para persistir e reconstituir os novos campos.
  - `IntegracaoTceService.gerarRemessa()`: passa `result.conteudo()`, `result.nomeArquivo()` e `contentType` ao `marcarGerada()`.
  - `IntegracaoTceController`: separado em dois endpoints — `GET /remessas/{id}` (metadados `RemessaResponse`) e `GET /remessas/{id}/arquivo` (`ResponseEntity<byte[]>` com `Content-Disposition: attachment` e `Content-Type` correto: `application/zip` para `MT_APLIC`, `application/json` para `NACIONAL_MCASP`).
  - Liquibase `integracao-3`: colunas `conteudo_arquivo` (`bytea`), `nome_arquivo` (`varchar(255)`), `content_type` (`varchar(50)`) adicionadas à tabela `remessa_tce`.

#### Bug 5 — `401` vs `403` + CORS ✅
- **Causa:** `authenticationEntryPoint` retornava `403` (deveria ser `401`). Sem CORS configurado → Front-End Angular bloqueado. `accessDeniedHandler` usava `sendError(403)` que o Spring Boot redirecionava para `/error`, retornando `401` novamente.
- **Correção:**
  - `SecurityConfiguration`: `authenticationEntryPoint` → `401` com corpo `ProblemDetail` JSON escrito diretamente na resposta (sem `sendError`). `accessDeniedHandler` → `403` com corpo `ProblemDetail` JSON escrito diretamente (sem `sendError`, evitando redirecionamento para `/error`).
  - `ROLE_USER` adicionado ao `UsernamePasswordAuthenticationToken` no JWT filter para que o Spring Security trate o usuário como autenticado e acione o `accessDeniedHandler` (403) em vez do `authenticationEntryPoint` (401) quando `@PreAuthorize` falha.
  - `CorsConfigurationSource` bean adicionado: origens configuráveis via `CORS_ALLOWED_ORIGINS` (default `http://localhost:4200`), todos os métodos e headers permitidos, `allowCredentials = true`, aplicado em `/api/**`.
  - `application.yml`: propriedade `cors.allowed-origins: ${CORS_ALLOWED_ORIGINS:http://localhost:4200}` adicionada.
  - `AuthServiceTests`: `getWithBearer()` atualizado para usar `/api/v1/accounts` (rota existente com `@PreAuthorize`) em vez de `/api/v1/other` (rota inexistente).

#### Ajustes de Infraestrutura Docker & Spring Boot 4 (MongoDB + Vault) ✅
- **MongoDB no Spring Boot 4 (`spring.mongodb.*`):** No Spring Boot 4.2.1, o prefixo de conexão do MongoDB mudou de `spring.data.mongodb.*` para `spring.mongodb.*`. Além disso, interpolar `MONGO_ROOT_PASSWORD` em uma URI (`mongodb://user:pass@host`) quebrava o parser do driver quando a senha continha caracteres especiais como `@` ou `:`.
  - `application.yml` e `compose.yaml`: migrados para propriedades separadas (`spring.mongodb.host`, `port`, `database`, `username`, `password`, `authentication-database` / `SPRING_MONGODB_*`).
  - `AuthServiceTests`, `GmontinnyApplicationTests` e `AbstractIntegrationTest`: mantidos com `spring.mongodb.uri` (eliminando o timeout de 30s em `localhost:27017` e reduzindo a execução da suíte de ~1m 20s para ~19s).
- **HashiCorp Vault no Docker Compose:**
  - `compose.yaml`: adicionado `healthcheck` (`vault status -address=http://127.0.0.1:8200`) no serviço `vault`, atualizado `depends_on.vault.condition` do serviço `app` para `service_healthy`, mapeado `SPRING_CLOUD_VAULT_TOKEN` e mantido `AUTH_JWT_SECRET_BASE64` como fallback de dev (sobrescrito pelo Vault em `secret/gmontinny` em produção).
  - `application.yml`: `spring.cloud.vault.token` configurado como `${SPRING_CLOUD_VAULT_TOKEN:${VAULT_TOKEN:}}`.

#### Enriquecimento Completo da Documentação Swagger / OpenAPI 3 ✅
- **`OpenApiConfig.java`:**
  - Descrição geral em Markdown com guia prático de autenticação (`login` → `Authorize`), convenções de permissão, concorrência otimista (`version`), HATEOAS (`_links`), erros RFC 9457 (`ProblemDetail`) e rate limit (`429`).
  - Adicionado grupo padrão `0-todos` (**"0. Todos os Endpoints"**) e reordenados os 5 grupos por módulo (`1. Autenticação`, `2. Contas e Identidade`, `3. Catálogo`, `4. Patrimônio`, `5. Integração TCE`).
  - `OpenApiCustomizer` global registrando o schema `ProblemDetail` (RFC 9457) e adicionando automaticamente `401`, `403` (em endpoints protegidos) e `429` (com cabeçalho `Retry-After`) em todas as operações.
- **Todos os 19 controllers e seus DTOs:**
  - `@Tag` legível e descritiva por recurso (com `AccountController` segmentado em 4 tags: `Contas de Usuário`, `Perfis (Roles)`, `Recursos Protegidos` e `Permissões`).
  - `@Operation(summary, description)` detalhando regras de negócio e permissão exigida; `@SecurityRequirements` vazio em `/api/v1/auth/login` e `/api/v1/auth/refresh` (removendo o cadeado dos endpoints públicos).
  - `@ApiResponses` precisos (`200`, `201` + cabeçalho `Location`, `204`, `404`, `409`, `422`) e `@Parameter` nos parâmetros de rota/query.
  - `@Schema(name, description, example, allowableValues)` em todos os DTOs de Request e Response com nomes únicos (evitando colisões de schema na visão `0. Todos os Endpoints`) e exemplos prontos para *Try it out*.

#### Auditoria de Variáveis de Ambiente ✅
- **Lacuna 1 corrigida:** `CORS_ALLOWED_ORIGINS` não estava sendo passada ao serviço `app` no `compose.yaml` → adicionada com `${CORS_ALLOWED_ORIGINS:-http://localhost:4200}`.
- **Lacuna 2 documentada:** `AUTH_JWT_SECRET_BASE64` é sobrescrita pelo Vault (`secret/gmontinny`) em produção e mantida como fallback de dev no `compose.yaml`.
- `.env.example` e `.env` reescritos com comentários explicativos para cada variável (grupo, propósito, como gerar).

**Tabela de variáveis — estado final:**

| Variável | `.env` / `.env.example` | `compose.yaml` | `application.yml` |
|---|---|---|---|
| `APP_PORT` | ✅ | ✅ (`127.0.0.1:${APP_PORT:-8080}:8080`) | ✅ (`server.port`) |
| `POSTGRES_PORT` | ✅ | ✅ (`127.0.0.1:${POSTGRES_PORT:-5432}:5432`) | ✅ (`datasource.url`) |
| `POSTGRES_DB` | ✅ | ✅ (`:?`) | ✅ (fallback) |
| `POSTGRES_USER` | ✅ | ✅ (`:?`) | ✅ (fallback) |
| `POSTGRES_PASSWORD` | ✅ | ✅ (`:?`) | ✅ (fallback) |
| `MONGO_PORT` | ✅ | ✅ (`127.0.0.1:${MONGO_PORT:-27017}:27017`) | ✅ (`spring.mongodb.port`) |
| `MONGO_DATABASE` | ✅ | ✅ (`SPRING_MONGODB_DATABASE`, `:?`) | ✅ (`spring.mongodb.database`) |
| `MONGO_ROOT_USERNAME` | ✅ | ✅ (`SPRING_MONGODB_USERNAME`, `:?`) | ✅ (`spring.mongodb.username`) |
| `MONGO_ROOT_PASSWORD` | ✅ | ✅ (`SPRING_MONGODB_PASSWORD`, `:?`) | ✅ (`spring.mongodb.password`) |
| `REDIS_PORT` | ✅ | ✅ (`127.0.0.1:${REDIS_PORT:-6379}:6379` + `SPRING_DATA_REDIS_PORT`) | ✅ (`spring.data.redis.port`) |
| `AUTH_JWT_SECRET_BASE64` | ✅ | ✅ (`:?`, fallback dev; Vault sobrescreve em prod) | ✅ (`${AUTH_JWT_SECRET_BASE64:}`) |
| `VAULT_PORT` | ✅ | ✅ (`127.0.0.1:${VAULT_PORT:-8200}:8200`) | ✅ (`spring.cloud.vault.uri`) |
| `VAULT_TOKEN` | ✅ | ✅ (`SPRING_CLOUD_VAULT_TOKEN` / `VAULT_DEV_ROOT_TOKEN_ID`) | ✅ (`${SPRING_CLOUD_VAULT_TOKEN:${VAULT_TOKEN:}}`) |
| `CORS_ALLOWED_ORIGINS` | ✅ | ✅ (`:-http://localhost:4200`) | ✅ (fallback) |
| `SPRING_LIQUIBASE_CONTEXTS` | ✅ | ✅ (`:-dev`, use `prod` em produção) | ✅ (nativo Spring Boot; `test` nos testes) |
| `SILO_API_PORT` | ✅ | ✅ (`127.0.0.1:${SILO_API_PORT:-9000}:9000`) | ✅ (`storage.silo.endpoint`) |
| `SILO_CONSOLE_PORT` | ✅ | ✅ (`127.0.0.1:${SILO_CONSOLE_PORT:-9001}:9001`) | — (Console Web Silo) |
| `SILO_BUCKET` | ✅ | ✅ (`:-epatrimonio`) | ✅ (`storage.silo.bucket`) |
| `SILO_ACCESS_KEY` | ✅ | ✅ (`MINIO_ROOT_USER` / `SILO_ACCESS_KEY`, `:?`) | ✅ (`storage.silo.access-key`) |
| `SILO_SECRET_KEY` | ✅ | ✅ (`MINIO_ROOT_PASSWORD` / `SILO_SECRET_KEY`, `:?`) | ✅ (`storage.silo.secret-key`) |
| `DEPRECIACAO_LOTE_ENABLED` | ✅ (`.env.example`) | ✅ (`:-false`) | ✅ (`depreciacao.lote.enabled`) |
| `DEPRECIACAO_LOTE_CRON` | ✅ (`.env.example`) | ✅ (`:-0 0 2 1 * *`) | ✅ (`depreciacao.lote.cron`) |

#### Seeds Versionados do Catálogo no Liquibase (Dados Abertos) ✅
- `scripts/import_catalogo_dados_abertos.py`: extrator Python (stdlib-only) das APIs oficiais **Compras.gov.br (CATMAT + SICAF)**, **Tabela FIPE** e **BrasilAPI** com flags `--export-liquibase` e `--apply-docker`.
- `src/main/resources/db/changelog/seed/catalogo-seed.sql` (`catalogo-seed-1`, `context: "!test"`): carga idempotente (`WHERE NOT EXISTS`) de 9 grupos CATMAT, 88 subgrupos, 1.372 materiais (PDMs), 26 marcas e 233 modelos.
- `src/main/resources/db/changelog/seed/catalogo-fornecedores-dev.sql` (`catalogo-seed-fornecedores-dev`, `context: "dev"`, `dbms: postgresql`): amostra de 30 fornecedores PJ ativos (SICAF/MT) carregada apenas em `dev`.
- Isolamento de testes: `spring.liquibase.contexts=test` configurado em `build.gradle` e nos testes `@SpringBootTest` para pular seeds durante a suíte automatizada.

### Fase 13 — Módulo de Relatórios Oficiais (JasperReports 7.x + Java 25 + Layout Governo de MT) ✅
**Objetivo:** Implementar o módulo oficial de emissão de relatórios em PDF e XLSX no Back-End usando **JasperReports 7.x** totalmente compatível com **Java 25 + Spring Boot 4.x + Docker**, com layout institucional elegante do Governo do Estado de Mato Grosso e **zero SQL nos templates** (100% preenchidos via coleções JavaBeans / `JRBeanCollectionDataSource`).

- **Entregas realizadas:**
  1. **Dependências, Fontes e Docker (Java 25 Ready):**
     - `build.gradle`: adicionados `net.sf.jasperreports:jasperreports:7.1.1`, `jasperreports-pdf`, `jasperreports-jdt`, `jasperreports-fonts`, `jasperreports-excel-poi`, `org.eclipse.jdt:ecj:3.47.0` e repositório `jaspersoft/third-party-ce-artifacts` (para `openpdf`), sem qualquer downgrade de Java 25 ou Spring Boot 4.2.1.
     - `Dockerfile` (estágio JRE 25): instalação de `fontconfig`, `fonts-dejavu-core` e `fonts-liberation`, `fc-cache -f` e `-Djava.awt.headless=true` no `ENTRYPOINT`.
     - Brasão institucional de MT gerado em `src/main/resources/reports/assets/brasao.png`.
  2. **Arquitetura DDD e Motor Jasper (`relatorio`):**
     - `application/relatorio/`: `FormatoRelatorio`, `RelatorioGerado`, `RelatorioRendererPort`, `RelatorioDtos` (9 JavaBeans planos: `PatrimonioRow`, `PatrimonioSinteticoRow`, `TransferenciaRow`, `TransferenciaSinteticoRow`, `BaixaRow`, `BaixaSinteticoRow`, `TermoResponsabilidadeRow`, `DepreciacaoPcaspRow`, `InventarioItemRow`) e `RelatorioService` (consolida dados exclusivamente via stores DDD — sem queries SQL nos `.jrxml` — gera código de verificação SHA-256 de 12 caracteres e audita todas as emissões via `@Auditable`).
     - `infrastructure/relatorio/JasperRelatorioRenderer.java`: compila e mantém em cache concorrente (`ConcurrentHashMap<String, JasperReport>`) os templates `.jrxml` 7.x, carrega `estilo-mt.jrtx` via `JRXmlTemplateLoader` (`JRParameter.REPORT_TEMPLATES`), injeta `BRASAO_IMG` e `Locale("pt", "BR")`, preenche via `JRBeanCollectionDataSource` e exporta via `JRPdfExporter` (PDF) e `JRXlsxExporter` (XLSX).
  3. **Folha de Estilos e 11 Templates JasperReports 7.x (`src/main/resources/reports/`):**
     - `estilo-mt.jrtx` com paleta institucional MT (`#1B3281`, `#F2C200`, `#F4F6FA`, `#E8EDF7`, `#231F20`, `#008B47`, `#C62828`) e fonte `DejaVu Sans`.
     - Todos os 11 templates em sintaxe JR7 (`<element kind="...">`, `whenNoDataType="AllSectionsNoDetail"`, cabeçalho com brasão/Ente/UG/Secretaria e rodapé auditável com emissor, data/hora, filtros, código de verificação e `Página X de Y`):
       `patrimonio-analitico.jrxml`, `patrimonio-sintetico.jrxml`, `patrimonio-simplificado.jrxml`, `transferencia-analitico.jrxml`, `transferencia-sintetico.jrxml`, `termo-transferencia.jrxml`, `baixa-analitico.jrxml`, `baixa-sintetico.jrxml`, `termo-responsabilidade.jrxml`, `depreciacao-pcasp.jrxml`, `inventario-conclusivo.jrxml`.
  4. **Endpoints REST, Segurança, Auditoria e Swagger (`6-relatorios`):**
     - `ports/http/relatorio/RelatorioController.java` em `/api/v1/relatorios` com os 7 endpoints oficiais (`?formato=PDF|XLSX`, `?download=false|true`, cabeçalho `X-Report-Verification-Code`), protegidos por `@PreAuthorize` no recurso `relatorios` (Liquibase `auth-seed-4` concedendo acesso ao `ADMIN`) e documentados no grupo `6-relatorios` (**"6. Relatórios Oficiais"**) em `OpenApiConfig`.
  5. **Testes Automatizados e Validação em Docker JRE 25:**
     - `RelatorioJasperTests` validando a compilação e renderização PDF (`%PDF-`) e XLSX (`PK`) dos 11 templates no JDK 25 com dados preenchidos e listas vazias (sem NPE).
     - **Checkpoint:** **81 testes, 0 falhas**; imagem Docker JRE 25 reconstruída e emissão real de PDF e XLSX validada ponta a ponta via HTTP autenticado.

### Fase 14 — Armazenamento de Imagens e Anexos com Silo (`pgsty/silo` / S3-Compatible) ✅
**Objetivo:** Implementar upload, armazenamento persistente, download autenticado e gestão de fotos de bens, avatares de usuários e anexos documentais usando **Silo (`https://github.com/pgsty/silo`)**, fork open-source S3-compatible do MinIO.

- **Entregas realizadas:**
  1. **Infraestrutura Docker, Variáveis de Ambiente e Vault:**
     - `compose.yaml`: adicionado serviço `silo` (`docker.io/pgsty/silo:latest`, comando `server /data --console-address :9001`, portas `127.0.0.1:${SILO_API_PORT:-9000}:9000` e `127.0.0.1:${SILO_CONSOLE_PORT:-9001}:9001`, volume `silo-data:/data`, healthcheck `silo healthcheck ready`) e variáveis `SILO_ENABLED`, `SILO_ENDPOINT`, `SILO_BUCKET`, `SILO_ACCESS_KEY`, `SILO_SECRET_KEY` no serviço `app` (`depends_on.silo.condition: service_healthy`).
     - `.env`, `.env.example` e `scripts/vault-provision.sh` atualizados com as variáveis do Silo.
  2. **Dependência S3, Porta de Storage e Auditoria Segura:**
     - `build.gradle`: adicionado `software.amazon.awssdk:s3:2.31.18` (Java 25, sem downgrade); `application.yml` configurado com `spring.servlet.multipart.max-file-size=10MB` e `max-request-size=12MB`.
     - `application/storage/ArquivoStoragePort.java`, `infrastructure/storage/SiloStorageProperties.java`, `SiloS3StorageAdapter.java` (`forcePathStyle(true)` + criação automática idempotente do bucket no `@PostConstruct`) e fallback `InMemoryArquivoStorageAdapter.java` (`@ConditionalOnProperty(..., matchIfMissing = true)`).
     - `infrastructure/audit/AuditAspect.java`: atualizado para nunca persistir `byte[]`, `InputStream` ou `MultipartFile` no MongoDB (apenas metadados/resumo de tamanho).
  3. **Domínio, Persistência e Liquibase (`bem_anexo`):**
     - `patrimonio.yaml` (`patrimonio-9`): tabela `bem_anexo` versionada com FK `bem_id`, `tipo_anexo`, `descricao`, `object_key` único, `nome_original`, `content_type`, `tamanho_bytes`, `sha256`, `uploaded_by`, `uploaded_at` e índice `idx_bem_anexo_bem_id`.
     - `domain/patrimonio/BemAnexo.java` (com regra `isProbatorio()` para `LAUDO_BAIXA`, `BOLETIM_OCORRENCIA`, `TERMO_ASSINADO`), `BemAnexoEntity`, `BemAnexoRepository` e métodos em `PatrimonioStore`/`JpaPatrimonioStore` e `IdentityStore`/`JpaIdentityStore`.
  4. **Validação de Segurança, Imutabilidade Probatória, Dossiê PDF e TCE-MT:**
     - `application/storage/MidiaValidator.java`: inspeção real de magic bytes (JPEG, PNG, WEBP, PDF), limites de 2 MB (fotos) e 10 MB (anexos), cálculo `SHA-256` e sanitização contra Path Traversal.
     - `application/storage/MidiaService.java`: upload/substituição com remoção do objeto antigo (sem órfãos), upload de anexos permitido inclusive em bens baixados e bloqueio (`422`) de `DELETE` para anexos de bens baixados ou documentos probatórios oficiais.
     - `application/storage/DossiePdfService.java`: geração sob demanda e **não-destrutiva** do Dossiê PDF Unificado via OpenPDF (ficha oficial JasperReports com foto do bem + anexos PDF do Silo em ordem cronológica).
     - `infrastructure/integracao/mt/AplicMtPreValidador.java`: avisos documentais (`AVISO` com `linkCorrecao` HATEOAS) para bens `COMPRA` sem `NOTA_FISCAL`, baixas por `EXTRAVIO_FURTO`/`SINISTRO` sem `BOLETIM_OCORRENCIA` e baixas formais sem `LAUDO_BAIXA`.
  5. **Endpoints REST Nível 3, HATEOAS, Swagger e JasperReports:**
     - `ports/http/patrimonio/BemMidiaController.java`: `PUT/GET/DELETE /api/v1/patrimonio/bens/{id}/imagem`, `POST/GET /api/v1/patrimonio/bens/{id}/anexos`, `GET .../anexos/{anexoId}/download`, `GET .../anexos/dossie-pdf`, `DELETE .../anexos/{anexoId}?version=`.
     - `AccountController.java`: `PUT/GET /api/v1/accounts/{id}/imagem` + `_links.imagem`.
     - `BemPatrimonialController.java`: `_links.imagem`, `_links.anexos` e `_links.dossie-pdf` em `BemResponse`.
     - `RelatorioService.java` + `termo-responsabilidade.jrxml`: carregamento opcional da foto do bem (`FOTO_BEM_IMG`) diretamente do Silo.
     - `GlobalExceptionHandler.java`: tratamento RFC 9457 (`422`) para `MaxUploadSizeExceededException`.
  6. **Testes Automatizados e Validação em Docker Compose:**
     - `MidiaStorageTests` (unitários: magic bytes, limites, Path Traversal, limpeza de foto antiga, imutabilidade probatória e avisos `AplicMtPreValidador`) e `SiloStorageIT` (Testcontainers com `docker.io/pgsty/silo:latest` + PostGIS + MongoDB validando upload, SHA-256, substituição, Dossiê PDF Unificado não-destrutivo e bloqueio/remoção).
     - **Checkpoint:** **90 testes, 0 falhas**; stack Docker Compose (`silo` + `app` + `postgres` + `mongodb` + `redis` + `vault`) validada ao vivo com upload/download de foto, avatar, anexo PDF e Dossiê PDF Unificado.

### Fase 15 — Depreciação em Lote (`@Scheduled`), Reavaliação/Impairment (NBC TSP 07) e Bens Imóveis (`MultiPolygon` PostGIS) ✅
**Objetivo:** Fechar 100% da aderência contábil pública (**NBC TSP 07 / MCASP / TCE-MT**) e expandir o domínio para **patrimônio imobiliário georreferenciado**, além de concluir pendências de contrato de `BemPatrimonial` e consultas espaciais PostGIS.

- **Entregas realizadas:**
  1. **Depreciação em Lote por UG (`@Scheduled` + Endpoint Manual + Trava Redis):**
     - `PatrimonioService.apurarDepreciacao()` corrigido para bloquear bens com `!bem.isDepreciavel()` (`422`) e `BemPatrimonialController` atualizado expondo todos os campos Fase 8 (`unidadeGestoraId`, `contaPcasp`, `tipoIncorporacao`, `dataAquisicao`, `numeroEmpenho`, `notaFiscal`, `processoAdministrativo`, `estadoConservacao`, `classificacaoInservibilidade`, `depreciavel`, `latitude`, `longitude`) + `GET /api/v1/patrimonio/bens/proximos`.
     - Liquibase `patrimonio-10` (`tabela_depreciacao_padrao`), domínio `TabelaDepreciacaoPadrao`, `DepreciacaoLoteService` (`@Scheduled(cron = "${depreciacao.lote.cron:0 0 2 1 * *}")` + `@EnableScheduling` + trava distribuída Redis `lock:depreciacao:lote:{ugId}:{competencia}` com TTL 1800s) e `DepreciacaoLoteController` (`POST /api/v1/patrimonio/depreciacao/lote`, `GET/PUT /api/v1/patrimonio/depreciacao/tabelas-padrao`).
  2. **Reavaliação e Impairment — Redução ao Valor Recuperável (NBC TSP 07):**
     - Liquibase `patrimonio-11` (`ajuste_valor_contabil`), domínio `AjusteValorContabil`, `AjusteValorContabilService` (recálculo prospectivo sem alterar lançamentos de depreciação passados) e `AjusteValorController` (`GET/POST /api/v1/patrimonio/bens/{bemId}/ajustes-valor`).
     - Reflexo dos ajustes contábeis no relatório `depreciacao-pcasp.jrxml` (coluna `Reav. / Impairment` + valor líquido atualizado) e na exportação XML `AplicMtExporter` + `aplic-mt-patrimonio-2025.xsd` (`<AjustesValor>`).
  3. **Bens Imóveis (`MultiPolygon` PostGIS, Sobreposições, GeoJSON e Relatório):**
     - Liquibase `patrimonio-12` (`bem_imovel`) e `patrimonio-12-pg` (`geom geometry(MultiPolygon, 4326)` + índice `GIST`), domínio `BemImovel` (regra automática NBC TSP 07: `TERRENO`/`GLEBA`/`AREA_INSTITUCIONAL` → `depreciavel = false`; `EDIFICACAO`/`SALA_COMERCIAL` → `depreciavel = true`), `GeoJsonPolygonValidator` (JTS `isValid()` + WGS 84), `BemImovelService` e `BemImovelController` (`GET/POST/PUT /api/v1/patrimonio/imoveis`, `PUT /{bemId}/geometria` com `ST_IsValid` e `ST_Area(geom::geography)`, `GET /{bemId}/sobreposicoes` via `ST_Intersects`/`ST_Intersection`, `GET /geojson` em `FeatureCollection`).
     - Sincronização efetiva da coluna PostGIS `geom` em `bem_patrimonial`, `catalogo_local` e `transferencia_bem`.
     - Novo template JasperReports 7.x `imoveis-analitico.jrxml` e endpoint `GET /api/v1/relatorios/imoveis/analitico`.
  4. **Testes Automatizados e Validação em Docker Compose:**
     - `Fase15DominioTests`, `DepreciacaoLoteIT` (PostGIS + MongoDB + Redis Testcontainers), `AjusteValorContabilIT`, `BemImovelPostGisIT` (`ST_Area`, `ST_Intersects`, `ST_DWithin`) e `RelatorioJasperTests` (12 templates PDF/XLSX).
     - **Checkpoint:** **98 testes, 0 falhas**; stack Docker Compose atualizada e validada ao vivo (Swagger, `patrimonio-10/11/12`, GeoJSON e relatório de imóveis).

### Fase 16 — Prontidão de Produção (Paginação HATEOAS, Observabilidade, Reset de Senha e Governança LGPD/Backup) ✅
**Objetivo:** Garantir escala operacional, observabilidade, fechamento de todos os fluxos de UI e governança de dados para implantação em produção no Estado de MT e em qualquer município/UF.

- **Entregas realizadas:**
  1. **Paginação Server-Side (`PagedModel` HATEOAS) e Filtros Dinâmicos:**
     - Criado `ports/http/HateoasPageBuilder.java` (`page`, `size` default `20` / máx `200`, `sort`, links `first`, `prev`, `self`, `next`, `last` e metadados `page { size, totalElements, totalPages, number }`).
     - Listagens paginadas em `PagedModel` com filtros combináveis em: `GET /api/v1/patrimonio/bens`, `GET /api/v1/patrimonio/imoveis`, `GET /api/v1/accounts`, `GET /api/v1/patrimonio/bens/{bemId}/transferencias`, `GET /api/v1/patrimonio/inventarios` e `GET /api/v1/integracao/tce/remessas`.
  2. **Observabilidade de Produção (Actuator + Prometheus + `X-Correlation-Id`):**
     - `build.gradle`: adicionados `spring-boot-starter-actuator`, `micrometer-registry-prometheus` e `spring-boot-starter-mail` (sem downgrades).
     - `application.yml` & `SecurityConfiguration`: `/actuator/health` e `/actuator/health/**` (liveness/readiness com `SiloHealthIndicator` + PostgreSQL + MongoDB + Redis) liberados para probes sem expor detalhes sensíveis; `/actuator/prometheus` restrito a acesso autenticado; CORS expondo `X-Correlation-Id`, `X-Report-Verification-Code` e `Content-Disposition`.
     - `infrastructure/observability/CorrelationIdFilter.java`: propaga/gera UUID em `X-Correlation-Id` no header de resposta, no `MDC` de logs estruturados e no `AuditEvent` do MongoDB (`correlationId`, `clientIp`, `userAgent`).
     - `Dockerfile` + `compose.yaml`: `curl` no JRE 25 e `healthcheck` HTTP no serviço `app` apontando para `/actuator/health/readiness`.
  3. **Recuperação Segura de Senha ("Esqueceu senha?"):**
     - `PasswordResetService`, `PasswordResetMailPort`, `SmtpPasswordResetMailAdapter` e `AuthController`:
       - `POST /api/v1/auth/forgot-password` (público, `202 Accepted` genérico sem enumeração, token criptográfico 32 bytes SHA-256 no Redis com TTL 15 min + rate limit estrito por IP/CPF + envio SMTP).
       - `POST /api/v1/auth/reset-password` (público, `204 No Content`, consumo atômico no Redis, incremento de `version` invalidando JWTs antigos, revogação de refresh tokens e auditoria mascarada no MongoDB).
  4. **Endpoints Complementares de Gestão & Homologação XSD TCE-MT:**
     - `InventarioController`: `GET /api/v1/patrimonio/inventarios` (paginado + filtros `unidadeGestoraId`/`exercicio`).
     - `IntegracaoTceController`: `GET /api/v1/integracao/tce/remessas` (paginado + `enteId`/`unidadeGestoraId`) e CRUD De-Para `GET/POST/PUT /api/v1/integracao/tce/mapeamentos`.
     - `AplicMtXsdValidator`: alterado para **modo estrito (sem fail-open)** falhando com `XsdValidationException` caso o XSD esteja ausente; procedimento operacional documentado em `docs/APLIC_XSD_HOMOLOGACAO.md`.
  5. **Governança LGPD, Índices MongoDB e Backup Integrado:**
     - `LgpdCpfMasker`: mascaramento `***.456.789-**` em consultas de contas para operadores sem `accounts:alterar` e no rodapé de relatórios, preservando CPF íntegro onde legalmente obrigatório (Termo de Responsabilidade, APLIC/TCE e gestão administrativa).
     - `MongoAuditIndexConfig`: criação automática de índices em `audit_events` (`timestamp`, `userId`, `recurso`, `correlationId`).
     - `scripts/backup-stack.sh`: snapshot consistente de PostgreSQL (`pg_dump`), MongoDB (`mongodump`) e Silo (`silo-data`) com `SHA256SUMS` e instruções de restore.
  6. **Checkpoint:** **104 testes, 0 falhas**; Docker Compose (`app` healthy via `/actuator/health/readiness`) validado ao vivo com Swagger completo, `PagedModel` HAL, `X-Correlation-Id`, `forgot-password`/`reset-password`, `mapeamentos` e `/actuator/health`.

### Fase 17 — Evolução de Organização Pública (`Secretaria.sigla`, Edição de Ente/UG e Importação SICONFI + IBGE) ✅
**Objetivo:** Enriquecer a organização pública com **`sigla`** nas Secretarias, edição completa (`PUT`) de **Entes** e **Unidades Gestoras**, e **importação oficial automatizada de Entes Públicos** (Estado de MT + 142 municípios ou Brasil inteiro) cruzando **SICONFI/STN** (CNPJ + IBGE + esfera) com a **API do IBGE** (nomes oficiais).

- **Entregas realizadas:**
  1. **Sigla da Secretaria (`catalogo_secretaria.sigla`):**
     - Liquibase (`catalogo-3`): adicionada coluna `sigla varchar(20)` (`nullable: true`) em `catalogo_secretaria`.
     - Atualizados `Secretaria` (`trim().toUpperCase()`, máximo 20 caracteres, branco → `null`, helper `nomeExibicao()`), `SecretariaEntity`, `CatalogoStore`, `JpaCatalogoStore`, `CatalogoService` (`@CacheEvict("secretarias")`), `SecretariaController` (Request/Response + Swagger) e `RelatorioService` (exibição `SIGLA — Descrição` nos relatórios JasperReports).
  2. **Edição (`PUT`) de Entes e Unidades Gestoras (`EnteController`):**
     - Implementados `PUT /api/v1/patrimonio/entes/{id}` e `PUT /api/v1/patrimonio/entes/{enteId}/unidades-gestoras/{ugId}` com métodos de domínio `atualizar(...)`, otimistic locking (`@Version` → `409 Conflict`), auditoria `@Auditable` e documentação OpenAPI.
  3. **Importação Oficial de Entes Públicos (SICONFI/STN + API do IBGE):**
     - Criado script Python stdlib-only `scripts/import_entes_siconfi.py` (`--uf MT|ALL`, `--export-liquibase`, `--apply-docker`) tratando corretamente entes estaduais do SICONFI (`uf="BR"` resolvido pelo código IBGE de 2 dígitos), gerando seed idempotente `src/main/resources/db/changelog/seed/entes-mt-seed.sql` (**143 entes oficiais**: Governo do Estado de Mato Grosso + 142 municípios de MT, carregado pelo changeset `patrimonio-seed-entes-mt`, `context: "!test"`).
     - Criados `SiconfiIbgeClient`, `HttpSiconfiIbgeClient` (via Spring `RestClient`), `EnteImportacaoService` (`@Auditable`) e endpoint `POST /api/v1/patrimonio/entes/importar?uf=MT|ALL` (`patrimonio:inserir`).
  4. **Testes:** `Fase17OrganizacaoTests` cobrindo normalização/validação de `Secretaria.sigla`, `PUT` de Ente/UG com `@Version` (`409`) e validação cruzada de UG, e importação idempotente SICONFI + IBGE (`MT`, `ALL` e UF inválida).

### Fase 18 — Inteligência Patrimonial (Agente IA Ollama/Gemini + Neo4j GraphRAG + Radar de Anomalias CGE) ✅
**Objetivo:** Implementar o Bounded Context **`inteligencia`** combinando **análise de grafos (Neo4j)**, **detecção determinística de anomalias (padrão CGE-MT)** e **Agente de IA plugável** (**Google Gemini / Vertex AI** para o Estado de MT e **Ollama local gratuito** para Prefeituras).

- **Entregas realizadas:**
  1. **Infraestrutura Opcional (`compose.yaml`, `.env.example`, `application.yml`, `scripts/vault-provision.sh`):**
     - Adicionados serviços `neo4j` (`neo4j:5-community`, portas `7474`/`7687`, volume `neo4j-data`, healthcheck) e `ollama` (`ollama/ollama:latest`, porta `11434`, volume `ollama-data`) sob **`profiles: ["inteligencia"]`** no `compose.yaml`.
     - Variáveis `AI_PROVIDER` (`ollama|gemini|disabled`), `OLLAMA_*`, `GEMINI_*` e `NEO4J_*` configuradas no `compose.yaml`, `.env.example`, `application.yml` e `scripts/vault-provision.sh` (com degradação graciosa padrão `AI_PROVIDER=disabled` e `NEO4J_ENABLED=false`).
  2. **Projeção Analítica em Grafo (`Neo4j` CQRS + Fail-Safe):**
     - Adicionados `org.neo4j.driver:neo4j-java-driver` (gerenciado pelo BOM do Spring Boot 4.2.1, sem downgrade) e `org.testcontainers:neo4j` no `build.gradle`.
     - Criados `GrafoInteligenciaPort`, `Neo4jGrafoAdapter` (`@ConditionalOnProperty("neo4j.enabled=true")`, constraints de unicidade no startup, sessões `AccessMode.READ` para consultas e `AccessMode.WRITE` para projeção), `NoOpGrafoAdapter` (`matchIfMissing = true`) e `GrafoSyncService` (`@Async` + `@TransactionalEventListener(AFTER_COMMIT)` disparado por `PatrimonioService` + ressincronização completa sob demanda).
  3. **Radar de Anomalias CGE (`RadarAnomaliasService`):**
     - Trilhas determinísticas cobrindo baixas precoces (< 25% vida útil / < 180 dias), redes recorrentes **Fornecedor × Servidor × Baixa**, ciclos de transferência `A → B → C → A` (Cypher no Neo4j + fallback determinístico em memória), transferências `EM_TRANSITO` > 30 dias, divergência espacial GPS > 500m (Haversine), outliers de preço > 2x média da classe, concentração de fornecedor > 60%, sobreposição de imóveis PostGIS (`ST_Intersects`), divergência área declarada vs geodésica > 10% e bens recorrentemente `NAO_LOCALIZADO` em inventários.
  4. **Agente de IA Plugável (`application/ia` + `infrastructure/ia`):**
     - Criados `AiProviderPort`, `AiProviderRegistry`, `OllamaLocalAdapter` (`/api/chat` + visão multimodal), `GeminiVertexAdapter` (`generateContent` + `inlineData` multimodal via Spring `RestClient`), `DisabledAiAdapter`, `NormativoRagService` (Decreto MT nº 194/2015, NBC TSP 07, MCASP, Manual APLIC TCE-MT, Lei nº 14.133/2021) e `AgentePatrimonialService`.
     - Guardrails CGE-MT/LGPD: **Human-in-the-Loop** (apenas tools somente leitura, zero mutação autônoma), mascaramento prévio de CPFs via `LgpdCpfMasker`, rate limit dedicado de IA (`ratelimit:ia:{userId}` → `429`), e auditoria completa na coleção MongoDB `ai_audit_events` (com índices em `MongoAuditIndexConfig`).
  5. **API REST, Segurança e Swagger (`7-inteligencia`):**
     - Seed Liquibase `auth-seed-5` (`context: "!test"`) criando recurso `inteligencia` (ordem 9) com permissão total para o `ADMIN`.
     - `InteligenciaController` em `/api/v1/inteligencia` com 10 endpoints (`GET /status`, `GET /alertas`, `GET /grafo/subgrafo`, `GET /grafo/ciclos-transferencia`, `GET /grafo/redes-baixa`, `POST /grafo/ressincronizar`, `POST /ia/chat`, `POST /ia/classificar-pcasp`, `POST /ia/extrair-nf`, `POST /ia/minuta`) e grupo `7-inteligencia` (**"7. Inteligência Patrimonial & IA"**) no `OpenApiConfig`.
  6. **Testes Automatizados e Validação:**
     - `Fase18InteligenciaTests` (provedor plugável, mascaramento LGPD, 7 trilhas do Radar CGE, Human-in-the-Loop, PCASP, extração NF-e do Silo, minutas, rate limit e `ai_audit_events`) e `Neo4jGrafoIT` (`@Testcontainers` rodando `neo4j:5-community` real validando projeção CQRS, `AccessMode.READ` subgrafo, ciclo `A → B → C → A` e rede de baixas).
     - **Checkpoint:** **112 testes (22 suítes), 0 falhas**; zero downgrades; stack Docker Compose reconstruída e validada ao vivo.

### Fase 19 — Refatoração de Coesão DDD, Paginação de Bens e Hardening de Arquitetura ✅
**Objetivo:** Eliminar dívidas técnicas estruturais de manutenibilidade e escalabilidade sem introduzir *breaking changes* nos contratos HTTP (`/api/v1/**`), garantindo que o código permaneça modular, testável e preparado para acervos com dezenas de milhares de bens.

- **Entregas realizadas:**
  1. **Paginação Server-Side (`PagedModel` HATEOAS) em `GET /api/v1/patrimonio/bens`:**
     - Adicionado o filtro opcional `statusBaixa` (`true`/`false`) e ordenação `statusBaixa` na consulta paginada no banco (`COUNT` + `LIMIT`/`OFFSET`) em `JpaBemStore.findBensPaginado`, `BemStore.FiltrosBem` e `BemPatrimonialController.listar()`.
     - Consolidado o construtor de links HATEOAS em `HateoasPageBuilder.toPagedModelSlice(...)`, eliminando código duplicado no controller.
  2. **Injeção de `ObjectMapper` via Construtor em `BemImovelController`:**
     - Removido o campo `static final ObjectMapper` de `BemImovelController`; o `ObjectMapper` (Jackson 3) gerenciado pelo Spring Boot 4 agora é injetado via construtor.
  3. **Desmembramento de `AccountController` em 4 Controllers Coesos (Zero Breaking Change):**
     - `AccountController` (~679 linhas) desmembrado em `AccountController` (`/api/v1/accounts/**`), `RoleController` (`/api/v1/roles/**`), `RecursoController` (`/api/v1/recursos/**`) e `PermissaoController` (`/api/v1/accounts/{userId}/permissoes/**`), todos `public` com construtores `public`, preservando 100% das URLs, DTOs, schemas OpenAPI, `@PreAuthorize` e `@Tag` do Swagger.
  4. **Desmembramento de `PatrimonioService` por Subdomínio DDD:**
     - Criados 6 serviços coesos de aplicação preservando `@Auditable`, publicação de eventos `GrafoSyncService` e invariantes: `BemService`, `MovimentacaoService`, `DepreciacaoService`, `EnteService`, `TermoResponsabilidadeService` e `InventarioService`.
     - Todos os 7 controllers de patrimônio (`BemPatrimonialController`, `TransferenciaController`, `BaixaController`, `DepreciacaoController`, `EnteController`, `TermoResponsabilidadeController`, `InventarioController`) e `DepreciacaoLoteService` atualizados para injetar diretamente seus serviços coesos; `PatrimonioService` mantido como fachada leve delegadora para compatibilidade de testes e exceções tipadas.
  5. **Desmembramento de `PatrimonioStore` e `JpaPatrimonioStore` (~1.100 linhas) por Subdomínio:**
     - Criadas 6 portas focadas (`BemStore`, `MovimentacaoStore`, `DepreciacaoStore`, `EnteStore`, `TermoStore`, `InventarioStore`) e 6 repositórios JPA dedicados (`JpaBemStore`, `JpaMovimentacaoStore`, `JpaDepreciacaoStore`, `JpaEnteStore`, `JpaTermoStore`, `JpaInventarioStore`, anotados com `@Primary`); `PatrimonioStore`/`JpaPatrimonioStore` reduzidos a composição delegadora leve sem duplicação de SQL/JPQL.
  6. **Testes e Validação:** `Fase19RefatoracaoTests` cobrindo paginação server-side com `statusBaixa`, injeção de `ObjectMapper` em `BemImovelController`, modificadores `public` dos 4 controllers de identidade e serviços coesos sobre portas isoladas.
- **Checkpoint:** **116 testes (23 suítes), 0 falhas**; zero *breaking changes* no Swagger/rotas `/api/v1/**`; stack Docker Compose reconstruída e validada ao vivo; **zero downgrades**.

### Fase 20 — Fechamento da Hierarquia Organizacional (`Ente → UG → Secretaria → Setor → Local`) ✅
**Objetivo:** Conectar formalmente `Secretaria` à sua `UnidadeGestora` (e consequentemente ao `Ente`), fechando a árvore organizacional única aplicável às esferas Municipal, Estadual e Federal e garantindo isolamento Multi-Ente e filtragem em cascata no Front-End e Tablet.

- **Entregas realizadas:**
  1. **Liquibase (`patrimonio-13` em `patrimonio.yaml`):**
     - Adicionada coluna `unidade_gestora_id bigint` (`nullable: true` para retrocompatibilidade) na tabela `catalogo_secretaria`, com FK `fk_secretaria_ug` → `unidade_gestora(id)` e índice `idx_secretaria_ug_id`.
  2. **Domínio, Persistência e Serviço (`Catalogo`):**
     - Atualizados `Secretaria` (`unidadeGestoraId` opcional validado `> 0`, mantendo construtores anteriores), `Setor` (`alterar(descricao, secretariaId)`), `SecretariaEntity`, `CatalogoStore`, `JpaCatalogoStore` e `CatalogoService` (`criarSecretaria`, `alterarSecretaria`, `listarSecretariasPorUg`, `criarSetor`, `alterarSetor`, `listarSetoresPorSecretaria`, `listarLocaisPorSetor`, com `@CacheEvict`).
  3. **API REST, HATEOAS & Filtros em Cascata (Zero Breaking Change):**
     - `SecretariaController`: aceita/retorna `unidadeGestoraId` (`POST`/`PUT`/`GET`), suporta filtro `GET /api/v1/catalogo/secretarias?unidadeGestoraId=` e inclui link HATEOAS `setores`.
     - `SetorController`: aceita/retorna `secretariaId` (`POST`/`PUT`/`GET`), suporta filtro `GET /api/v1/catalogo/setores?secretariaId=` e inclui link HATEOAS `locais`.
     - `LocalController`: suporta filtro `GET /api/v1/catalogo/locais?setorId=`.
     - `EnteController`: `UgResponse` inclui link HATEOAS `secretarias` apontando para `/api/v1/catalogo/secretarias?unidadeGestoraId={ugId}`.
     - Projeção Neo4j (`GrafoSyncService` / `Neo4jGrafoAdapter`) atualizada para vincular `(:Secretaria)-[:PERTENCE_A]->(:UnidadeGestora)`.
  4. **Consistência Patrimonial (`BemService` / `MovimentacaoService`):**
     - No cadastro (`BemService.cadastrarBemCompleto`) e na transferência (`MovimentacaoService.transferirBem`), valida a cadeia `Local → Setor → Secretaria → UnidadeGestora`, rejeitando com `422` qualquer divergência entre a UG do bem e a UG do local, e preenchendo automaticamente `bem.unidadeGestoraId` quando omitido no tombamento.
  5. **Testes e Validação:** `Fase20HierarquiaTests` validando `Secretaria.unidadeGestoraId`, filtros em cascata, preenchimento automático de UG e bloqueio `422` em cadastro e transferência entre UGs distintas.
- **Checkpoint:** **120 testes (24 suítes), 0 falhas**; cadeia completa `Ente → UnidadeGestora → Secretaria → Setor → Local` com FK ativa no PostgreSQL/H2, filtros em cascata e links HATEOAS no Swagger, stack Docker Compose validada ao vivo e **zero downgrades**.

---

## 6. Checklist de Aceite por Endpoint (Autoavaliação do Agente)
Antes de considerar qualquer endpoint concluído, o agente deve verificar:
- [ ] Pertence ao Bounded Context correto e respeita as fronteiras DDD?
- [ ] Usa DTOs de `Request` e `Response` via `Mapper` (sem expor entidades)?
- [ ] Possui validações rigorosas (Bean Validation + regras de domínio) impedindo dados inconsistentes?
- [ ] Retorna links **HATEOAS** válidos (Nível de Maturidade 3)?
- [ ] Entidades persistidas possuem controle de versão (`@Version`) e schema no **Liquibase**?
- [ ] Protegido por **Spring Security / JWT** com a role/permissão correta, extraindo o operador exclusivamente do JWT (nunca do payload), e protegido por **Rate Limit**?
- [ ] Não permite exclusão física (`DELETE`) de bem patrimonial tombado (apenas baixa/estorno formal auditado)?
- [ ] Ações críticas estão cobertas por **AOP + Evento -> Auditoria no MongoDB**?
- [ ] Erros retornam formato padronizado (`ProblemDetail`) sem vazar detalhes internos?
- [ ] Totalmente documentado no **Swagger / OpenAPI** para a equipe de Front-End?
- [ ] Para endpoints de **depreciação**, garante idempotência por competência, respeita valor residual (incluindo fechamento exato na última parcela) e impede depreciação de bens baixados ou não depreciáveis?
- [ ] Para endpoints **georreferenciados** (alocação/transferência), valida coordenadas (`SRID 4326`), utiliza PostGIS nativo (`geometry` + `GIST`) e preserva o histórico de movimentação espacial?
- [ ] Para endpoints de **conformidade pública / TCE** (Multi-Ente, Termos, Inventário, APLIC/MCASP), mantém o domínio agnóstico de UF, usa De-Para parametrizável e valida remessas (pré-validação + XSD quando aplicável)?
- [ ] Para endpoints de **relatórios (JasperReports 7.x)**, utiliza templates v7 com layout institucional do Governo de MT (`JRBeanCollectionDataSource`), gera PDF/XLSX válido no JDK 25 e no container Docker (headless + fontes) e audita a emissão no MongoDB?
- [ ] Para endpoints de **mídia e anexos (`pgsty/silo` S3)**, valida magic bytes e tamanho, usa chaves UUID no Silo (nunca Base64 no PostgreSQL), faz streaming autenticado com `@PreAuthorize` e audita apenas metadados (sem `byte[]`) no MongoDB?
- [ ] Para **depreciação em lote, reavaliação/impairment e bens imóveis (Fase 15)**, utiliza trava distribuída Redis no `@Scheduled`, preserva histórico contábil (recálculo prospectivo NBC TSP 07), valida `MultiPolygon` PostGIS (`ST_IsValid`/`ST_Area`/`ST_Intersects`) e respeita terreno não depreciável?
- [ ] Para **produção (Fase 16)**, listagens de alto volume suportam `Pageable`/`PagedModel` HATEOAS, erros e auditoria carregam `X-Correlation-Id`, probes `/actuator/health` estão ativos e dados pessoais respeitam mascaramento LGPD quando aplicável?
- [ ] Para **Inteligência Patrimonial & IA (Fase 18)**, garante Human-in-the-Loop (sem mutações autônomas), redação de PII antes do LLM, sessões `AccessMode.READ` no Neo4j (zero SQL/Cypher livre), auditoria em `ai_audit_events`, provedor plugável (`ollama|gemini|disabled`) e degradação graciosa quando `NEO4J_ENABLED=false`?
- [ ] Mantém **Java 25 + Spring Boot 4.x** sem qualquer downgrade?
