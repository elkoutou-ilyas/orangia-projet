package com.orangia.integration;

import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.impl.TentativeConnexionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.service.AuditService;
import com.orangia.service.AuthService;
import com.orangia.service.JournalActionService;
import com.orangia.service.UtilisateurService;

/** Fixture d'intégration pour les vrais services Sprint 4. */
class Sprint4Fixture {

    final UtilisateurDAO utilisateurDAO;
    final JournalActionDAO journalActionDAO;
    final SessionManager sessionManager;
    final AuthorizationService authorizationService;
    final JournalActionService journalActionService;
    final AuthService authService;
    final UtilisateurService utilisateurService;
    final AuditService auditService;

    Sprint4Fixture() {
        utilisateurDAO = new UtilisateurDAOImpl();
        journalActionDAO = new JournalActionDAOImpl();
        TentativeConnexionDAO tentativeConnexionDAO = new TentativeConnexionDAOImpl();

        sessionManager = new SessionManager();
        authorizationService = new AuthorizationService(sessionManager);
        journalActionService = new JournalActionService(journalActionDAO);
        TransactionManager transactionManager = new TransactionManager();

        authService = new AuthService(
                utilisateurDAO,
                tentativeConnexionDAO,
                new PasswordHasher(),
                new AdminCodeHasher(),
                sessionManager,
                authorizationService,
                journalActionService,
                transactionManager);

        utilisateurService = new UtilisateurService(
                utilisateurDAO,
                new PasswordHasher(),
                new AdminCodeHasher(),
                authorizationService,
                journalActionService,
                transactionManager);

        auditService = new AuditService(journalActionDAO, authorizationService);
    }
}
