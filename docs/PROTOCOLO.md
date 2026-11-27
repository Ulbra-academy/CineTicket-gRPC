# Contratos gRPC (rascunho)

## `nameservice.proto`
```proto
syntax = "proto3";
package cineticket;

service NameService {
  rpc RegisterServer (RegisterRequest) returns (RegisterReply);
  rpc GetServers (Empty) returns (ServerList);
}

message Empty {}
message RegisterRequest { string host = 1; int32 port = 2; }
message RegisterReply   { bool ok = 1; }
message ServerList      { repeated ServerInfo servers = 1; }
message ServerInfo      { string host = 1; int32 port = 2; }
```

## `cinema.proto`
```proto
service CinemaService {
  rpc ReservarAssento (ReservaRequest) returns (ReservaReply);
  rpc ListarAssentos  (SessaoRequest)  returns (AssentosReply);
}

message ReservaRequest { string sessao = 1; string assento = 2; string cliente = 3; }
message ReservaReply   { bool sucesso = 1; string mensagem = 2; string servidor = 3; }
message SessaoRequest  { string sessao = 1; }
message AssentosReply  { map<string, string> assentos = 1; } // id -> LIVRE | RESERVADO
```

## Health
Usa o serviço padrão `grpc.health.v1.Health` (`Check`), com `SERVING` e `NOT_SERVING`.
