# Chess.com Overlay AI 개발 계획

## 독립 프로젝트
- 저장소: heeyul010302-byte/ChessCom-Overlay-AI
- 기본 브랜치: main
- 패키지 ID 목표: com.heeyul010302byte.chesscomoverlay
- 앱 이름: Chess.com Overlay AI

## 구현 순서
1. 기존 오버레이 핵심 소스와 ONNX 모델을 독립 프로젝트로 이식
2. 앱 ID, 앱 이름, 버전 체계를 분리
3. Chess.com 모바일 보드 검출기를 화면 캡처 파이프라인에 연결
4. 보드 방향 설정을 AI/사람 모드와 분리
5. ONNX 기물 분류, FEN, Stockfish 연결 확인
6. 새 프로젝트 전용 서명 및 GitHub Actions 빌드 구성
7. Galaxy S23 FE에서 실측 및 좌표 보정

## 분리 원칙
기존 듀오링고 앱의 저장소, 앱 ID, 서명 키, 업데이트 주소 및 비밀값은 변경하거나 재사용하지 않습니다. 새 앱은 독립 버전과 신규 서명 키를 사용하며 서명 키는 GitHub Secrets로만 관리합니다.

## 검증 참고
보관된 ZIP은 0.4 build candidate이므로 v14 소스 전체와 동일하다고 간주하지 않습니다. 핵심 알고리즘과 구조를 재사용하되 기능과 기기 호환성은 별도 검증합니다.
