# Rodar no Windows via WSL2: CineTicket gRPC

Situação em 04/12/2026.

Guia para rodar testes, demonstração e interface Swing num PC Windows usando o WSL2 (Ubuntu). Os comandos Linux deste guia foram executados em Linux nativo (Fedora, JDK 21, Redis em Docker) em 04/12/2026. **Os passos próprios do Windows (instalar o WSL, WSLg, VcXsrv, Docker Desktop) não foram validados em Windows real**: estão marcados com *(não validado em Windows real)*.

Por que WSL: os scripts `.sh` (`demo-linux.sh`, `interface-linux.sh`) e o `./mvnw` rodam igual ao Linux, e o Redis fica fácil de subir. O caminho nativo com os `.bat` continua valendo (seção 8).

## 1. Instalar o WSL2 com Ubuntu *(não validado em Windows real)*

No **PowerShell como administrador**:

```powershell
wsl --install -d Ubuntu-24.04
```

Reinicie o PC quando pedir. Na primeira abertura do Ubuntu, crie usuário e senha do Linux. Depois, ainda no PowerShell:

```powershell
wsl --update
wsl -l -v          # a coluna VERSION do Ubuntu deve ser 2
wsl --set-default-version 2
```

Se aparecer `VERSION 1`: `wsl --set-version Ubuntu-24.04 2`.

## 2. JDK 21 e Git (dentro do Ubuntu)

Opção A, apt (mais simples):

```bash
sudo apt update
sudo apt install -y openjdk-21-jdk git
java -version      # deve mostrar 21
echo 'export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64' >> ~/.bashrc
source ~/.bashrc
```

Use `openjdk-21-jdk`, **não** `openjdk-21-jdk-headless`: a versão headless não tem a parte gráfica e a interface Swing falha com `HeadlessException`.

Opção B, SDKMAN:

```bash
sudo apt install -y curl zip unzip git
curl -s "https://get.sdkman.io" | bash
source ~/.sdkman/bin/sdkman-init.sh
sdk list java | grep 21     # escolha uma versão 21 (ex.: Temurin, sufixo -tem)
sdk install java 21.0.5-tem # troque pela versão listada
```

O SDKMAN já define `JAVA_HOME`. Os scripts `.sh` usam o `java` do PATH quando não acham `~/tools/jdk-21.0.13.1+2` (o caminho da máquina do autor).

## 3. Redis (bônus, modo `--redis`)

Opção A, Docker Desktop *(não validado em Windows real)*: instale o Docker Desktop no Windows, marque "Use the WSL 2 based engine" e, em *Settings > Resources > WSL Integration*, ligue a integração com o Ubuntu. No Ubuntu:

```bash
docker run -d --name cineticket-redis -p 6379:6379 redis:7   # só na primeira vez
docker start cineticket-redis                                # nas próximas
docker exec cineticket-redis redis-cli ping                  # PONG
```

Opção B, sem Docker (Redis do apt, dentro do WSL):

```bash
sudo apt install -y redis-server
sudo service redis-server start
redis-cli ping     # PONG
```

O WSL não sobe serviços sozinho: depois de reiniciar o PC, rode `sudo service redis-server start` de novo. Use só uma das opções; as duas ao mesmo tempo disputam a porta 6379.

## 4. Clonar o projeto no filesystem do WSL

Clone **dentro do Linux** (`~`), não em `/mnt/c/...`:

```bash
cd ~
git clone https://github.com/Ulbra-academy/CineTicket-gRPC.git
cd CineTicket-gRPC
chmod +x mvnw scripts/*.sh
```

Motivos: em `/mnt/c` o build fica bem mais lento (o disco do Windows passa por uma ponte de rede), o `chmod +x` não vale (o `./mvnw` falha com `Permission denied`) e um clone feito pelo Git do Windows pode trazer finais de linha CRLF (`/bin/bash^M: bad interpreter`). Para abrir os arquivos no Windows: `explorer.exe .` (ou `\\wsl$\Ubuntu-24.04\home\<usuario>\CineTicket-gRPC`); no VS Code, `code .` com a extensão WSL.

## 5. Testes

```bash
./mvnw -B test
```

Esperado (Linux, 04/12/2026, Redis no ar): `Tests run: 75, Failures: 0, Errors: 0, Skipped: 1`. O pulado é o `InterfaceIntegracaoTest`, que só roda quando pedido (seção 7). Sem Redis, os testes de Redis também são pulados (não falham). A primeira execução baixa o Maven e as dependências (precisa de internet).

## 6. Demonstração D1–D11 com processos reais

```bash
./mvnw -q -B compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
scripts/demo-linux.sh "$PWD"
```

Sobe Serviço de Nomes, servidores e cliente, executa as demonstrações e encerra tudo. A D10 precisa do Redis em `localhost:6379` (container `cineticket-redis` ou `redis-server` do apt; o script limpa o Redis antes da D10 com um ou outro).

## 7. Interface Swing

Depois de compilar (comando da seção 6):

```bash
scripts/interface-linux.sh --redis    # modo Redis (Redis no ar)
scripts/interface-linux.sh            # modo Local
```

**Windows 11 (WSLg)** *(não validado em Windows real)*: a janela abre direto no Windows, sem configurar nada. Confira com `echo $DISPLAY` (deve mostrar `:0`). Se não abrir: `wsl --update` e `wsl --shutdown` no PowerShell, e abra o Ubuntu de novo.

**Windows 10 (sem WSLg)** *(não validado em Windows real)*: instale um X server no Windows, por exemplo o VcXsrv. Abra o *XLaunch* com "Multiple windows", display 0, "Start no client" e marque **"Disable access control"**; libere o VcXsrv no Firewall do Windows (redes privadas). No Ubuntu:

```bash
export DISPLAY=$(ip route show default | awk '{print $3}'):0.0
export LIBGL_ALWAYS_INDIRECT=1
scripts/interface-linux.sh --redis
```

(Para não repetir, coloque os dois `export` no `~/.bashrc`.) Teste rápido do X: `sudo apt install -y x11-apps && xeyes`.

Fechar a janela encerra todos os processos filhos. Para conferir:

```bash
pgrep -fa "cineticket\.(server|nameservice|ui)"   # nada
ss -ltn | grep -E ":5005[0-2]"                     # nada
```

Roteiro automático da interface (abre a janela, clica os botões e salva PNGs; precisa de tela e Redis):

```bash
./mvnw -B test -Dtest=InterfaceIntegracaoTest -Dinterface.integracao=true
ls target/capturas-interface/
```

## 8. Alternativa nativa no Windows (sem WSL)

Os `.bat` de `scripts/` continuam valendo (ver `README.md`): JDK 21 instalado no Windows (por exemplo Temurin), `set JAVA_HOME=C:\caminho\do\jdk-21` no terminal (o `scripts\ambiente.bat` usa `%USERPROFILE%\tools\jdk-21.0.12.1+1` se `JAVA_HOME` estiver vazio), depois `scripts\compilar.bat`, `scripts\1-servico-de-nomes.bat`, `scripts\2-servidor.bat 50051`, `scripts\3-cliente.bat` ou `scripts\5-interface.bat [--redis localhost:6379]`. Testes: `.\mvnw.cmd -B test` no PowerShell. Redis: Docker Desktop (`docker start cineticket-redis`). A interface pelo `.bat` com o tema escuro e o filtro de log de 04/12 **não foi executada em Windows**.

## 9. Problemas comuns

| Sintoma | Causa e solução |
|---|---|
| `JAVA_HOME is not defined correctly` ou `java: command not found` | JDK não instalado ou `JAVA_HOME` errado. `readlink -f $(which java)` mostra o caminho; `JAVA_HOME` é a pasta acima de `bin/` (apt: `/usr/lib/jvm/java-21-openjdk-amd64`) |
| `./mvnw: Permission denied` | `chmod +x mvnw scripts/*.sh`. Se o projeto está em `/mnt/c`, o chmod não vale: clone em `~` |
| `/bin/bash^M: bad interpreter` | Finais de linha CRLF (clone pelo Git do Windows). Clone dentro do WSL, ou `sed -i 's/\r$//' mvnw scripts/*.sh` |
| `docker: command not found` no Ubuntu | Integração WSL do Docker Desktop desligada (seção 3) ou use o Redis do apt |
| Porta 6379 ocupada (`address already in use`, container não sobe) | `ss -ltnp \| grep 6379`. Em geral é o `redis-server` do apt e o container ao mesmo tempo: `sudo service redis-server stop` ou `docker stop cineticket-redis`. No Windows, confira se há outro Redis/Memurai rodando |
| Interface: "Redis fora do ar" em vermelho | Redis não está rodando: `docker start cineticket-redis` ou `sudo service redis-server start` |
| Interface não abre janela / `HeadlessException` / `Can't connect to X11 window server` | JDK headless (instale `openjdk-21-jdk`), `DISPLAY` vazio ou X server fechado/bloqueado pelo firewall (Windows 10). Teste com `xeyes` |
| Porta 50050–50052 em uso ao abrir a interface | Sobrou processo de uma execução anterior: `pgrep -fa "cineticket\.(server|nameservice|ui)"` e `pkill -f cineticket.server; pkill -f cineticket.nameservice` |
| Build muito lento | Projeto em `/mnt/c`: mova para `~` |
