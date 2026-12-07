package com.codeaegis.backend.config;

import com.codeaegis.backend.security.GitHubOAuth2UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final GitHubOAuth2UserService gitHubOAuth2UserService;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity,
                                                   AuthenticationSuccessHandler oauth2SuccessHandler,
                                                   AuthenticationFailureHandler oauth2FailureHandler,
                                                   OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> oAuth2AccessTokenResponseClient) throws Exception {

        httpSecurity.cors(Customizer.withDefaults())
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(
                            SessionCreationPolicy.IF_REQUIRED))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/", "/error", "/api/auth/login", "/oauth2/**", "/login/oauth2/**")
                            .permitAll().anyRequest().authenticated())
                    .exceptionHandling(
                            ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .oauth2Login(oauth2 -> oauth2.tokenEndpoint(
                                                         token -> token.accessTokenResponseClient(oAuth2AccessTokenResponseClient)).userInfoEndpoint(
                                                         userInfo -> userInfo.userService(gitHubOAuth2UserService))
                                                 .successHandler(oauth2SuccessHandler)
                                                 .failureHandler(oauth2FailureHandler))
                    .logout(logout -> logout.logoutUrl("/api/auth/logout")
                                            .logoutSuccessHandler((request, response, authentication) ->
                                                                          response.setStatus(
                                                                                  HttpStatus.NO_CONTENT.value()))
                                            .invalidateHttpSession(true)
                                            .clearAuthentication(true)
                                            .deleteCookies("CODEAEGIS_SESSION"));
        return httpSecurity.build();
    }

    @Bean
    public AuthenticationSuccessHandler oauth2SuccessHandler(@Value("${codeaegis.ui-endpoint}") String uiUrl) {
        SimpleUrlAuthenticationSuccessHandler successHandler = new SimpleUrlAuthenticationSuccessHandler();
        successHandler.setDefaultTargetUrl(uiUrl + "/auth/callback");
        return successHandler;
    }

    @Bean
    public AuthenticationFailureHandler oauth2FailureHandler(@Value("${codeaegis.ui-endpoint}") String uiUrl) {
        SimpleUrlAuthenticationFailureHandler failureHandler = new SimpleUrlAuthenticationFailureHandler();
        failureHandler.setDefaultFailureUrl(uiUrl + "/login?error=auth_failed");
        return failureHandler;
    }

}