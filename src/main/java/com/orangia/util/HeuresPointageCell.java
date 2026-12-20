package com.orangia.util;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.util.Callback;

import java.math.BigDecimal;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Cellule de tableau permettant la saisie directe des heures travaillées dès que
 * l'ouvrier est marqué présent, avec validation sur Entrée ou perte de focus.
 */
public final class HeuresPointageCell {

    private static final BigDecimal MAX_HEURES = BigDecimal.valueOf(24);

    private HeuresPointageCell() {
    }

    public static <S> Callback<TableColumn<S, String>, TableCell<S, String>> forColumn(
            Function<S, BooleanProperty> presentExtractor,
            Function<S, StringProperty> heuresExtractor,
            BooleanSupplier editableSupplier,
            Runnable onChanged) {

        return column -> new TableCell<>() {
            private final TextField field = new TextField();
            private boolean updating = false;

            {
                field.setAlignment(Pos.CENTER_RIGHT);
                field.setMaxWidth(Double.MAX_VALUE);
                field.setPromptText("7");
                field.setOnAction(e -> commit());
                field.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                    if (wasFocused && !isFocused) {
                        commit();
                    }
                });
            }

            private void commit() {
                if (updating) return;
                S rowItem = getTableRow() == null ? null : getTableRow().getItem();
                if (rowItem == null) return;
                BooleanProperty present = presentExtractor.apply(rowItem);
                if (present != null && !present.get()) return;

                StringProperty prop = heuresExtractor.apply(rowItem);
                String raw = field.getText() == null ? "" : field.getText().trim().replace(',', '.');
                BigDecimal parsed = parseHeures(raw);
                if (parsed == null || parsed.compareTo(BigDecimal.ZERO) <= 0 || parsed.compareTo(MAX_HEURES) > 0) {
                    updating = true;
                    field.setText(prop.get() == null ? "" : prop.get());
                    updating = false;
                    return;
                }
                String formatted = parsed.stripTrailingZeros().toPlainString();
                if (!formatted.equals(prop.get())) {
                    prop.set(formatted);
                }
                updating = true;
                field.setText(formatted);
                updating = false;
                if (onChanged != null) {
                    onChanged.run();
                }
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                S rowItem = getTableRow() == null ? null : getTableRow().getItem();
                if (empty || rowItem == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                BooleanProperty presentProp = presentExtractor.apply(rowItem);
                boolean isPresent = presentProp != null && presentProp.get();
                boolean canEdit = isPresent && (editableSupplier == null || editableSupplier.getAsBoolean());
                updating = true;
                field.setText(isPresent ? (item == null ? "" : item) : "0");
                field.setDisable(!canEdit);
                field.setEditable(canEdit);
                field.setStyle(isPresent
                        ? "-fx-background-color: #FFFFFF; -fx-border-color: #CBD5E1; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 4 8;"
                        : "-fx-background-color: #F1F5F9; -fx-text-fill: #94A3B8; -fx-border-color: #E2E8F0; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 4 8;");
                updating = false;
                setText(null);
                setGraphic(field);
            }
        };
    }

    public static <S> Callback<TableColumn<S, String>, TableCell<S, String>> forTextColumn(
            Function<S, StringProperty> textExtractor,
            BooleanSupplier editableSupplier,
            String prompt,
            Runnable onChanged) {

        return column -> new TableCell<>() {
            private final TextField field = new TextField();
            private boolean updating = false;

            {
                field.setMaxWidth(Double.MAX_VALUE);
                if (prompt != null) field.setPromptText(prompt);
                field.setOnAction(e -> commit());
                field.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                    if (wasFocused && !isFocused) {
                        commit();
                    }
                });
            }

            private void commit() {
                if (updating) return;
                S rowItem = getTableRow() == null ? null : getTableRow().getItem();
                if (rowItem == null) return;
                StringProperty prop = textExtractor.apply(rowItem);
                String val = field.getText() == null ? "" : field.getText().trim();
                if (!val.equals(prop.get())) {
                    prop.set(val);
                    if (onChanged != null) onChanged.run();
                }
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                S rowItem = getTableRow() == null ? null : getTableRow().getItem();
                if (empty || rowItem == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                boolean canEdit = editableSupplier == null || editableSupplier.getAsBoolean();
                updating = true;
                field.setText(item == null ? "" : item);
                field.setEditable(canEdit);
                field.setDisable(!canEdit);
                updating = false;
                setText(null);
                setGraphic(field);
            }
        };
    }

    public static BigDecimal parseHeures(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return new BigDecimal(raw.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String formatStatutHoraire(boolean present, BigDecimal heures, BigDecimal heuresRequises) {
        if (!present) {
            return "Absent (0h)";
        }
        BigDecimal req = heuresRequises == null ? BigDecimal.valueOf(7) : heuresRequises;
        BigDecimal h = heures == null ? req : heures;
        String hStr = h.stripTrailingZeros().toPlainString();
        String reqStr = req.stripTrailingZeros().toPlainString();
        if (h.compareTo(req) >= 0) {
            return "✓ Complet (" + hStr + "/" + reqStr + "h)";
        }
        return "⚠ Heures partielles (" + hStr + "/" + reqStr + "h)";
    }
}
