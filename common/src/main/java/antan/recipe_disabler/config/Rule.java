package antan.recipe_disabler.config;

import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public record Rule(String raw, Kind kind, Pattern namespace, Pattern path) {

    public enum Kind {
        ID,
        OUTPUT,
        TYPE
    }

    public static Optional<Rule> parse(String raw) {
        Kind kind = Kind.ID;
        String body = raw;
        if (raw.startsWith("output:")) {
            kind = Kind.OUTPUT;
            body = raw.substring(7);
        } else if (raw.startsWith("type:")) {
            kind = Kind.TYPE;
            body = raw.substring(5);
        }
        int separator = body.indexOf(':');
        if (separator <= 0 || separator == body.length() - 1) return Optional.empty();
        try {
            return Optional.of(new Rule(
                    raw,
                    kind,
                    Pattern.compile(body.substring(0, separator)),
                    Pattern.compile(body.substring(separator + 1))));
        } catch (PatternSyntaxException e) {
            return Optional.empty();
        }
    }

    public boolean matchesNamespace(String value) {
        return namespace.matcher(value).matches();
    }

    public boolean matchesPath(String value) {
        return path.matcher(value).matches();
    }
}
