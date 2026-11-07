package de.rechnungslupe.engine;

import de.rechnungslupe.model.Finding;
import de.rechnungslupe.model.Severity;
import de.rechnungslupe.model.Source;
import org.mustangproject.validator.ESeverity;
import org.mustangproject.validator.ValidationContext;
import org.mustangproject.validator.ValidationResultItem;
import org.mustangproject.validator.ZUGFeRDValidator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Prüft PDF (ZUGFeRD/Factur-X) und XML mit der Mustang-Validator-Bibliothek. */
public final class MustangEngine {

    public record Outcome(boolean valid, String format, String profile, List<Finding> findings, String reportXml) {
    }

    public Outcome validate(Path file) {
        ZUGFeRDValidator validator = new ZUGFeRDValidator();
        String reportXml = validator.validate(file.toString());
        ValidationContext ctx = validator.getContext();

        List<Finding> findings = new ArrayList<>();
        for (ValidationResultItem item : ctx.getResults()) {
            findings.add(new Finding(
                    Source.MUSTANG,
                    map(item.getSeverity()),
                    item.getID(),
                    cleanMessage(item.getMessage()),
                    cleanLocation(item.getLocation()),
                    item.getPart() == null ? "" : item.getPart().name()));
        }
        return new Outcome(ctx.isValid(), ctx.getFormat(), ctx.getProfile(), findings, reportXml);
    }

    /** Entfernt das vorangestellte "[REGEL]-" und das angehängte "[ID REGEL] from ...xslt)". */
    static String cleanMessage(String message) {
        if (message == null) {
            return "";
        }
        if (message.startsWith("Cannot invoke") || message.startsWith("Cannot read")) {
            return "Mustang konnte das Dokument nicht auswerten (interner Fehler, oft bei ungewöhnlicher Kodierung oder fehlendem Profil): "
                    + message;
        }
        return message
                .replaceFirst("^\\s*\\[[^\\]]+\\]-?\\s*", "")
                .replaceFirst("\\s*\\[ID [^\\]]*\\]\\s*from\\s+\\S+?\\)?\\s*$", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** Macht aus /*:Name[namespace-uri()='...'][1]/... ein lesbares /Name[1]/... */
    static String cleanLocation(String location) {
        if (location == null) {
            return "";
        }
        return location
                .replaceAll("\\[namespace-uri\\(\\)='[^']*'\\]", "")
                .replace("*:", "");
    }

    static Severity map(ESeverity s) {
        if (s == null) {
            return Severity.INFO;
        }
        return switch (s) {
            case notice -> Severity.INFO;
            case warning -> Severity.WARNING;
            case error -> Severity.ERROR;
            case fatal, exception -> Severity.FATAL;
        };
    }
}
