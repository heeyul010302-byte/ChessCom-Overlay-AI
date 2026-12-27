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
