#!/usr/bin/env python3
"""Convert the archived Android overlay into an independent Chess.com app."""
from pathlib import Path
import re
import shutil
import sys
import textwrap

OLD = "com.example.chessoverlay"
NEW = "com.heeyul010302byte.chesscomoverlay"

def require_replace(source, old, new, label):
    count = source.count(old)
    if count != 1:
        raise RuntimeError(f"{label}: expected one match, found {count}")
    return source.replace(old, new, 1)

def main(root: Path):
    app = root / "app"
    old_dir = app / "src/main/java/com/example/chessoverlay"
    new_dir = app / "src/main/java/com/heeyul010302byte/chesscomoverlay"
    if not old_dir.is_dir():
        raise RuntimeError(f"Source package missing: {old_dir}")
    new_dir.parent.mkdir(parents=True, exist_ok=True)
    shutil.move(str(old_dir), str(new_dir))

    # Change every Kotlin package declaration, manifest/action namespace and docs.
    suffixes = {".kt", ".kts", ".xml", ".gradle", ".properties", ".md", ".txt", ".sh", ".py"}
    for path in root.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in suffixes:
            continue
        if "legacy_python" in path.parts:
            continue
        try:
            source = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        updated = source.replace(OLD, NEW)
        updated = updated.replace("Duolingo", "Chess.com").replace("듀오링고", "Chess.com")
        updated = updated.replace("Chess Overlay", "Chess.com Overlay AI")
        if updated != source:
            path.write_text(updated, encoding="utf-8")

    gradle = app / "build.gradle.kts"
    g = gradle.read_text(encoding="utf-8")
    g, n1 = re.subn(r'(?m)^(\s*namespace\s*=\s*)"[^"]+"', r'\1"' + NEW + '"', g, count=1)
    g, n2 = re.subn(r'(?m)^(\s*applicationId\s*=\s*)"[^"]+"', r'\1"' + NEW + '"', g, count=1)
    g, n3 = re.subn(r'(?m)^(\s*versionCode\s*=\s*)\d+', r'\g<1>1', g, count=1)
    g, n4 = re.subn(r'(?m)^(\s*versionName\s*=\s*)"[^"]+"', r'\1"1.0.0"', g, count=1)
    if (n1, n2, n3, n4) != (1, 1, 1, 1):
        raise RuntimeError(f"Gradle identity update failed: {(n1, n2, n3, n4)}")
    gradle.write_text(g, encoding="utf-8")

    settings = root / "settings.gradle.kts"
    s = settings.read_text(encoding="utf-8")
    s = re.sub(r'rootProject\.name\s*=\s*"[^"]+"', 'rootProject.name = "ChessComOverlayAI"', s, count=1)
    settings.write_text(s, encoding="utf-8")

    manifest = app / "src/main/AndroidManifest.xml"
    m = manifest.read_text(encoding="utf-8")
    m = re.sub(r'android:label="[^"]+"', 'android:label="Chess.com Overlay AI"', m, count=1)
    manifest.write_text(m, encoding="utf-8")

    # The reference screenshots are 709x1536; the board begins at y=362-363 px.
    prefs = new_dir / "OverlayPrefs.kt"
    p = prefs.read_text(encoding="utf-8")
    if "ORIENTATION_AUTO" in p:
        print("Existing orientation preference API found:")
        print(p)
    p = p.replace('private const val FILE = "chess_overlay"', 'private const val FILE = "chesscom_overlay"')
    p = p.replace('private const val KEY_TURN_MODE = "turn_mode"',
                  'private const val KEY_TURN_MODE = "turn_mode"\n    private const val KEY_WHITE_BOTTOM = "white_bottom"')
    p = p.replace('getFloat(KEY_AI_TOP, 0.362f)', 'getFloat(KEY_AI_TOP, 0.236f)')
    p = p.replace('getFloat(KEY_HUMAN_TOP, 0.327f)', 'getFloat(KEY_HUMAN_TOP, 0.236f)')
    p = p.replace('value.coerceIn(0.25f, 0.45f)', 'value.coerceIn(0.10f, 0.70f)')
    p = require_replace(p, '    fun whiteAtBottom(mode: Int) = mode == MODE_HUMAN\n',
        '    fun whiteAtBottom(context: Context) = prefs(context).getBoolean(KEY_WHITE_BOTTOM, true)\n'
        '    fun setWhiteAtBottom(context: Context, value: Boolean) =\n'
        '        prefs(context).edit().putBoolean(KEY_WHITE_BOTTOM, value).apply()\n',
        "independent board orientation")
    prefs.write_text(p, encoding="utf-8")

    for filename in ("AnalysisOverlayView.kt", "OverlayService.kt"):
        path = new_dir / filename
        source = path.read_text(encoding="utf-8")
        source = source.replace("OverlayPrefs.whiteAtBottom(mode)", "OverlayPrefs.whiteAtBottom(context)")
        path.write_text(source, encoding="utf-8")

    capture = new_dir / "ScreenCaptureService.kt"
    c = capture.read_text(encoding="utf-8")
    c = c.replace("OverlayPrefs.whiteAtBottom(prefsMode)", "OverlayPrefs.whiteAtBottom(this)")
    c = c.replace("OverlayPrefs.whiteAtBottom(OverlayPrefs.mode(this))", "OverlayPrefs.whiteAtBottom(this)")
    capture.write_text(c, encoding="utf-8")

    settings_ui = new_dir / "SettingsActivity.kt"
    a = settings_ui.read_text(encoding="utf-8")
    a = a.replace("0.362f", "0.236f").replace("0.327f", "0.236f")
    # Keep the SeekBar's initial progress formula inverse to its refresh() value.
    a = a.replace(
        "progress = (((OverlayPrefs.boardTop(this@SettingsActivity, mode) - 0.20f) / 0.25f) * 250).toInt().coerceIn(0, 250)",
        "progress = ((OverlayPrefs.boardTop(this@SettingsActivity, mode) - 0.10f) * 500f).toInt().coerceIn(0, 250)"
    )
    a = a.replace("두 가지 Chess.com 화면 배치에 맞춘 초기값이야.",
                  "Chess.com 모바일 보드 위치를 기준으로 한 초기값이야.")
    a = a.replace("((OverlayPrefs.boardTop(this@SettingsActivity, mode) - 0.20f) / 0.30f) * 300",
                  "((OverlayPrefs.boardTop(this@SettingsActivity, mode) - 0.10f) / 0.60f) * 300")
    a = a.replace("0.20f + seek.progress / 1000f", "0.10f + seek.progress / 500f")
    orientation_button = '''        root.addView(Button(this).apply {
            isAllCaps = false
            fun refreshOrientationLabel() {
                text = if (OverlayPrefs.whiteAtBottom(this@SettingsActivity)) {
                    "보드 방향: 백 아래 (눌러서 뒤집기)"
                } else {
                    "보드 방향: 흑 아래 (눌러서 뒤집기)"
                }
            }
            setOnClickListener {
                val next = !OverlayPrefs.whiteAtBottom(this@SettingsActivity)
                OverlayPrefs.setWhiteAtBottom(this@SettingsActivity, next)
                refreshOrientationLabel()
            }
            refreshOrientationLabel()
        })
'''
    # The newer archive already has an automatic/white-bottom/black-bottom segmented control.
    # Do not add a duplicate control when that existing UI is present.
    if "OverlayPrefs.boardOrientation(this)" not in a and "OverlayPrefs.setWhiteAtBottom(this@SettingsActivity, next)" not in a:
        container_match = re.search(r"(?m)^([ \\t]*)setContentView\\s*\\(\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\)", a)
        if not container_match:
            raise RuntimeError("SettingsActivity has no supported content container.")
        container = container_match.group(2)
        button = orientation_button.replace("root.addView(", container + ".addView(", 1)
        a = a[:container_match.start()] + button + a[container_match.start():]
    settings_ui.write_text(a, encoding="utf-8")

    main = new_dir / "MainActivity.kt"
    t = main.read_text(encoding="utf-8")
    t = t.replace('text = "Chess.com 체스 위에 플로팅 아이콘과 추천 수 화살표를 표시합니다."',
                  'text = "Chess.com 모바일 체스판을 인식하고 분석 결과를 오버레이로 표시합니다."')
    t = t.replace('text = "Chess Overlay"', 'text = "Chess.com Overlay AI"')
    t = t.replace('초기 위치: AI 36.2%, 사람 대전 32.7%\\n기본 모드: 저장된 화면 비율 프리셋',
                  '기본 보드 위치: 화면 높이의 23.6%\\nChess.com 자동 보드 인식 우선')
    main.write_text(t, encoding="utf-8")

    # Avoid shipping unused Python prototype files with the native Android app.
    shutil.rmtree(root / "legacy_python", ignore_errors=True)

    readme = textwrap.dedent("""\
    # ChessCom-Overlay-AI

    Chess.com 모바일 화면을 대상으로 하는 독립 Android 체스판 인식/분석 오버레이 프로젝트입니다.

    ## 독립 앱 정보
    - Application ID: com.heeyul010302byte.chesscomoverlay
    - 앱 표시 이름: Chess.com Overlay AI
    - 초기 버전: 1.0.0 (versionCode 1)
    - 기존 Duolingo Chess 앱의 패키지, 서명 키, 업데이트 주소, 비밀값과 분리됩니다.

    ## 처리 구조
    Android MediaProjection 화면 캡처 → Chess.com 녹색/베이지 체크무늬 보드 검출 → ONNX 기물 분류 → FEN 변환 → Stockfish ARM64 분석 → 화면 오버레이

    ## 현재 기준점과 한계
    - 보관된 Android 소스 0.4 build candidate의 캡처, UI, ONNX, FEN, Stockfish 구조를 시작점으로 사용합니다. v14의 모든 UI 변경이 포함됐다고 간주하지 않습니다.
    - Chess.com 자동 검출은 709x1536 기준 스크린샷에서 보드가 화면 너비를 채우는 모바일 레이아웃을 우선 대상으로 합니다.
    - fallback 초기 위치 23.6%는 제공된 스크린샷을 바탕으로 한 시작값이며, 기기/브라우저 UI에 따라 설정에서 보정해야 합니다.
    - 보드 방향은 AI/사람 대전 모드와 독립된 설정으로 전환할 수 있습니다.
    - APK 빌드 성공과 실제 기기에서의 인식 정확도는 별도로 검증해야 합니다.

    ## 빌드
    JDK 17, Android SDK Platform 35, Android NDK 27.2.12479018, Gradle 8.9. ARM64 Stockfish는 tools/build_stockfish_arm64.sh로 빌드합니다.

    ## 서명과 배포
    이 프로젝트는 기존 앱과 별도의 새 서명 키를 사용해야 합니다. 키 파일과 비밀번호는 저장소에 올리지 말고 GitHub Actions Secrets로 관리합니다.

    ## 라이선스
    Stockfish는 GPLv3 라이선스로 배포됩니다. APK에 실행 파일을 포함해 배포할 때는 소스 코드 제공 및 라이선스 고지 의무를 확인하세요. 자세한 내용은 STOCKFISH_NOTICE_KO.txt를 참조하세요.
    """)
    (root / "README.md").write_text(readme, encoding="utf-8")
    (root / "BUILD_STATUS_KO.md").write_text(
        "# Chess.com Android 빌드 상태\n\n"
        "- 독립 패키지 ID: " + NEW + "\n"
        "- 기본 버전: 1.0.0 / versionCode 1\n"
        "- Chess.com 체크무늬 보드 자동 검출을 화면 캡처 단계에 연결\n"
        "- ONNX 기물 분류, FEN, Stockfish pipeline은 기존 Android core 기반\n"
        "- 첫 GitHub Actions 빌드 및 Galaxy 실기 검증 필요\n",
        encoding="utf-8")

    leftovers = []
    for path in root.rglob("*"):
        if path.is_file() and path.suffix.lower() in suffixes:
            try:
                if OLD in path.read_text(encoding="utf-8"):
                    leftovers.append(str(path.relative_to(root)))
            except UnicodeDecodeError:
                pass
    if leftovers:
        raise RuntimeError("Old package ID remains in: " + ", ".join(leftovers))

    print("Chess.com project prepared: " + NEW)

if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: prepare_chesscom.py /path/to/work_v3")
    main(Path(sys.argv[1]).resolve())
