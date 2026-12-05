package com.orangia.security;

import com.orangia.exception.AuthenticationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager.UserSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class SessionManagerTest {

    private static Utilisateur utilisateur() {
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(12L);
        u.setIdentifiant("resp.test");
        u.setRole(Role.RESPONSABLE);
        u.setIdFerme(4L);
        u.setStatut("ACTIF");
        u.setNom("Bennani");
        u.setPrenom("Omar");
        u.setMotDePasseHash("pbkdf2_sha256$v1$secret-hash");
        u.setCodeAccesHash("orangia_admin_code$v1$secret-code");
        return u;
    }

    @Test
    @DisplayName("Une session ouverte copie l'identité sans jamais exposer les secrets")
    void should_store_identity_without_secrets_when_opening_session() {
        SessionManager manager = new SessionManager();
        OffsetDateTime date = OffsetDateTime.of(2026, 12, 5, 9, 0, 0, 0, ZoneOffset.UTC);

        UserSession session = manager.openSession(utilisateur(), date);

        assertAll(
                () -> assertTrue(manager.isAuthenticated()),
                () -> assertEquals(12L, session.idUtilisateur()),
                () -> assertEquals("resp.test", session.identifiant()),
                () -> assertEquals(Role.RESPONSABLE, session.role()),
                () -> assertEquals(4L, session.idFerme()),
                () -> assertEquals("ACTIF", session.statut()),
                () -> assertEquals("Bennani", session.nom()),
                () -> assertEquals("Omar", session.prenom()),
                () -> assertEquals(date, session.dateConnexion()),
                () -> assertSame(session, manager.requireSession())
        );
        for (var component : UserSession.class.getRecordComponents()) {
            assertFalse(component.getName().toLowerCase().contains("hash"),
                    "La session ne doit pas contenir de hash : " + component.getName());
            assertFalse(component.getName().toLowerCase().contains("password"),
                    "La session ne doit pas contenir de mot de passe : " + component.getName());
        }
    }

    @Test
    @DisplayName("requireSession échoue sans session, puis réussit après ouverture")
    void should_throw_when_no_session_then_succeed_after_open() {
        SessionManager manager = new SessionManager();

        assertAll(
                () -> assertFalse(manager.isAuthenticated()),
                () -> assertTrue(manager.getCurrentSession().isEmpty()),
                () -> assertThrows(AuthenticationException.class, manager::requireSession)
        );

        manager.openSession(utilisateur(), OffsetDateTime.now(ZoneOffset.UTC));
        assertDoesNotThrow(manager::requireSession);
    }

    @Test
    @DisplayName("invalidate supprime la session et une nouvelle connexion la remplace")
    void should_invalidate_and_replace_session() {
        SessionManager manager = new SessionManager();
        manager.openSession(utilisateur(), OffsetDateTime.now(ZoneOffset.UTC));

        manager.invalidate();

        assertAll(
                () -> assertFalse(manager.isAuthenticated()),
                () -> assertTrue(manager.getCurrentSession().isEmpty()),
                () -> assertThrows(AuthenticationException.class, manager::requireSession)
        );

        Utilisateur autre = utilisateur();
        autre.setIdUtilisateur(13L);
        autre.setIdentifiant("rh.test");
        autre.setRole(Role.RH);
        autre.setIdFerme(null);
        UserSession remplacement = manager.openSession(autre, OffsetDateTime.now(ZoneOffset.UTC));

        assertEquals(13L, remplacement.idUtilisateur());
        assertEquals(Role.RH, manager.requireSession().role());
    }

    @Test
    @DisplayName("Un utilisateur ou des champs obligatoires nuls sont refusés")
    void should_throw_when_user_or_required_session_field_is_null() {
        SessionManager manager = new SessionManager();

        assertThrows(IllegalArgumentException.class, () -> manager.openSession(null, OffsetDateTime.now()));

        Utilisateur sansId = utilisateur();
        sansId.setIdUtilisateur(null);
        assertThrows(NullPointerException.class,
                () -> manager.openSession(sansId, OffsetDateTime.now()));

        Utilisateur sansRole = utilisateur();
        sansRole.setRole(null);
        assertThrows(NullPointerException.class,
                () -> manager.openSession(sansRole, OffsetDateTime.now()));
    }
}
