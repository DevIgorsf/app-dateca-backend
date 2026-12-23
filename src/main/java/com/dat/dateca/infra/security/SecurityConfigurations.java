package com.dat.dateca.infra.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;


import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableWebSecurity
public class SecurityConfigurations implements WebMvcConfigurer {

    @Autowired
    private SecurityFilter securityFilter;

    @Autowired
    private AttemptLimiter limiter;

    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        registry.addInterceptor(limiter);
    }

    @org.springframework.beans.factory.annotation.Value("${DATECA_METRICS_TOKEN:}")
    private String metricsToken;

    private boolean coletaAutorizada(String token) {
        return !metricsToken.isBlank() && token != null && java.security.MessageDigest.isEqual(
                metricsToken.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        // Evita o redespacho para /error, que transformaria a negativa em sessão expirada.
                        .accessDeniedHandler((request, response, cause) -> response.setStatus(403))
                        .authenticationEntryPoint((request, response, cause) ->
                                response.setStatus(request.getHeader("Authorization") == null ? 403 : 401)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, "/operacao/eventos").permitAll()
                        .requestMatchers("/contas", "/contas/**").hasAuthority("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/acessos/me").hasAnyAuthority("STUDENT", "PROFESSOR")
                        .requestMatchers("/acessos/me/grupo", "/acessos/me/grupo/**").hasAuthority("STUDENT")
                        .requestMatchers("/acessos", "/acessos/**").hasAuthority("ADMIN")
                        .requestMatchers("/piloto/pesquisa").hasAuthority("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/convites/abrir", "/convites/cadastro").permitAll()
                        .requestMatchers("/convites", "/convites/**").hasAnyAuthority("STUDENT", "PROFESSOR", "GESTOR")
                        .requestMatchers("/gestao", "/gestao/**").hasAuthority("GESTOR")
                        .requestMatchers("/piloto", "/piloto/**", "/cobertura", "/cobertura/**", "/instituicoes", "/instituicoes/**").hasAuthority("ADMIN")
                        .requestMatchers("/operacao", "/operacao/**").hasAuthority("ADMIN")
                        .requestMatchers("/actuator/prometheus").access((authentication, context) ->
                                new org.springframework.security.authorization.AuthorizationDecision(
                                        coletaAutorizada(context.getRequest().getHeader("X-Dateca-Metrics"))))
                        .requestMatchers(HttpMethod.POST, "/login", "/login/refresh", "/login/logout", "/login/recuperar", "/login/redefinir").permitAll()
                        .requestMatchers(HttpMethod.POST, "/aluno/cadastrar").permitAll()
                        .requestMatchers(HttpMethod.GET, "/prova/admin/{id}/relatorio", "/prova/admin/{id}/impressao").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers("/prova/professor", "/prova/professor/**").hasAuthority("PROFESSOR")
                        .requestMatchers("/prova/admin/{id}/edicao", "/prova/admin/{id}/edicao/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.POST, "/prova/montar").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.POST, "/prova/desafio-rapido").hasAuthority("STUDENT")
                        .requestMatchers("/prova/admin", "/prova/admin/**").hasAuthority("ADMIN")
                        .requestMatchers("/taxonomia","/taxonomia/**").hasAuthority("ADMIN")
                        .requestMatchers("/segmentos", "/segmentos/**").hasAuthority("ADMIN")
                        .requestMatchers("/desempenho/turma/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.POST, "/questao/editorial/{id}/relatar").hasAuthority("STUDENT")
                        .requestMatchers("/questao/editorial/{id}/reutilizar/{job}").hasAuthority("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/questao/editorial/minhas-revisoes").hasAuthority("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/questao/resultados").hasAuthority("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/questao/banco").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.DELETE, "/questao/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        // Rotas que o app do aluno usa dentro de prefixos da gestão.
                        .requestMatchers(HttpMethod.POST, "/professor/updatePassword").authenticated()
                        .requestMatchers(HttpMethod.GET, "/questao/aluno").authenticated()
                        .requestMatchers("/questao/do-dia", "/questao/do-dia/**").hasAuthority("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/questao/answerQuestion/**").authenticated()
                        // Gestão (painel admin): cadastro de professores, matérias, questões e lista de alunos.
                        .requestMatchers(HttpMethod.PUT, "/professor/perfil").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.GET, "/professor/perfil", "/professor/ranking").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers("/professor", "/professor/**").hasAuthority("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/materia", "/materia/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers("/materia", "/materia/**").hasAuthority("ADMIN")
                        .requestMatchers("/questao", "/questao/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.GET, "/aluno", "/aluno/dados").hasAuthority("ADMIN")
                        .requestMatchers("/aluno/perfil", "/aluno/ranking", "/aluno/ranking-geral").hasAuthority("STUDENT")
                        .requestMatchers("/faculdades/catalogo", "/faculdades/catalogo/**").hasAuthority("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/faculdades").hasAuthority("STUDENT")
                        .requestMatchers("/aluno/faculdade", "/progresso/faculdades").hasAuthority("STUDENT")
                        .requestMatchers("/duelos", "/duelos/**").hasAuthority("STUDENT")
                        .requestMatchers("/notificacoes/push", "/notificacoes/push/**").hasAuthority("STUDENT")
                        .requestMatchers("/turmas/minhas", "/turmas/entrar", "/turmas/{id}/matricula").hasAuthority("STUDENT")
                        .requestMatchers("/ao-vivo", "/ao-vivo/**").hasAuthority("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/progresso/liga/meta").hasAuthority("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/turmas/instituicao", "/turmas/instituicao/placar").hasAuthority("GESTOR")
                        .requestMatchers(HttpMethod.GET, "/turmas/{id}").hasAnyAuthority("ADMIN", "PROFESSOR", "GESTOR")
                        .requestMatchers("/turmas", "/turmas/**").hasAnyAuthority("ADMIN", "PROFESSOR")
                        .requestMatchers(HttpMethod.GET, "/importacao/meus-rascunhos").hasAuthority("PROFESSOR")
                        .requestMatchers("/importacao/**").hasAuthority("ADMIN")
                        .requestMatchers("/exames", "/exames/**").hasAuthority("ADMIN")
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/", "/actuator/health").permitAll()
                        .requestMatchers("/v3/api-docs.yaml").permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(securityFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

//    @Bean
//    public CorsConfigurationSource corsConfigurationSource() {
//        CorsConfiguration corsConfiguration = new CorsConfiguration();
//        corsConfiguration.applyPermitDefaultValues();
//        corsConfiguration.addAllowedMethod(HttpMethod.PUT);
//        corsConfiguration.addAllowedMethod(HttpMethod.DELETE);
//
//        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
//        source.registerCorsConfiguration("/**", corsConfiguration);
//
//        return source;
//    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("*")
                .exposedHeaders("X-Request-Id", "Content-Disposition")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD", "TRACE", "CONNECT");
    }

    //Configuracoes de recursos estaticos(js, css, imagens, etc.)
    @Bean
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring().requestMatchers("/**.html", "/v2/api-docs", "/webjars/**", "/configuration/**", "/swagger-resources/**");
    }

}
