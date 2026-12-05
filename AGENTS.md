# CineTicket gRPC

Sistema distribuído de reserva de assentos de cinema em Java + gRPC (Serviço de Nomes, cluster de servidores com health check e cliente com load balancer round-robin manual), trabalho da disciplina de Sistemas Paralelos e Distribuídos (Aula 13: gRPC client-side load balancing).

Responda em português do Brasil, de forma direta, com nomes de classes, portas e comandos concretos.

Este é o arquivo central de instruções, válido para qualquer modelo de IA. Arquivos com o nome que cada ferramenta procura (`CLAUDE.md`, `GEMINI.md`...) só apontam para cá.

## Onde está cada coisa

| Caminho | Conteúdo |
|---|---|
| `docs/status.md` | **Onde estamos**: situação, pendências, próximo passo. Ler no início do trabalho |
| `docs/decisoes.md` | Decisões vigentes |
| `docs/requisitos.md` · `docs/modulos.md` | Requisitos (RF/EX/P, demonstrações D1–D11) · classes por módulo |
| `docs/diagramas-explicados.md` (+ `.html`) · `docs/diagramas.md` · `docs/apresentacao.md` | Diagramas com explicações · só os diagramas · roteiro da apresentação |
| `docs/` | Documentação por assunto: consultar com `ctx procurar`, sem abrir inteiro |
| `CineTicket-gRPC-documentacao.md` · `arquitetura.jpg` | Arquitetura detalhada e plano com checklist · diagrama de arquitetura |
| `Aula13_Trabalho gRPC client-side load balancing.docx` | Enunciado do trabalho |
| `legado/` | Histórico: só com aprovação do usuário |
| `repos/` | Clones de repositórios externos, fora do Git deste projeto. Nenhum ainda |
| `pom.xml`, `src/main/proto/`, `src/main/java/cineticket/` | Código: `nameservice/`, `server/`, `client/`; testes em `src/test/java/` |
| `scripts/` | `.bat` da demonstração (`compilar`, `1-servico-de-nomes`, `2-servidor <porta>`, `3-cliente`, `4-cliente-automatico`) |

## Regras do projeto

- Trabalho acadêmico, fora dos sistemas da ALZ. Padrão de documentação do time no DOC_ALZ (`Documents\Documentações\DOC_ALZ`, `documentacoes/PADRAO_DOCUMENTACAO_PROJETO.md`).
- Nunca escrever senhas, tokens ou chaves em arquivos ou mensagens.
- Ao terminar algo que muda o status ou uma decisão, atualize `docs/status.md` ou `docs/decisoes.md`. Este arquivo não guarda status nem histórico.
- **Contexto da sessão (pessoal):** se existir `CONTEXTO.md` nesta pasta, leia-o no início da sessão e siga as instruções dele (gerenciador `ctx`). Ele fica fora do Git.

## Comandos

- Java não está no PATH: `$env:JAVA_HOME = "$env:USERPROFILE\tools\jdk-21.0.12.1+1"` e usar `.\mvnw.cmd` no **PowerShell** (no bash, o `mvnw` falha por permissão).
- WSL2 (Ubuntu-22.04, sem sudo para o JDK): `export JAVA_HOME=~/tools/jdk-21.0.13.1+2 PATH=~/tools/jdk-21.0.13.1+2/bin:$PATH` e `./mvnw` dentro de `~/CineTicket-gRPC` (clone no filesystem do WSL, não em `/mnt/c`). Redis: `sudo service redis-server start`. Cuidado ao chamar `wsl -- bash -c "..."` do Git Bash/PowerShell: `$VAR`, `(` e `/tmp` são expandidos ou convertidos antes de chegar ao WSL; prefira um script `.sh` e rode `wsl -d Ubuntu-22.04 -- bash /mnt/c/.../script.sh` pelo PowerShell.
- Testes: `.\mvnw.cmd -q -B test`. Executar: `scripts\compilar.bat` e depois os demais `.bat` (ver `README.md`).
- Diagramas: editar `docs/diagramas.md` (e o mesmo bloco em `docs/diagramas-explicados.md`) e rodar `python scripts/gerar_diagramas_html.py`.
