package com.lingo.web;

import com.lingo.exception.ValidationException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JDK lightweight JSON serializer and recursive-descent parser for REST API payloads.
 */
public final class JsonCodec {
    private JsonCodec() {
    }

    public static String toJson(Object value) {
        StringBuilder sb = new StringBuilder();
        appendValue(sb, value);
        return sb.toString();
    }

    private static void appendValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof Boolean) {
            sb.append(((Boolean) value) ? "true" : "false");
        } else if (value instanceof Number) {
            if (value instanceof Double) {
                double d = (Double) value;
                if (!Double.isFinite(d)) {
                    sb.append("null");
                } else {
                    sb.append(value.toString());
                }
            } else if (value instanceof Float) {
                float f = (Float) value;
                if (!Float.isFinite(f)) {
                    sb.append("null");
                } else {
                    sb.append(value.toString());
                }
            } else {
                sb.append(value.toString());
            }
        } else if (value instanceof String) {
            appendQuoted(sb, (String) value);
        } else if (value instanceof Map<?, ?>) {
            appendMap(sb, (Map<?, ?>) value);
        } else if (value instanceof Collection<?>) {
            appendCollection(sb, (Collection<?>) value);
        } else if (value instanceof Enum<?>) {
            appendQuoted(sb, ((Enum<?>) value).name());
        } else {
            appendQuoted(sb, value.toString());
        }
    }

    private static void appendMap(StringBuilder sb, Map<?, ?> map) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            appendQuoted(sb, String.valueOf(entry.getKey()));
            sb.append(':');
            appendValue(sb, entry.getValue());
        }
        sb.append('}');
    }

    private static void appendCollection(StringBuilder sb, Collection<?> items) {
        sb.append('[');
        boolean first = true;
        for (Object item : items) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            appendValue(sb, item);
        }
        sb.append(']');
    }

    private static void appendQuoted(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new ValidationException("Du lieu JSON khong duoc de trong.");
        }
        Parser parser = new Parser(json);
        Object root = parser.parseValue();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new ValidationException("Du lieu JSON chua ky tu thua khong hop le.");
        }
        if (!(root instanceof Map<?, ?>)) {
            throw new ValidationException("Du lieu JSON phai la mot object {...}.");
        }
        return (Map<String, Object>) root;
    }

    public static String reqString(Map<String, Object> map, String key, String label) {
        Object val = map.get(key);
        if (val == null) {
            throw new ValidationException(label + " khong duoc de trong.");
        }
        if (!(val instanceof String)) {
            throw new ValidationException(label + " phai la chuoi ky tu.");
        }
        String text = ((String) val).trim();
        if (text.isEmpty()) {
            throw new ValidationException(label + " khong duoc de trong.");
        }
        return text;
    }

    public static String optString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) {
            return "";
        }
        return String.valueOf(val).trim();
    }

    public static int reqInt(Map<String, Object> map, String key, String label) {
        long val = reqLong(map, key, label);
        if (val < Integer.MIN_VALUE || val > Integer.MAX_VALUE) {
            throw new ValidationException(label + " vuot qua pham vi so nguyen 32-bit.");
        }
        return (int) val;
    }

    public static long reqLong(Map<String, Object> map, String key, String label) {
        Object val = map.get(key);
        if (val == null) {
            throw new ValidationException(label + " khong duoc de trong.");
        }
        if (val instanceof Long) {
            return (Long) val;
        }
        if (val instanceof Integer) {
            return ((Integer) val).longValue();
        }
        if (val instanceof Number) {
            double d = ((Number) val).doubleValue();
            if (!Double.isFinite(d) || d != Math.rint(d)) {
                throw new ValidationException(label + " phai la so nguyen.");
            }
            return (long) d;
        }
        if (val instanceof String) {
            String s = ((String) val).trim();
            if (s.isEmpty()) {
                throw new ValidationException(label + " khong duoc de trong.");
            }
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ex) {
                throw new ValidationException(label + " phai la so nguyen hop le.");
            }
        }
        throw new ValidationException(label + " phai la so nguyen hop le.");
    }

    private static final class Parser {
        private final String src;
        private int pos = 0;

        private Parser(String src) {
            this.src = src;
        }

        private boolean isAtEnd() {
            return pos >= src.length();
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private Object parseValue() {
            skipWhitespace();
            if (isAtEnd()) {
                throw new ValidationException("JSON ket thuc dot ngot.");
            }
            char ch = src.charAt(pos);
            switch (ch) {
                case '{':
                    return parseObjectInternal();
                case '[':
                    return parseArray();
                case '"':
                    return parseString();
                case 't':
                    expectLiteral("true");
                    return Boolean.TRUE;
                case 'f':
                    expectLiteral("false");
                    return Boolean.FALSE;
                case 'n':
                    expectLiteral("null");
                    return null;
                default:
                    if (ch == '-' || (ch >= '0' && ch <= '9')) {
                        return parseNumber();
                    }
                    throw new ValidationException("Ky tu JSON khong hop le tai vi tri " + pos + ": '" + ch + "'");
            }
        }

        private Map<String, Object> parseObjectInternal() {
            pos++; // consume '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (!isAtEnd() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (isAtEnd() || src.charAt(pos) != '"') {
                    throw new ValidationException("Thieu ten truong JSON hop le.");
                }
                String key = parseString();
                skipWhitespace();
                if (isAtEnd() || src.charAt(pos) != ':') {
                    throw new ValidationException("Thieu dau ':' sau ten truong '" + key + "'.");
                }
                pos++;
                Object val = parseValue();
                map.put(key, val);
                skipWhitespace();
                if (isAtEnd()) {
                    throw new ValidationException("Object JSON chua duoc dong bang '}'.");
                }
                char sep = src.charAt(pos++);
                if (sep == '}') {
                    return map;
                }
                if (sep != ',') {
                    throw new ValidationException("Thieu dau ',' hoac '}' trong JSON.");
                }
            }
        }

        private List<Object> parseArray() {
            pos++; // consume '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (!isAtEnd() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (isAtEnd()) {
                    throw new ValidationException("Mang JSON chua duoc dong bang ']'.");
                }
                char sep = src.charAt(pos++);
                if (sep == ']') {
                    return list;
                }
                if (sep != ',') {
                    throw new ValidationException("Thieu dau ',' hoac ']' trong mang JSON.");
                }
            }
        }

        private String parseString() {
            pos++; // consume opening '"'
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char ch = src.charAt(pos++);
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch == '\\') {
                    if (pos >= src.length()) {
                        throw new ValidationException("Chuoi escape JSON khong hop le.");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"':
                            sb.append('"');
                            break;
                        case '\\':
                            sb.append('\\');
                            break;
                        case '/':
                            sb.append('/');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new ValidationException("Ma \\uXXXX khong hop le trong JSON.");
                            }
                            String hex = src.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException ex) {
                                throw new ValidationException("Ma \\uXXXX khong hop le: " + hex);
                            }
                            break;
                        default:
                            throw new ValidationException("Ky tu escape khong ho tro: \\" + esc);
                    }
                } else {
                    sb.append(ch);
                }
            }
            throw new ValidationException("Chuoi JSON chua duoc dong dau '\"'.");
        }

        private Number parseNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') {
                pos++;
            }
            boolean isFloat = false;
            int digits = 0;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
                digits++;
            }
            if (digits == 0) {
                throw new ValidationException("So JSON khong hop le.");
            }
            if (pos < src.length() && src.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                int fracDigits = 0;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                    pos++;
                    fracDigits++;
                }
                if (fracDigits == 0) {
                    throw new ValidationException("Phan thap phan JSON khong hop le.");
                }
            }
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                int expDigits = 0;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                    pos++;
                    expDigits++;
                }
                if (expDigits == 0) {
                    throw new ValidationException("So mu JSON khong hop le.");
                }
            }
            String token = src.substring(start, pos);
            try {
                if (isFloat) {
                    return Double.parseDouble(token);
                }
                return Long.parseLong(token);
            } catch (NumberFormatException ex) {
                throw new ValidationException("Gia tri so JSON khong hop le: " + token);
            }
        }

        private void expectLiteral(String literal) {
            if (!src.startsWith(literal, pos)) {
                throw new ValidationException("Gia tri JSON khong hop le gan vi tri " + pos);
            }
            pos += literal.length();
        }
    }
}
