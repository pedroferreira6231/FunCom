from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
manifest = root / "app/src/main/AndroidManifest.xml"
service = root / "app/src/main/java/com/intelcar/funcom/CommunicationService.java"
sender = root / "app/src/main/java/com/intelcar/funcom/FunGpsSender.java"
gradle = root / "app/build.gradle"
workflow_dir = root / ".github/workflows"
workflow_files = (
    list(workflow_dir.glob("*.yml"))
    + list(workflow_dir.glob("*.yaml"))
)

checks = []
def check(name, condition):
    checks.append((name, bool(condition)))

manifest_text = manifest.read_text()
service_text = service.read_text()
sender_text = sender.read_text()
gradle_text = gradle.read_text()

ET.parse(manifest)
check("Manifest XML válido", True)
check("Sem AccessibilityService", "AccessibilityService" not in manifest_text and "BIND_ACCESSIBILITY_SERVICE" not in manifest_text)
check("MediaProjection declarada", "FOREGROUND_SERVICE_MEDIA_PROJECTION" in manifest_text)
check("Microfone declarado", "RECORD_AUDIO" in manifest_text)
check("Serviço externo separado", "com.intelcar.funcom" in gradle_text)
check("OCR ML Kit presente", "TextRecognition.getClient" in service_text)
check("ImageReader presente", "ImageReader.newInstance" in service_text)
check("VirtualDisplay presente", "createVirtualDisplay" in service_text)
check("AudioPlaybackCapture presente", "AudioPlaybackCaptureConfiguration" in service_text)
check("Vosk recebe PCM", "acceptWaveForm(buffer, read)" in service_text)
check("Filtro UID ChatGPT", 'getApplicationInfo("com.openai.chatgpt"' in service_text)
check("Broadcast explícito para FunGPS", 'new ComponentName(FUNGPS_PACKAGE, FUNGPS_RECEIVER)' in sender_text)
check("Receiver FunGPS correto", 'com.intelcar.app.WrittenRoomReceiver' in sender_text)
check("Ação FunGPS correta", 'com.intelcar.app.WRITTEN_ROOM_COMMAND' in sender_text)
check("Extra command correto", 'EXTRA_COMMAND = "command"' in sender_text)
check("Workflow incluída", bool(workflow_files))
print("Workflows encontradas:", [f.name for f in workflow_files])
check("Versão 1.0", "versionCode 100" in gradle_text and "versionName '1.0'" in gradle_text)

for name, ok in checks:
    print(("OK  " if ok else "FAIL") + name)

passed = sum(ok for _, ok in checks)
print(f"\nFunCom v1.0: {passed}/{len(checks)} verificações OK")
if passed != len(checks):
    sys.exit(1)
