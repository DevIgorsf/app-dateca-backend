package com.dat.dateca.infra.security;

public record DadosTokenJWT(String token, String refreshToken) {
    @Override public String toString() { return "DadosTokenJWT[redigido]"; }
}
