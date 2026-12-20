package com.dat.dateca.operacao;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@Component
public class LimiteTelemetria extends OncePerRequestFilter {
    private final Map<String,Integer> contadores=new HashMap<>();
    private long minuto;

    private synchronized boolean permitido(String ip) {
        long agora=System.currentTimeMillis()/60000;
        if (agora!=minuto) {
            contadores.clear();
            minuto=agora;
        }
        if (contadores.size()>=4096 && !contadores.containsKey(ip)) return false;
        return contadores.merge(ip,1,Integer::sum)<=600;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(req.getMethod()) && "/operacao/eventos".equals(req.getServletPath())) {
            if (req.getContentLengthLong()<0 || req.getContentLengthLong()>1024) {
                res.setStatus(413);
                return;
            }
            if (!permitido(req.getRemoteAddr())) {
                res.setStatus(429);
                return;
            }
        }
        chain.doFilter(req,res);
    }
}
