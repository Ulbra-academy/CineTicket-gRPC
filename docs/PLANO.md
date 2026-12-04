# Plano de desenvolvimento

Situação em 04/12/2026. Detalhes em `docs/status.md`.

- [x] 1. Projeto Maven com dependências gRPC e plugin protobuf
- [x] 2. Arquivos `.proto` (`nameservice`, `cinema`)
- [x] 3. `NameServiceServer` (porta 50050)
- [x] 4. `CinemaServer` com `CinemaService` e `synchronized`
- [x] 5. Health service em cada instância
- [x] 6. Registro automático no Serviço de Nomes
- [x] 7. `CinemaClient` com pool de `ManagedChannel`
- [x] 8. Load balancer round-robin + health check (deadline 2 s)
- [x] 9. Testes de concorrência e de falha de instância
- [x] 10. (Bônus) Integração com Redis (`SET NX`); executado em 27/11 (D10)
  - [ ] 10.1 (em andamento) `SET NX` + `INCR` num script Lua; Redis fora vira `UNAVAILABLE` (falhar fechado)
- [x] 11. README final com instruções de execução
- [ ] 12. (em andamento) Interface Swing `cineticket.ui` (EX3) e demonstração D12 (venda dupla detectada no modo local, ausente no `--redis`)
- [ ] 13. (em andamento) Reserva abandonada por deadline não é gravada; pendências 5 e 6
