package com.desktopdoctor.util;

import com.desktopdoctor.diagnostics.IssueStatus;
import com.desktopdoctor.diagnostics.Severity;
import com.desktopdoctor.repair.RiskLevel;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * All user-facing text goes through here instead of being hardcoded, so the
 * app follows the operating system's configured display language
 * (Locale.getDefault() reflects that on Windows) automatically -- no
 * in-app language picker needed. i18n/messages.properties is English and
 * doubles as the fallback for any language without its own translation
 * file; i18n/messages_XX.properties overrides it per language.
 *
 * Placeholders use {0}, {1}, ... and are substituted with plain
 * String.valueOf() -- deliberately not java.text.MessageFormat, which
 * would require every apostrophe in every translation to be doubled to
 * avoid being swallowed as quoting syntax.
 */
public final class Messages {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)\\}");
    private static final ResourceBundle BUNDLE = ResourceBundle.getBundle("i18n.messages", Locale.getDefault());

    private Messages() {
    }

    public static ResourceBundle getBundle() {
        return BUNDLE;
    }

    public static String get(String key) {
        try {
            return BUNDLE.getString(key);
        } catch (MissingResourceException e) {
            return key;
        }
    }

    public static String get(String key, Object... args) {
        String pattern = get(key);
        if (args.length == 0) {
            return pattern;
        }
        StringBuilder result = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(pattern);
        int lastEnd = 0;
        while (matcher.find()) {
            result.append(pattern, lastEnd, matcher.start());
            int index = Integer.parseInt(matcher.group(1));
            result.append(index < args.length ? String.valueOf(args[index]) : matcher.group());
            lastEnd = matcher.end();
        }
        result.append(pattern.substring(lastEnd));
        return result.toString();
    }

    public static String forSeverity(Severity severity) {
        return get("severity." + severity.name());
    }

    public static String forRiskLevel(RiskLevel riskLevel) {
        return get("risk." + riskLevel.name());
    }

    public static String forStatus(IssueStatus status) {
        return get("status." + status.name());
    }

    /** Formats a double using the current locale's decimal separator (e.g. "1,5" in German vs "1.5" in English). */
    public static String number(String formatPattern, double value) {
        return String.format(Locale.getDefault(), formatPattern, value);
    }
}
