package me.dgst.qrreport.config;

import me.dgst.qrreport.auth.AppUserDetailsService;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.ClientOrganizationActiveFilter;
import me.dgst.qrreport.auth.UserRole;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.web.filter.ForwardedHeaderFilter;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    DaoAuthenticationProvider appUserAuthenticationProvider(
            AppUserDetailsService appUserDetailsService,
            PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(appUserDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    org.springframework.security.web.savedrequest.RequestCache requestCache() {
        var requestCache = new HttpSessionRequestCache();
        requestCache.setMatchingRequestParameterName(null);
        return requestCache;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider appUserAuthenticationProvider,
            ClientOrganizationActiveFilter clientOrganizationActiveFilter,
            org.springframework.security.web.savedrequest.RequestCache requestCache)
            throws Exception {
        http
                .authenticationProvider(appUserAuthenticationProvider)
                .addFilterAfter(clientOrganizationActiveFilter, SecurityContextHolderFilter.class)
                .requestCache(cache -> cache.requestCache(requestCache))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/", "/login", "/logout", "/q/**", "/organization-logos/**", "/css/**", "/js/**", "/favicon.svg", "/favicon.ico", "/actuator/health").permitAll()
                        .requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
                        .requestMatchers("/client", "/client/**").hasRole("CLIENT")
                        .anyRequest().authenticated())
                .formLogin(formLogin -> formLogin
                        .loginPage("/login")
                        .usernameParameter("email")
                        .successHandler((request, response, authentication) -> {
                            var principal = (AppUserPrincipal) authentication.getPrincipal();
                            var destination = principal.role() == UserRole.ADMIN ? "/admin" : "/client";
                            var successHandler = new SavedRequestAwareAuthenticationSuccessHandler();
                            successHandler.setRequestCache(requestCache);
                            successHandler.setDefaultTargetUrl(request.getContextPath() + destination);
                            successHandler.onAuthenticationSuccess(request, response, authentication);
                        })
                        .failureUrl("/login?error")
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .permitAll())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(sessionFixation -> sessionFixation.changeSessionId()))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)
                                .requestMatcher(AnyRequestMatcher.INSTANCE)))
                .httpBasic(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    FilterRegistrationBean<ForwardedHeaderFilter> forwardedHeaderFilter() {
        FilterRegistrationBean<ForwardedHeaderFilter> registration = new FilterRegistrationBean<>(new ForwardedHeaderFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    @Profile("prod")
    ServletContextInitializer secureProductionSessionCookie() {
        return servletContext -> servletContext.getSessionCookieConfig().setSecure(true);
    }
}
