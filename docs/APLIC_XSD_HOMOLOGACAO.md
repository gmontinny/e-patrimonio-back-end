# Homologação do XSD Oficial — APLIC TCE-MT

Este guia descreve o procedimento operacional obrigatório para substituir o schema placeholder de desenvolvimento pelo **XSD oficial vigente do TCE-MT** antes de habilitar o envio de remessas em produção.

---

## 1. Localização do XSD no Projeto

```
src/main/resources/xsd/aplic-mt-patrimonio-2025.xsd
```

O validador [`AplicMtXsdValidator.java`](../src/main/java/br/com/gmontinny/infrastructure/integracao/mt/AplicMtXsdValidator.java) opera em **modo estrito (sem fail-open)**: caso o arquivo XSD configurado esteja ausente ou o XML gerado não cumpra integralmente o schema, a geração da remessa é interrompida com `422 Unprocessable Entity` (`XsdValidationException`).

---

## 2. Procedimento de Substituição pelo XSD Oficial

1. **Baixe o pacote XSD vigente** diretamente do portal oficial do **TCE-MT (Sistema APLIC)** referente ao exercício/leiaute em vigor (ex.: `patrimonio-2025.xsd` ou `patrimonio-2026.xsd`).
2. **Valide o hash / integridade** do pacote baixado e arquive o protocolo/versão no processo administrativo de homologação.
3. **Substitua** o arquivo `src/main/resources/xsd/aplic-mt-patrimonio-2025.xsd` (ou crie um novo adaptador/versão `aplic-mt-patrimonio-<ano>.xsd` mantendo o anterior para retificadoras de exercícios passados).
4. **Atualize os códigos De-Para** via API REST sem redeploy:
   - `GET /api/v1/integracao/tce/mapeamentos?tceCodigo=MT_APLIC&layoutVersao=2025`
   - `POST /api/v1/integracao/tce/mapeamentos`
   - `PUT /api/v1/integracao/tce/mapeamentos/{id}`
5. **Execute a bateria de testes de integração** antes de promover a build:
   ```bash
   ./gradlew test --tests br.com.gmontinny.it.IntegracaoTceIT
   ```
6. **Valide em ambiente de homologação do TCE-MT** gerando uma carga via `POST /api/v1/integracao/tce/remessas`, baixando o `.zip` em `GET /api/v1/integracao/tce/remessas/{id}/arquivo`, submetendo no portal APLIC Homologação e registrando o protocolo em `PATCH /api/v1/integracao/tce/remessas/{id}/protocolo`.

---

## 3. Checklist Pré-Produção

- [ ] XSD oficial baixado do portal TCE-MT substituindo o placeholder.
- [ ] Todos os mapeamentos De-Para (`Baixa.Modalidade.*`, `TipoIncorporacao.*`, `EstadoConservacao.*`) cadastrados para o exercício vigente.
- [ ] Pré-validação (`POST /api/v1/integracao/tce/remessas/pre-validar`) retornando zero críticas `ERRO`.
- [ ] Remessa `.zip` aceita no validador oficial do APLIC TCE-MT.
