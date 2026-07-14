package com.intelcar.funcom;

import java.util.Locale;

/** Converte códigos falados legados em comandos escritos reservados. */
public final class VoiceCommandParser {
    private VoiceCommandParser() { }

    public static String toWrittenCommand(String raw) {
        if (raw == null) return null;
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
        if (!s.startsWith("fungps ") && !s.startsWith("fun gps ")) return null;
        s = s.replaceFirst("^fun gps ", "fungps ");

        if (s.startsWith("fungps one ")) {
            String destination = raw.substring(raw.toLowerCase(Locale.ROOT).indexOf("one") + 3).trim();
            return destination.isEmpty() ? null : "FUNGPS|DESTINO|" + capitalize(destination);
        }
        if (s.equals("fungps two")) return "FUNGPS|VELOCIDADE";
        if (s.equals("fungps three")) return "FUNGPS|ABRIR_MAPS";
        if (s.equals("fungps four")) return "FUNGPS|METEOROLOGIA";
        if (s.equals("fungps five")) return "FUNGPS|TEMPO_RESTANTE";
        if (s.equals("fungps six")) return "FUNGPS|DESTINO_ATUAL";
        if (s.equals("fungps seven")) return "FUNGPS|LIMITE_ATUAL";
        if (s.equals("fungps eight")) return "FUNGPS|ESTADO_ALERTAS";
        if (s.equals("fungps nine")) return "FUNGPS|ESTADO_CAMARA";
        if (s.equals("fungps ten")) return "FUNGPS|FECHAR_AIPLUS";
        if (s.startsWith("fungps eleven ")) {
            Integer limit = englishNumberAfterEleven(s);
            return limit == null ? null : "FUNGPS|ALTERAR_LIMITE|" + limit;
        }
        if (s.equals("fungps twelve")) return "FUNGPS|LIGAR_ALERTA_DISTRACAO";
        if (s.equals("fungps thirteen")) return "FUNGPS|DESLIGAR_ALERTA_DISTRACAO";
        if (s.equals("fungps fourteen")) return "FUNGPS|LIGAR_ALERTA_CANSACO";
        if (s.equals("fungps fifteen")) return "FUNGPS|DESLIGAR_ALERTA_CANSACO";
        if (s.equals("fungps sixteen")) return "FUNGPS|LIGAR_ALERTA_CONDUCAO";
        if (s.equals("fungps seventeen")) return "FUNGPS|DESLIGAR_ALERTA_CONDUCAO";
        if (s.equals("fungps eighteen")) return "FUNGPS|LIGAR_ALERTA_VELOCIDADE";
        if (s.equals("fungps nineteen")) return "FUNGPS|DESLIGAR_ALERTA_VELOCIDADE";
        if (s.equals("fungps twenty")) return "FUNGPS|LIGAR_ALERTA_ACIDENTES";
        if (s.equals("fungps twenty one")) return "FUNGPS|DESLIGAR_ALERTA_ACIDENTES";
        if (s.equals("fungps twenty two")) return "FUNGPS|LIGAR_ALERTA_METEO";
        if (s.equals("fungps twenty three")) return "FUNGPS|DESLIGAR_ALERTA_METEO";
        return null;
    }

    private static Integer englishNumberAfterEleven(String s) {
        String n = s.substring("fungps eleven ".length()).trim();
        try {
            int direct = Integer.parseInt(n);
            return direct >= 10 && direct <= 200 ? direct : null;
        } catch (NumberFormatException ignored) { }
        switch (n) {
            case "fifty": return 50;
            case "sixty": return 60;
            case "seventy": return 70;
            case "eighty": return 80;
            case "ninety": return 90;
            case "one hundred": return 100;
            case "one hundred ten": return 110;
            case "one hundred twenty": return 120;
            case "one hundred thirty": return 130;
            default: return null;
        }
    }

    private static String capitalize(String value) {
        String v = value.trim();
        if (v.isEmpty()) return v;
        return Character.toUpperCase(v.charAt(0)) + v.substring(1);
    }
}
