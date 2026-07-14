package com.intelcar.funcom;

import java.util.List;

public final class WrittenCommandParserSelfTest {
    private static int passed;
    private static int total;

    public static void main(String[] args) {
        expectOne("FUNGPS|DESTINO|Leiria", "FUNGPS|DESTINO|Leiria");
        expectOne("texto normal\nFUNGPS|VELOCIDADE\nmais texto", "FUNGPS|VELOCIDADE");
        expectOne("FUNGPS｜ABRIR_MAPS", "FUNGPS|ABRIR_MAPS");
        expectOne("fungps|meteorologia", "FUNGPS|METEOROLOGIA");
        expectOne("FUNGPS|ALTERAR_LIMITE|90", "FUNGPS|ALTERAR_LIMITE|90");
        expectNone("DESTINO Leiria");
        expectNone("FUNGPS|ALTERAR_LIMITE|999");
        expectNone("FUNGPS|DESTINO|");
        expectOne("FUNGPS|LIGAR_ALERTA_DISTRACAO", "FUNGPS|LIGAR_ALERTA_DISTRACAO");
        expectOne("FUNGPS|DESLIGAR_ALERTA_CANSACO", "FUNGPS|DESLIGAR_ALERTA_CANSACO");
        expectOne("FUNGPS|ESTADO_CAMARA", "FUNGPS|ESTADO_CAMARA");
        expectOne("FUNGPS|TEMPO_RESTANTE", "FUNGPS|TEMPO_RESTANTE");
        expectTwo("FUNGPS|VELOCIDADE\nFUNGPS|DESTINO_ATUAL");
        expectOne("abc FUNGPS|DESTINO|Torres Novas", "FUNGPS|DESTINO|Torres Novas");
        expectOne("FUNGPS|ESTADO_ALERTAS", "FUNGPS|ESTADO_ALERTAS");
        expectOne("FUNGPS|LIMITE_ATUAL", "FUNGPS|LIMITE_ATUAL");
        expectOne("FUNGPS|FECHAR_AIPLUS", "FUNGPS|FECHAR_AIPLUS");
        expectOne("FUNGPS|LIGAR_ALERTA_ACIDENTES", "FUNGPS|LIGAR_ALERTA_ACIDENTES");
        expectOne("FUNGPS|DESLIGAR_ALERTA_METEO", "FUNGPS|DESLIGAR_ALERTA_METEO");
        expectNone("FUNGPS|COMANDO_INVENTADO");
        expectOne("FUNGPS|DESTINO|Fátima", "FUNGPS|DESTINO|Fátima");
        System.out.println("WrittenCommandParser: " + passed + "/" + total + " OK");
        if (passed != total) System.exit(1);
    }

    private static void expectOne(String raw, String expected) {
        total++;
        List<String> found = WrittenCommandParser.findCommands(raw);
        if (found.size() == 1 && expected.equals(found.get(0))) passed++;
        else System.err.println("FAIL: " + raw + " -> " + found + " esperado " + expected);
    }

    private static void expectNone(String raw) {
        total++;
        List<String> found = WrittenCommandParser.findCommands(raw);
        if (found.isEmpty()) passed++;
        else System.err.println("FAIL NONE: " + raw + " -> " + found);
    }

    private static void expectTwo(String raw) {
        total++;
        List<String> found = WrittenCommandParser.findCommands(raw);
        if (found.size() == 2) passed++;
        else System.err.println("FAIL TWO: " + raw + " -> " + found);
    }
}
