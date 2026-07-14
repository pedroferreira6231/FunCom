package com.intelcar.funcom;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Extrai apenas comandos reservados FUNGPS|... do texto OCR. */
public final class WrittenCommandParser {
    private static final String PREFIX = "FUNGPS|";

    private WrittenCommandParser() { }

    public static List<String> findCommands(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) return Collections.emptyList();
        String normalized = rawText.replace('｜', '|').replace('¦', '|');
        String upper = normalized.toUpperCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        int start = 0;
        while (true) {
            int index = upper.indexOf(PREFIX, start);
            if (index < 0) break;
            int end = index;
            while (end < normalized.length()) {
                char c = normalized.charAt(end);
                if (c == '\n' || c == '\r') break;
                end++;
            }
            String candidate = normalized.substring(index, end).trim();
            candidate = candidate.replaceAll("[\\s\\u00A0]+", " ");
            String canonical = canonicalize(candidate);
            if (canonical != null && !result.contains(canonical)) result.add(canonical);
            start = Math.max(end + 1, index + PREFIX.length());
        }
        return result;
    }

    public static String canonicalize(String candidate) {
        if (candidate == null) return null;
        String value = candidate.trim().replace('｜', '|').replace('¦', '|');
        if (!value.toUpperCase(Locale.ROOT).startsWith(PREFIX)) return null;
        String[] parts = value.split("\\|", 3);
        if (parts.length < 2) return null;
        String command = stripAccents(parts[1]).toUpperCase(Locale.ROOT).replace(' ', '_').trim();
        String arg = parts.length >= 3 ? parts[2].trim() : "";

        switch (command) {
            case "DESTINO": return arg.isEmpty() ? null : "FUNGPS|DESTINO|" + arg;
            case "VELOCIDADE": return "FUNGPS|VELOCIDADE";
            case "ABRIR_MAPS": return "FUNGPS|ABRIR_MAPS";
            case "METEOROLOGIA": return "FUNGPS|METEOROLOGIA";
            case "TEMPO_RESTANTE": return "FUNGPS|TEMPO_RESTANTE";
            case "DESTINO_ATUAL": return "FUNGPS|DESTINO_ATUAL";
            case "LIMITE_ATUAL": return "FUNGPS|LIMITE_ATUAL";
            case "ESTADO_ALERTAS": return "FUNGPS|ESTADO_ALERTAS";
            case "ESTADO_CAMARA": return "FUNGPS|ESTADO_CAMARA";
            case "FECHAR_AIPLUS": return "FUNGPS|FECHAR_AIPLUS";
            case "ALTERAR_LIMITE":
                if (!arg.matches("\\d{2,3}")) return null;
                int limit = Integer.parseInt(arg);
                return limit >= 10 && limit <= 200 ? "FUNGPS|ALTERAR_LIMITE|" + limit : null;
            case "LIGAR_ALERTA_DISTRACAO": return "FUNGPS|LIGAR_ALERTA_DISTRACAO";
            case "DESLIGAR_ALERTA_DISTRACAO": return "FUNGPS|DESLIGAR_ALERTA_DISTRACAO";
            case "LIGAR_ALERTA_CANSACO": return "FUNGPS|LIGAR_ALERTA_CANSACO";
            case "DESLIGAR_ALERTA_CANSACO": return "FUNGPS|DESLIGAR_ALERTA_CANSACO";
            case "LIGAR_ALERTA_CONDUCAO": return "FUNGPS|LIGAR_ALERTA_CONDUCAO";
            case "DESLIGAR_ALERTA_CONDUCAO": return "FUNGPS|DESLIGAR_ALERTA_CONDUCAO";
            case "LIGAR_ALERTA_VELOCIDADE": return "FUNGPS|LIGAR_ALERTA_VELOCIDADE";
            case "DESLIGAR_ALERTA_VELOCIDADE": return "FUNGPS|DESLIGAR_ALERTA_VELOCIDADE";
            case "LIGAR_ALERTA_ACIDENTES": return "FUNGPS|LIGAR_ALERTA_ACIDENTES";
            case "DESLIGAR_ALERTA_ACIDENTES": return "FUNGPS|DESLIGAR_ALERTA_ACIDENTES";
            case "LIGAR_ALERTA_METEO": return "FUNGPS|LIGAR_ALERTA_METEO";
            case "DESLIGAR_ALERTA_METEO": return "FUNGPS|DESLIGAR_ALERTA_METEO";
            default: return null;
        }
    }

    private static String stripAccents(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }
}
