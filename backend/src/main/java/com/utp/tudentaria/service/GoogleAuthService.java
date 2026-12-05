package com.utp.tudentaria.service;

import com.utp.tudentaria.dto.UsuarioRespuesta;
import com.utp.tudentaria.exception.NegocioException;
import com.utp.tudentaria.config.GoogleJwtConfig.GoogleIdTokenVerifier;
import com.utp.tudentaria.model.Rol;
import com.utp.tudentaria.model.Usuario;
import com.utp.tudentaria.repository.RolRepository;
import com.utp.tudentaria.repository.UsuarioRepository;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class GoogleAuthService {
    private final String clientId;
    private final GoogleIdTokenVerifier googleIdTokenVerifier;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final SecureRandom secureRandom = new SecureRandom();

    public GoogleAuthService(
            @Value("${app.google.client-id:}") String clientId,
            GoogleIdTokenVerifier googleIdTokenVerifier,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService) {
        this.clientId = clientId;
        this.googleIdTokenVerifier = googleIdTokenVerifier;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public String clientId() {
        return clientId;
    }

    public GoogleLoginResult autenticar(String credential) {
        if (clientId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "El inicio de sesión con Google aún no está configurado.");
        }

        Jwt identity;
        try {
            identity = googleIdTokenVerifier.decode(credential);
        } catch (JwtException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se pudo validar la cuenta de Google.");
        }

        String email = identity.getClaimAsString("email");
        if (!Boolean.TRUE.equals(identity.getClaimAsBoolean("email_verified"))
                || email == null || email.isBlank() || email.length() > 150) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google no confirmó un correo válido.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseGet(() -> crearUsuario(identity, normalizedEmail));

        var authorities = usuario.getRoles().stream()
                .map(Rol::getNombre)
                .map(SimpleGrantedAuthority::new)
                .toList();
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                usuario.getEmail(), null, authorities);
        TokenService.AccessToken token = tokenService.emitir(authentication);
        return new GoogleLoginResult(
                token.accessToken(), token.tokenType(), token.expiresIn(), UsuarioRespuesta.de(usuario));
    }

    private Usuario crearUsuario(Jwt identity, String email) {
        Usuario usuario = new Usuario();
        String fullName = identity.getClaimAsString("name");
        String firstName = firstNonBlank(
                identity.getClaimAsString("given_name"), firstNameFrom(fullName), email.substring(0, email.indexOf('@')));
        String lastName = firstNonBlank(
                identity.getClaimAsString("family_name"), lastNameFrom(fullName, firstName), "Pendiente");

        usuario.setNombre(firstName);
        usuario.setApellido(lastName);
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(randomPassword()));
        usuario.getRoles().add(rolRepository.findByNombre(UsuarioService.ROL_USER)
                .orElseThrow(() -> new IllegalStateException("Falta el rol " + UsuarioService.ROL_USER)));
        return usuarioRepository.save(usuario);
    }

    private String randomPassword() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String firstNameFrom(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return fullName.trim().split("\\s+", 2)[0];
    }

    private String lastNameFrom(String fullName, String firstName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String normalizedName = fullName.trim();
        if (normalizedName.equals(firstName) || !normalizedName.startsWith(firstName + " ")) {
            return null;
        }
        String remainder = normalizedName.substring(firstName.length()).trim();
        return remainder.isEmpty() ? null : remainder;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        throw new NegocioException("No se pudo obtener el nombre de la cuenta de Google.");
    }

    public record GoogleLoginResult(
            String accessToken, String tokenType, long expiresIn, UsuarioRespuesta usuario) {
    }
}
