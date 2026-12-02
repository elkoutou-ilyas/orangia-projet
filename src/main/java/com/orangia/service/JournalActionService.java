package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.JournalAction;
import com.orangia.model.Utilisateur;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Point d'entrée unique et centralisé pour la journalisation métier et sécurité (append-only).
 *
 * <p>Contrat inter-membres : tous les Services (RH, Fermes, Production, Comptabilité,
 * Auth, Utilisateurs, Paramètres) appellent ce service pour tracer leurs actions
 * importantes. Aucun secret (mot de passe, code Admin, hash, token) ne peut
 * jamais être écrit dans le journal.</p>
 */
public class JournalActionService {

    public static final String RESULTAT_SUCCES = "SUCCES";
    public static final String RESULTAT_ECHEC = "ECHEC";

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "motdepasse", "mot_de_passe", "motdepassehash", "mot_de_passe_hash",
            "password", "passwd", "pwd",
            "codeacces", "code_acces", "codeacceshash", "code_acces_hash",
            "admincode", "admin_code", "codeadmin", "code_admin",
            "secret", "token", "hash"
    );

    private static final Pattern SENSITIVE_TEXT_PATTERN = Pattern.compile(
            "(?i)(password|mot_de_passe|motdepasse|code_acces|admin_code|codeadmin|secret|token)\\s*[:=]\\s*\\S+"
    );

    private final JournalActionDAO journalActionDAO;

    public JournalActionService(JournalActionDAO journalActionDAO) {
        if (journalActionDAO == null) {
            throw new IllegalArgumentException("JournalActionDAO obligatoire.");
        }
        this.journalActionDAO = journalActionDAO;
    }

    /**
     * Journalise une action métier avec une connexion autonome.
     */
    public JournalAction logAction(
            Long idUtilisateur,
            Long idFerme,
            String action,
            String module,
            String typeOperation,
            Long idOperation,
            String description,
            Map<String, ?> anciennesValeurs,
            Map<String, ?> nouvellesValeurs,
            String resultat,
            String motif
    ) {
        JournalAction entry = buildEntry(
                idUtilisateur, null, idFerme, action, module, typeOperation,
                idOperation, description, anciennesValeurs, nouvellesValeurs, resultat, motif
        );
        try {
            return journalActionDAO.save(entry);
        } catch (SQLException e) {
            throw new DatabaseException("Impossible d'enregistrer l'entrée dans le journal d'actions.", e);
        }
    }

    /**
     * Journalise une action métier dans une transaction existante (connexion partagée).
     */
    public JournalAction logAction(
            Long idUtilisateur,
            Long idFerme,
            String action,
            String module,
            String typeOperation,
            Long idOperation,
            String description,
            Map<String, ?> anciennesValeurs,
            Map<String, ?> nouvellesValeurs,
            String resultat,
            String motif,
            Connection connection
    ) throws SQLException {
        JournalAction entry = buildEntry(
                idUtilisateur, null, idFerme, action, module, typeOperation,
                idOperation, description, anciennesValeurs, nouvellesValeurs, resultat, motif
        );
        return journalActionDAO.save(entry, connection);
    }

    /**
     * Journalise un événement de sécurité (connexion réussie/échouée, mauvais espace, déblocage...).
     */
    public JournalAction logSecurityEvent(
            Long idUtilisateur,
            String identifiantTente,
            Long idFerme,
            String action,
            String description,
            String resultat,
            String motif
    ) {
        JournalAction entry = buildEntry(
                idUtilisateur, identifiantTente, idFerme, action, "SECURITE", "AUTHENTIFICATION",
                idUtilisateur, description, null, null, resultat, motif
        );
        try {
            return journalActionDAO.save(entry);
        } catch (SQLException e) {
            throw new DatabaseException("Impossible d'enregistrer l'événement de sécurité.", e);
        }
    }

    /**
     * Journalise un événement de sécurité dans une transaction existante.
     */
    public JournalAction logSecurityEvent(
            Long idUtilisateur,
            String identifiantTente,
            Long idFerme,
            String action,
            String description,
            String resultat,
            String motif,
            Connection connection
    ) throws SQLException {
        JournalAction entry = buildEntry(
                idUtilisateur, identifiantTente, idFerme, action, "SECURITE", "AUTHENTIFICATION",
                idUtilisateur, description, null, null, resultat, motif
        );
        return journalActionDAO.save(entry, connection);
    }

    private static JournalAction buildEntry(
            Long idUtilisateur,
            String identifiantTente,
            Long idFerme,
            String action,
            String module,
            String typeOperation,
            Long idOperation,
            String description,
            Map<String, ?> anciennesValeurs,
            Map<String, ?> nouvellesValeurs,
            String resultat,
            String motif
    ) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("Le nom de l'action à journaliser est obligatoire.");
        }
        if (idUtilisateur == null && (identifiantTente == null || identifiantTente.isBlank())) {
            throw new IllegalArgumentException(
                    "Un identifiant utilisateur ou un identifiant tenté est obligatoire pour le journal.");
        }

        JournalAction entry = new JournalAction();
        if (idUtilisateur != null) {
            Utilisateur userRef = new Utilisateur();
            userRef.setIdUtilisateur(idUtilisateur);
            entry.setUtilisateur(userRef);
        }
        entry.setIdentifiantTente(identifiantTente != null ? identifiantTente.trim() : null);
        entry.setIdFerme(idFerme);
        entry.setAction(action.trim());
        entry.setModule(module != null ? module.trim() : null);
        entry.setTypeOperation(typeOperation != null ? typeOperation.trim() : null);
        entry.setIdOperation(idOperation);
        entry.setDateAction(OffsetDateTime.now());
        entry.setDescription(sanitizeText(description));
        entry.setAnciennesValeurs(toSanitizedJson(anciennesValeurs));
        entry.setNouvellesValeurs(toSanitizedJson(nouvellesValeurs));
        entry.setResultat(normalizeResultat(resultat));
        entry.setMotif(sanitizeText(motif));
        return entry;
    }

    private static String normalizeResultat(String resultat) {
        if (resultat == null || resultat.isBlank()) {
            return RESULTAT_SUCCES;
        }
        String upper = resultat.trim().toUpperCase(Locale.ROOT);
        if (!RESULTAT_SUCCES.equals(upper) && !RESULTAT_ECHEC.equals(upper)) {
            throw new IllegalArgumentException("Résultat de journal invalide : " + resultat);
        }
        return upper;
    }

    static String sanitizeText(String text) {
        if (text == null) {
            return null;
        }
        return SENSITIVE_TEXT_PATTERN.matcher(text).replaceAll("$1=[REDACTED]");
    }

    static String toSanitizedJson(Map<String, ?> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        for (Map.Entry<String, ?> e : values.entrySet()) {
            String key = e.getKey();
            if (key == null) {
                continue;
            }
            if (isSensitiveKey(key)) {
                safe.put(key, "[REDACTED]");
            } else {
                safe.put(key, sanitizeValue(e.getValue()));
            }
        }
        return serializeJsonObject(safe);
    }

    /**
     * Nettoie récursivement les valeurs simples, cartes et collections afin
     * qu'aucune clé sensible imbriquée ne puisse atteindre le journal.
     */
    private static Object sanitizeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return sanitizeText(s);
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> nested = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String nestedKey = entry.getKey().toString();
                if (isSensitiveKey(nestedKey)) {
                    nested.put(nestedKey, "[REDACTED]");
                } else {
                    nested.put(nestedKey, sanitizeValue(entry.getValue()));
                }
            }
            return nested;
        }
        if (value instanceof Iterable<?> iterable) {
            java.util.List<Object> list = new java.util.ArrayList<>();
            for (Object item : iterable) {
                list.add(sanitizeValue(item));
            }
            return list;
        }
        return sanitizeText(value.toString());
    }

    private static boolean isSensitiveKey(String key) {
        String norm = key.toLowerCase(Locale.ROOT).replaceAll("[\\s\\-_]", "");
        for (String sensitive : SENSITIVE_KEYS) {
            if (norm.contains(sensitive.replace("_", ""))) {
                return true;
            }
        }
        return false;
    }

    private static String serializeJsonObject(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escapeJson(entry.getKey())).append("\":");
            appendJsonValue(sb, entry.getValue());
        }
        sb.append('}');
        return sb.toString();
    }

    private static void appendJsonValue(StringBuilder sb, Object val) {
        if (val == null) {
            sb.append("null");
        } else if (val instanceof Number || val instanceof Boolean) {
            sb.append(val);
        } else if (val instanceof Map<?, ?> nested) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : nested.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append('"').append(escapeJson(String.valueOf(entry.getKey()))).append("\":");
                appendJsonValue(sb, entry.getValue());
            }
            sb.append('}');
        } else if (val instanceof Iterable<?> iterable) {
            sb.append('[');
            boolean first = true;
            for (Object item : iterable) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                appendJsonValue(sb, item);
            }
            sb.append(']');
        } else {
            sb.append('"').append(escapeJson(val.toString())).append('"');
        }
    }

    private static String escapeJson(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
