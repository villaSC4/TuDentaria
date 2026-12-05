package com.utp.tudentaria.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.utp.tudentaria.config.GoogleJwtConfig.GoogleIdTokenVerifier;
import com.utp.tudentaria.model.Rol;
import com.utp.tudentaria.model.Usuario;
import com.utp.tudentaria.repository.RolRepository;
import com.utp.tudentaria.repository.UsuarioRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {
    @Mock JwtDecoder jwtDecoder;
    @Mock UsuarioRepository usuarioRepository;
    @Mock RolRepository rolRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock TokenService tokenService;

    @Test
    void creaCuentaDeUsuarioConCorreoVerificadoDeGoogle() {
        Jwt identity = identityToken(true);
        when(jwtDecoder.decode("credential")).thenReturn(identity);
        when(usuarioRepository.findByEmailIgnoreCase("persona@gmail.com")).thenReturn(Optional.empty());
        Rol userRole = new Rol(UsuarioService.ROL_USER);
        userRole.setId(1);
        when(rolRepository.findByNombre(UsuarioService.ROL_USER)).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode(anyString())).thenReturn("password-hash");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tokenService.emitir(any())).thenReturn(new TokenService.AccessToken("jwt", "Bearer", 3600));

        GoogleAuthService.GoogleLoginResult result = googleAuthService().autenticar("credential");

        assertEquals("persona@gmail.com", result.usuario().email());
        assertEquals("Ana", result.usuario().nombre());
        assertEquals("López", result.usuario().apellido());
        assertEquals(List.of(UsuarioService.ROL_USER), result.usuario().roles());
        assertEquals("", result.usuario().dni());
        verify(passwordEncoder).encode(anyString());
    }

    @Test
    void rechazaCuentaGoogleSinCorreoVerificado() {
        when(jwtDecoder.decode("credential")).thenReturn(identityToken(false));

        assertThrows(ResponseStatusException.class, () -> googleAuthService().autenticar("credential"));
    }

    private GoogleAuthService googleAuthService() {
        return new GoogleAuthService(
                "web-client-id",
                new GoogleIdTokenVerifier(jwtDecoder),
                usuarioRepository,
                rolRepository,
                passwordEncoder,
                tokenService);
    }

    private Jwt identityToken(boolean emailVerified) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("google-id-token")
                .header("alg", "RS256")
                .issuer("https://accounts.google.com")
                .audience(List.of("web-client-id"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("email", "Persona@gmail.com")
                .claim("email_verified", emailVerified)
                .claim("given_name", "Ana")
                .claim("family_name", "López")
                .build();
    }
}
