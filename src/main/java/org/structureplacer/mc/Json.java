package org.structureplacer.mc;

import java.util.*;

/** A minimal JSON reader producing Maps, Lists, Strings, Doubles and Booleans, so the plugin needs no libraries. */
public final class Json {
    private final String text;
    private int pos;

    private Json(String text) {
        this.text = text;
    }

    public static Object parse(String text) {
        Json json = new Json(text);
        Object value = json.value();
        json.space();
        if (json.pos != text.length()) {
            throw json.error();
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object value) {
        return (value instanceof Map) ? (Map<String, Object>) value : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Object value) {
        return (value instanceof List) ? (List<Object>) value : Collections.emptyList();
    }

    public static String string(Object value, String defaultValue) {
        return (value instanceof String) ? (String) value : defaultValue;
    }

    public static double number(Object value, double defaultValue) {
        return (value instanceof Double) ? (Double) value : defaultValue;
    }

    private Object value() {
        space();
        char c = peek();
        if (c == '{') {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++;
            space();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                space();
                String key = str();
                space();
                expect(':');
                map.put(key, value());
                space();
                if (peek() == ',') {
                    pos++;
                    space();
                    if (peek() == '}') {
                        // A comma too many
                        pos++;
                        return map;
                    }
                } else {
                    expect('}');
                    return map;
                }
            }
        } else if (c == '[') {
            List<Object> list = new ArrayList<>();
            pos++;
            space();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(value());
                space();
                if (peek() == ',') {
                    pos++;
                    space();
                    if (peek() == ']') {
                        pos++;
                        return list;
                    }
                } else {
                    expect(']');
                    return list;
                }
            }
        } else if (c == '"') {
            return str();
        }
        int start = pos;
        while ((pos < text.length()) && (",]} \t\r\n".indexOf(text.charAt(pos)) == -1)) {
            pos++;
        }
        String word = text.substring(start, pos);
        switch (word) {
            case "true": return Boolean.TRUE;
            case "false": return Boolean.FALSE;
            case "null": return null;
            default:
                try {
                    return Double.valueOf(word);
                } catch (NumberFormatException e) {
                    throw error();
                }
        }
    }

    private String str() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = peek();
            pos++;
            if (c == '"') {
                return sb.toString();
            } else if (c == '\\') {
                c = peek();
                pos++;
                switch (c) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (pos + 4 > text.length()) {
                            throw error();
                        }
                        sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                        pos += 4;
                        break;
                    default: sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
    }

    /** Skip white space, and comments, which some mods have in their files. */
    private void space() {
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if ((c <= ' ') || (c == '\uFEFF')) {
                pos++;
            } else if (text.startsWith("//", pos)) {
                int end = text.indexOf('\n', pos);
                pos = (end == -1) ? text.length() : end;
            } else if (text.startsWith("/*", pos)) {
                int end = text.indexOf("*/", pos + 2);
                pos = (end == -1) ? text.length() : (end + 2);
            } else {
                return;
            }
        }
    }

    private char peek() {
        if (pos >= text.length()) {
            throw error();
        }
        return text.charAt(pos);
    }

    private void expect(char c) {
        if (peek() != c) {
            throw error();
        }
        pos++;
    }

    private IllegalArgumentException error() {
        return new IllegalArgumentException("Invalid JSON at position " + pos);
    }
}
