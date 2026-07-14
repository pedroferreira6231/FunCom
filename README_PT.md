# FunCom v1.0 — APP de comunicação ChatGPT ↔ FunGPS

A FunCom é uma aplicação Android separada da FunGPS. Não é uma ponte interna da FunGPS.

## Objetivo

Transportar comandos do ChatGPT para a FunGPS por dois canais independentes, sem Acessibilidade:

1. **Escrita:** captura autorizada pelo Android (`MediaProjection`) → frames (`ImageReader`) → OCR local ML Kit → comando `FUNGPS|...` → broadcast explícito para a FunGPS.
2. **Áudio:** captura de reprodução interna (`AudioPlaybackCapture`) → PCM → Vosk inglês → conversão para `FUNGPS|...` → broadcast explícito para a FunGPS.

## Fluxo

```text
Pedro ↔ ChatGPT
          ↓
        FunCom
     ↙            ↘
OCR de ecrã    Áudio interno/Vosk
     ↘            ↙
      FUNGPS|COMANDO|ARGUMENTO
                ↓
     broadcast Android explícito
                ↓
             FunGPS
```

## Sem Acessibilidade

O `AndroidManifest.xml` não declara `AccessibilityService` nem `BIND_ACCESSIBILITY_SERVICE`.

## Contrato com a FunGPS

A FunCom envia para:

- pacote: `com.intelcar.app`
- receiver: `com.intelcar.app.WrittenRoomReceiver`
- action: `com.intelcar.app.WRITTEN_ROOM_COMMAND`
- extra: `command`

A FunGPS v16.7 ou posterior já inclui esse receiver.

## Comandos escritos aceites

Exemplos:

```text
FUNGPS|DESTINO|Leiria
FUNGPS|VELOCIDADE
FUNGPS|ABRIR_MAPS
FUNGPS|METEOROLOGIA
FUNGPS|ALTERAR_LIMITE|90
FUNGPS|DESLIGAR_ALERTA_DISTRACAO
```

## Diagnóstico visível

O ecrã da FunCom mostra:

- captura de ecrã ativa/inativa;
- áudio interno ativo/inativo;
- imagens recebidas;
- leituras OCR concluídas;
- blocos de áudio recebidos;
- último texto OCR;
- última voz reconhecida pelo Vosk;
- último comando detetado;
- resultado do envio à FunGPS;
- erro concreto da última etapa.

## Limite honesto

A source tree foi verificada estruturalmente e os parsers foram executados localmente, mas a APK Android não foi compilada neste ambiente porque não há Android SDK/Gradle completo instalado aqui. A workflow incluída compila no GitHub Actions.

Além disso, a disponibilidade real de captura do áudio reproduzido pelo ChatGPT depende do que o Android e a própria app produtora permitem no telefone. Por isso o canal escrito por OCR é independente do canal de áudio e continua disponível quando o áudio interno não puder ser capturado.
