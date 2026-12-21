package com.dat.dateca.identidade.infrastructure;

import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/** Converte o principal autenticado em {@link ContaAutenticada} para os parâmetros de controller. */
@Configuration
class ContaAutenticadaResolver implements HandlerMethodArgumentResolver, WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(this);
    }

    @Override
    public boolean supportsParameter(MethodParameter parametro) {
        return parametro.getParameterType() == ContaAutenticada.class;
    }

    @Override
    public ContaAutenticada resolveArgument(MethodParameter parametro, ModelAndViewContainer mav,
                                            NativeWebRequest requisicao, WebDataBinderFactory binder) {
        return atual();
    }

    static ContaAutenticada atual() {
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao == null || !(autenticacao.getPrincipal() instanceof User conta)) return null;
        return new ContaAutenticada(conta.getId(), Papel.valueOf(conta.getRoles().name()));
    }
}
