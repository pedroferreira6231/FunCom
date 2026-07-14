package com.intelcar.funcom;

public final class VoiceCommandParserSelfTest {
    private static int passed;
    private static int total;

    public static void main(String[] args) {
        expect("Fungps One Leiria", "FUNGPS|DESTINO|Leiria");
        expect("Fun GPS One Lisboa", "FUNGPS|DESTINO|Lisboa");
        expect("Fungps Two", "FUNGPS|VELOCIDADE");
        expect("Fungps Three", "FUNGPS|ABRIR_MAPS");
        expect("Fungps Four", "FUNGPS|METEOROLOGIA");
        expect("Fungps Five", "FUNGPS|TEMPO_RESTANTE");
        expect("Fungps Six", "FUNGPS|DESTINO_ATUAL");
        expect("Fungps Seven", "FUNGPS|LIMITE_ATUAL");
        expect("Fungps Eight", "FUNGPS|ESTADO_ALERTAS");
        expect("Fungps Nine", "FUNGPS|ESTADO_CAMARA");
        expect("Fungps Ten", "FUNGPS|FECHAR_AIPLUS");
        expect("Fungps Eleven Ninety", "FUNGPS|ALTERAR_LIMITE|90");
        expect("Fungps Twelve", "FUNGPS|LIGAR_ALERTA_DISTRACAO");
        expect("Fungps Thirteen", "FUNGPS|DESLIGAR_ALERTA_DISTRACAO");
        expect("Fungps Fourteen", "FUNGPS|LIGAR_ALERTA_CANSACO");
        expect("Fungps Fifteen", "FUNGPS|DESLIGAR_ALERTA_CANSACO");
        expect("Fungps Sixteen", "FUNGPS|LIGAR_ALERTA_CONDUCAO");
        expect("Fungps Seventeen", "FUNGPS|DESLIGAR_ALERTA_CONDUCAO");
        expect("Fungps Eighteen", "FUNGPS|LIGAR_ALERTA_VELOCIDADE");
        expect("Fungps Nineteen", "FUNGPS|DESLIGAR_ALERTA_VELOCIDADE");
        expect("Fungps Twenty", "FUNGPS|LIGAR_ALERTA_ACIDENTES");
        expect("Fungps Twenty One", "FUNGPS|DESLIGAR_ALERTA_ACIDENTES");
        expect("Fungps Twenty Two", "FUNGPS|LIGAR_ALERTA_METEO");
        expect("Fungps Twenty Three", "FUNGPS|DESLIGAR_ALERTA_METEO");
        expectNone("Pedro quer ir para Leiria");
        System.out.println("VoiceCommandParser: " + passed + "/" + total + " OK");
        if (passed != total) System.exit(1);
    }

    private static void expect(String raw, String expected) {
        total++;
        String found = VoiceCommandParser.toWrittenCommand(raw);
        if (expected.equals(found)) passed++;
        else System.err.println("FAIL: " + raw + " -> " + found + " esperado " + expected);
    }

    private static void expectNone(String raw) {
        total++;
        if (VoiceCommandParser.toWrittenCommand(raw) == null) passed++;
        else System.err.println("FAIL NONE: " + raw);
    }
}
