# Plano de desenvolvimento

- [ ] 1. Projeto Maven com dependências gRPC e plugin protobuf
- [ ] 2. Arquivos `.proto` (`nameservice`, `cinema`)
- [ ] 3. `NameServiceServer` (porta 50050)
- [ ] 4. `CinemaServer` com `CinemaService` e `synchronized`
- [ ] 5. Health service em cada instância
- [ ] 6. Registro automático no Serviço de Nomes
- [ ] 7. `CinemaClient` com pool de `ManagedChannel`
- [ ] 8. Load balancer round-robin + health check (deadline 2 s)
- [ ] 9. Testes de concorrência e de falha de instância
- [ ] 10. (Bônus) Integração com Redis (`SET NX` / lock distribuído)
- [ ] 11. README final com instruções de execução
