# Chess.com Android 빌드 상태

## 코드 이식
- 독립 패키지 ID: `com.heeyul010302byte.chesscomoverlay`
- 앱 이름: Chess.com Overlay AI
- 버전: 1.0.0 / versionCode 1
- 기존 화면 캡처, 오버레이, ONNX 기물 분류, FEN, Stockfish ARM64 파이프라인 이식 완료
- Chess.com 녹색/베이지 체크무늬 보드 자동 검출 연결 완료
- 보드 방향: 자동 / 백 아래 / 흑 아래
- 709×1536 기준 스크린샷의 보드 상단 위치 362~363px를 기본값 23.6%에 반영
- 설정 화면의 위치 슬라이더 초기값 계산 오류 수정

## CI 빌드 검증
- GitHub Actions run: 52109630032
- 결과: 성공
- 검증: Stockfish ARM64 생성, Gradle APK 빌드, 패키지 ID 확인, APK Artifact 업로드 완료
- Artifact: `ChessCom-Overlay-AI-debug`
- APK 크기: 약 103 MiB

## 남은 검증
- Galaxy S23 FE 실기기 설치 및 Chess.com 보드 인식 테스트 필요
- 현재 APK는 GitHub Actions의 임시 debug 서명으로 생성된 테스트 빌드입니다.
- 지속 업데이트 / 정식 배포 전에는 이 프로젝트 전용 영구 서명 키를 설정해야 합니다. 기존 듀오링고 앱 서명 키는 재사용하지 않습니다.
